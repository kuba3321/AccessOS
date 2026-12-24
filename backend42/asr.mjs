import { createHash } from 'node:crypto'
import { WebSocketServer } from 'ws'

const endpoint = 'wss://ap-southeast-1.maas.qwencloudapi.com/api-ws/v1/realtime?model=qwen3-asr-flash-realtime'
const scribeEndpoint = 'wss://api.elevenlabs.io/v1/speech-to-text/realtime?model_id=scribe_v2_realtime&language_code=pl&audio_format=pcm_16000&commit_strategy=manual'
const transcription = 'conversation.item.input_audio_transcription.'
const frameBytes = 1280 // mono PCM16 LE, 16 kHz, 40 ms
const blockSeconds = 10
const validText = s => typeof s === 'string' && s.length <= 500 && s.isWellFormed() && !/[\p{Cc}\p{Cf}]/u.test(s)
// In-memory only. Do not retain earlier transcripts merely to detect redelivery.
const fingerprint = text => createHash('sha256')
  .update(text.normalize('NFC').toLowerCase().replace(/[^\p{L}\p{N}]+/gu,' ').trim()).digest('hex')
const openStream = (url, init) => new WebSocket(url, init)

export function attachAsr(server, {apiKey,scribeKey, authorize, reserve, log = () => {}, connect = openStream}) {
  const sockets = new WebSocketServer({noServer:true, maxPayload:frameBytes, perMessageDeflate:false})
  const active = new Set()
  server.on('upgrade', async (req, socket, head) => {
    const abort = () => socket.destroy()
    socket.on('error', abort)
    const timer = setTimeout(abort, 5000)
    const reject = code => socket.end('HTTP/1.1 ' + code + ' Rejected\r\nConnection: close\r\nContent-Length: 0\r\n\r\n')
    try {
      if ((!apiKey && !scribeKey) || req.method !== 'GET' || req.url !== '/v3/listen' || req.headers.origin ||
          req.headers['sec-websocket-protocol']) return reject(400)
      const device = await authorize(req)
      if (socket.destroyed) return
      if (!device || typeof device !== 'string') return reject(401)
      if (active.has(device)) return reject(429)
      sockets.handleUpgrade(req,socket,head, phone => {
        socket.removeListener('error',abort)
        active.add(device)
        session(phone, {apiKey,scribeKey,device,reserve,log,connect}, () => active.delete(device))
      })
    } catch { abort() }
    finally { clearTimeout(timer) }
  })
}

function session(phone, {apiKey,scribeKey,device,reserve,log,connect}, release) {
  const start = performance.now()
  const elapsed = () => Math.round(performance.now()-start)
  const previous = new Set()
  let phase = 'connecting', upstream, seq = 0, timeout
  let reserved = 0, renewal, expiry, pending
  let frames = 0, utterance = 0, item, committedAt, firstPartial, began
  const queue = []
  let idle, reopen, wakingAt
  let writing = false, lastFrame, hint, segment = -1
  const lifetime = setTimeout(() => stop('duration'),180000)
  function deadline(ms) {
    clearTimeout(timeout)
    timeout = setTimeout(() => stop('timeout'),ms)
  }
  function stop(reason) {
    if (phase === 'closed') return
    phase = 'closed'
    clearTimeout(timeout)
    clearTimeout(lifetime)
    clearTimeout(idle)
    clearTimeout(reopen)
    clearTimeout(renewal)
    clearTimeout(expiry)
    queue.length = 0
    lastFrame = hint = undefined
    previous.clear()
    release()
    if (phone.readyState === 1) {
      phone.send('{"type":"error"}')
      phone.close(1008)
    }
    // Cancel a pending recognition immediately on STOP. Never flush a partial turn.
    upstream?.close()
    log({route:'asr',outcome:reason,elapsedMs:elapsed(),streamMs:frames*40,reservedSeconds:reserved})
  }

  const send = (type,extra) => {
    if (upstream.readyState !== 1 || upstream.bufferedAmount > 128*1024) throw Error()
    if (scribeKey) {
      // Scribe associates commit with the last PCM chunk. Never duplicate a frame or append silence.
      const commit = type === 'input_audio_buffer.commit'
      if (lastFrame) upstream.send(JSON.stringify({message_type:'input_audio_chunk',
        audio_base_64:lastFrame,sample_rate:16000,commit}))
      lastFrame = commit ? undefined : extra.audio
    } else upstream.send(JSON.stringify({type,event_id:'e'+(++seq),...extra}))
  }
  // The provider can close after ~15 s without input. Retire only a quiescent
  // recognition socket, never resend a frame or reconnect an interrupted turn.
  function parkWhenIdle() {
    if (!scribeKey) return
    clearTimeout(idle)
    idle = setTimeout(() => {
      if (phase !== 'listening' || utterance || writing || queue.length || wakingAt != null) return
      const retired = upstream
      upstream = undefined
      segment = -1
      previous.clear()
      retired.close()
      log({route:'asr',outcome:'parked',elapsedMs:elapsed()})
    },11000)
  }
  function ready() {
    phase = 'listening'
    deadline(45000)
    parkWhenIdle()
    phone.send('{"type":"ready"}')
    log({route:'asr',outcome:'ready',elapsedMs:elapsed()})
  }
  function partial(value) {
    if (!validText(value)) return stop('partial')
    const text = value.trim()
    if (!text || !utterance) return
    if (scribeKey && phase === 'listening') hint = fingerprint(text)
    firstPartial ??= elapsed()-began
    phone.send(JSON.stringify({type:'partial',text}))
  }
  function final(value) {
    if (!validText(value)) return stop('final')
    log({route:'asr',outcome:'final',audioMs:utterance*40,partialMs:firstPartial,finalMs:elapsed()-committedAt})
    item = firstPartial = hint = undefined
    utterance = 0
    phase = 'listening'
    deadline(45000)
    parkWhenIdle()
    phone.send(JSON.stringify({type:'final',text:value.trim()}))
  }
  function scribe(e) {
    if (e.message_type === 'session_started' && phase === 'connecting') return ready()
    if (wakingAt != null) {
      if (e.message_type !== 'session_started') return stop('provider')
      clearTimeout(reopen)
      log({route:'asr',outcome:'reopened',elapsedMs:elapsed()-wakingAt})
      wakingAt = undefined
      return void drain()
    }
    if (e.segment_index != null) {
      if (!Number.isSafeInteger(e.segment_index) || e.segment_index < 0) return stop('id')
      if (e.segment_index <= segment) return
    }
    if (e.message_type === 'partial_transcript') return partial(e.text)
    if (e.message_type !== 'committed_transcript' || phase !== 'committing') return stop('provider')
    if (!validText(e.text)) return stop('final')
    // Some sessions have no segment_index. Fail closed on redelivery unless a matching
    // partial was observed during this utterance before the phone committed it.
    if (e.text.trim()) {
      const digest = fingerprint(e.text)
      if (e.segment_index == null && previous.has(digest) && hint !== digest) return stop('duplicate')
      previous.add(digest)
    }
    segment = e.segment_index ?? segment + 1
    final(e.text)
  }
  function receive({data}) {
    if (phase === 'closed') return
    try {
      if (typeof data !== 'string' || data.length > 65536 || phone.bufferedAmount > 65536) return stop('size')
      const e = JSON.parse(data)
      if (scribeKey) return scribe(e)
      if (e.type === 'error' || e.type.endsWith('.failed') || e.type === 'session.finished') return stop('provider')
      if (e.type === 'session.created' && phase === 'connecting') {
        phase = 'configuring'
        return send('session.update',{session:{input_audio_format:'pcm',sample_rate:16000,
          input_audio_transcription:{language:'pl'},turn_detection:null}})
      }
      if (e.type === 'session.updated' && phase === 'configuring') {
        if (e.session?.turn_detection != null) return stop('mode')
        return ready()
      }
      if (e.type !== 'input_audio_buffer.committed' && e.type !== transcription+'text' &&
          e.type !== transcription+'completed') return
      const id = e.item_id
      if (typeof id !== 'string' || !id || id.length > 256) return stop('id')
      if (previous.has(id)) return
      if (!utterance || (item && item !== id)) return stop('item')
      item = id
      if (e.type === transcription+'text') {
        const prefix = e.text ?? '', suffix = e.stash ?? ''
        if (!validText(prefix) || !validText(suffix)) return stop('partial')
        return partial(prefix+suffix)
      }
      if (e.type === 'input_audio_buffer.committed' && phase === 'committing') {
        phase = 'committed'
        return
      }
      if (phase !== 'committed' || e.type !== transcription+'completed') return stop('final')
      previous.add(id)
      final(e.transcript)
    } catch { stop('response') }
  }

  // One shared reservation for max(wall time, audio duration). Renew before expiration.
  // Never send audio on credit, and bound idle connections even if the storage call hangs.
  function book() {
    if (pending) return pending
    pending = renew().finally(() => { pending = undefined })
    return pending
  }
  async function renew() {
    if (phase === 'closed' || reserved >= 180 || await reserve(device,blockSeconds) !== true) return false
    if (phase === 'closed' || phone.readyState !== 1) return false
    reserved += blockSeconds
    clearTimeout(renewal)
    clearTimeout(expiry)
    const duration = reserved*1000 - elapsed()
    expiry = setTimeout(() => stop('budget'), duration)
    if (reserved < 180) renewal = setTimeout(() => {
      book().then(ok => { if (!ok) stop('budget') }).catch(() => stop('budget'))
    }, duration-2000)
    return true
  }
  async function drain() {
    if (writing) return
    writing = true
    try {
      while (queue.length) {
        const next = queue.shift()
        if (next === 'commit') {
          phase = 'committing'
          committedAt = elapsed()
          deadline(8000)
          send('input_audio_buffer.commit')
          return
        }
        if (utterance >= 750) return stop('utterance')
        if ((frames+1)*40 > elapsed()+2000) return stop('rate')
        if (frames >= reserved*25 && !await book()) return stop('budget')
        if (phase === 'closed' || phone.readyState !== 1) return
        if (!utterance) began = elapsed()
        ++frames
        ++utterance
        send('input_audio_buffer.append',{audio:next.toString('base64')})
      }
    } catch { stop('write') }
    finally { writing = false }
  }
  phone.on('message',(data,binary) => {
    if (phase !== 'listening' || (binary && queue.length >= 50)) return stop('order')
    if (binary && data.length === frameBytes) {
      clearTimeout(idle)
      deadline(45000)
      queue.push(data)
    } else if (!binary && data.toString() === 'commit' && (utterance || queue.length || writing)) {
      phase = 'draining'
      queue.push('commit')
    } else return stop('frame')
    if (!upstream && scribeKey) {
      wakingAt = elapsed()
      reopen = setTimeout(() => stop('reopenTimeout'),2000)
      try { openProvider() } catch { stop('open') }
    }
    if (wakingAt == null) void drain()
  })
  phone.on('error',() => stop('transport'))
  phone.on('close',() => stop('closed'))
  deadline(10000)
  book().then(ok => {
    if (phase === 'closed' || phone.readyState !== 1) return
    if (!ok) return stop('budget')
    openProvider()
  }).catch(() => stop('open'))

  function openProvider() {
    const source = scribeKey ? connect(scribeEndpoint,{headers:{'xi-api-key':scribeKey}})
      : connect(endpoint,{headers:{Authorization:'Bearer '+apiKey}})
    upstream = source
    source.addEventListener('message',event => { if (source === upstream) receive(event) })
    source.addEventListener('error',() => { if (source === upstream) stop('upstream') })
    source.addEventListener('close',() => { if (source === upstream) stop('disconnect') })
  }
}
