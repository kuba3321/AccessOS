import { createHash } from 'node:crypto'
import { WebSocketServer, WebSocket as SpeechSocket } from 'ws'

const endpoint = 'wss://ap-southeast-1.maas.qwencloudapi.com/api-ws/v1/realtime?model=qwen3-asr-flash-realtime'
const scribeEndpoint = 'wss://api.elevenlabs.io/v1/speech-to-text/realtime?model_id=scribe_v2_realtime&language_code=pl&audio_format=pcm_16000&commit_strategy=manual'
const transcription = 'conversation.item.input_audio_transcription.'
const frameBytes = 1280 // mono PCM16 LE, 16 kHz, 40 ms
const blockSeconds = 10
const longTurn = Object.freeze({chars:2000, frames:3000})
const standardTurn = Object.freeze({chars:500, frames:750})
const validText = (s,max) => typeof s === 'string' && s.length <= max &&
  s.isWellFormed() && !/[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]/u.test(s)
// In-memory only. Do not retain earlier transcripts merely to detect redelivery.
const fingerprint = text => createHash('sha256')
  .update(text.normalize('NFC').toLowerCase().replace(/[^\p{L}\p{N}]+/gu,' ').trim()).digest('hex')
const openStream = (url, init) => new SpeechSocket(url, {...init, perMessageDeflate:false, followRedirects:false, maxPayload:65536,handshakeTimeout:8000})

export function attachAsr(server, {apiKey,scribeKey, authorize, reserve, watch, log = () => {}, connect = openStream}) {
  const sockets = new WebSocketServer({noServer:true, maxPayload:frameBytes, perMessageDeflate:false})
  const active = new Set()
  // Device is the existing opaque session identifier. An open socket or a
  // client header alone cannot extend a status reply. Keep no audio here.
  const ownerSpeaking = new Set()
  server.on('upgrade', async (req, socket, head) => {
    const abort = () => socket.destroy()
    socket.on('error', abort)
    const timer = setTimeout(abort, 5000)
    const reject = code => socket.end('HTTP/1.1 ' + code + ' Rejected\r\nConnection: close\r\nContent-Length: 0\r\n\r\n')
    try {
      const features = req.headers['x-mila-features-client']
      if ((!apiKey && !scribeKey) || req.method !== 'GET' || req.url !== '/v3/listen' || req.headers.origin ||
          features !== undefined && features !== '101' ||
          req.headers['sec-websocket-protocol']) return reject(400)
      const device = await authorize(req)
      if (socket.destroyed) return
      if (!device || typeof device !== 'string') return reject(401)
      if (active.has(device)) return reject(429)
      sockets.handleUpgrade(req,socket,head, phone => {
        socket.removeListener('error',abort)
        active.add(device)
        const limits = scribeKey && features === '101' ? longTurn : standardTurn
        const debit=req.headers['x-mila-owner']==='106' ? (id,seconds)=>reserve(id,seconds,{owner106:true}) : reserve
        const speaking=scribeKey && req.headers['x-mila-owner']==='106'
          ? yes=>{ if(yes)ownerSpeaking.add(device);else ownerSpeaking.delete(device) } : undefined
        const navigation = !!speaking && features === '101' && req.headers['x-accessos-listen']==='181'
        session(phone, {apiKey,scribeKey,device,reserve:debit,watch,log,connect,limits,speaking,navigation}, () => {
          ownerSpeaking.delete(device)
          active.delete(device)
        })
      })
    } catch { abort() }
    finally { clearTimeout(timer) }
  })
  return device=>ownerSpeaking.has(device)
}

function session(phone, {apiKey,scribeKey,device,reserve,watch,log,connect,limits,speaking,navigation}, release) {
  const start = performance.now()
  const elapsed = () => Math.round(performance.now()-start)
  const previous = new Set()
  let phase = 'connecting', upstream, seq = 0, timeout
  let reserved = 0, renewal, expiry, pending
  // The phone session has one deadline and one total debit cap. Each real
  // recognition connection must be fully covered on its own, without reusing
  // a previous connection's unused seconds after parking.
  let openedAt=0, priorReserved=0, priorFrames=0
  let frames = 0, utterance = 0, item, committedAt, firstPartial, began
  const queue = [], replies = []
  let reading=false
  let idle, reopen, wakingAt
  let writing = false, lastFrame, hint, segment = -1
  const lifetime = setTimeout(() => stop('duration'),180000)
  const access=watch?.(device,()=>stop('session'))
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
    for(const frame of queue) if(Buffer.isBuffer(frame))frame.fill(0)
    queue.length = replies.length = 0
    access?.release()
    lastFrame = hint = undefined
    previous.clear()
    release()
    if (phone.bufferedAmount>0) phone.terminate()
    else if (phone.readyState === 1) {
      phone.send('{"type":"error"}')
      phone.close(1008)
    }
    // Cancel a pending recognition immediately on STOP. Never flush a partial turn.
    if(upstream?.terminate)upstream.terminate()
    else upstream?.close()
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
  function park() {
    if (!upstream || phase !== 'listening' || utterance || writing || queue.length || wakingAt != null) return false
    const retired = upstream
    upstream = undefined
    segment = -1
    // A retired socket cannot submit events to the new one. Preserve the
    // anti-duplicate guard within each connection, including warm turns.
    previous.clear()
    if (navigation) {
      // Keep the phone's revocation watcher without renewing during silence.
      clearTimeout(expiry)
      clearTimeout(renewal)
      if (retired.terminate) retired.terminate()
      else retired.close()
    } else retired.close()
    log({route:'asr',outcome:'parked',elapsedMs:elapsed()})
    return true
  }
  function parkWhenIdle() {
    if (!scribeKey || navigation) return
    clearTimeout(idle)
    idle = setTimeout(park,11000)
  }
  function ready() {
    phase = 'listening'
    deadline(navigation ? 60000 : 45000)
    parkWhenIdle()
    phone.send(limits === longTurn ? JSON.stringify({type:'ready',maxChars:limits.chars}) : '{"type":"ready"}')
    log({route:'asr',outcome:'ready',elapsedMs:elapsed()})
  }
  function partial(value) {
    if (!validText(value,limits.chars)) return stop('partial')
    const text = value.trim()
    if (!text || !utterance) return
    if (scribeKey && phase === 'listening') hint = fingerprint(text)
    firstPartial ??= elapsed()-began
    phone.send(JSON.stringify({type:'partial',text}))
  }
  function final(value) {
    if (!validText(value,limits.chars)) return stop('final')
    log({route:'asr',outcome:'final',audioMs:utterance*40,partialMs:firstPartial,finalMs:elapsed()-committedAt})
    item = firstPartial = hint = undefined
    utterance = 0
    speaking?.(false)
    phase = 'listening'
    deadline(45000)
    parkWhenIdle()
    phone.send(JSON.stringify({type:'final',text:value.trim()}))
  }
  function scribe(e,checkedFrames) {
    if (e.message_type === 'session_started' && phase === 'connecting') return ready()
    if (wakingAt != null) {
      if (e.message_type !== 'session_started') return stop('provider')
      if (navigation && elapsed()-wakingAt>=2000)return stop('reopenTimeout')
      clearTimeout(reopen)
      log({route:'asr',outcome:'reopened',elapsedMs:elapsed()-wakingAt})
      wakingAt = undefined
      return void drain(checkedFrames)
    }
    if (e.segment_index != null) {
      if (!Number.isSafeInteger(e.segment_index) || e.segment_index < 0) return stop('id')
      if (e.segment_index <= segment) return
    }
    if (e.message_type === 'partial_transcript') return partial(e.text)
    if (e.message_type !== 'committed_transcript' || phase !== 'committing') return stop('provider')
    if (!validText(e.text,limits.chars)) return stop('final')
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
  function receive({data},checkedFrames=0) {
    if (phase === 'closed') return
    try {
      if (typeof data !== 'string' || data.length > 65536 || phone.bufferedAmount > 65536) return stop('size')
      const e = JSON.parse(data)
      if (scribeKey) return scribe(e,checkedFrames)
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
        if (!validText(prefix,limits.chars) || !validText(suffix,limits.chars)) return stop('partial')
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

  // Only release the messages already queued when the read began. Later
  // arrivals wait for another read. Preserve wire order even with slow storage.
  async function relay(){
    if(reading)return
    reading=true
    try {
      while(replies.length){
        const count=replies.length
        // While Scribe reopens nothing drains. The same fresh session read
        // covers the queued prefix present before it began, never later PCM.
        // Keep the final commit behind its own check during catch-up.
        const checkedFrames=wakingAt==null?0:queue.length-Number(queue.at(-1)==='commit')
        if(!await access.check() || phase==='closed' || phone.readyState!==1)return
        for(const {source,event} of replies.splice(0,count)){
          if(source===upstream)receive(event,checkedFrames)
        }
      }
    } catch {stop('response')}
    finally {reading=false}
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
    const duration = (reserved-priorReserved)*1000 - (elapsed()-openedAt)
    if(duration<=0)return false
    expiry = setTimeout(() => stop('budget'), duration)
    if (reserved < 180) renewal = setTimeout(() => {
      if (navigation && park())return
      book().then(ok => { if (!ok) stop('budget') }).catch(() => stop('budget'))
    }, duration-2000)
    return true
  }
  async function drain(checked=0) {
    if (writing) return
    writing = true
    try {
      while (queue.length) {
        if(access && !checked){
          checked=queue.length
          if(!await access.check() || phase==='closed' || phone.readyState!==1)return
        }
        checked--
        if (navigation && elapsed()-openedAt>=(reserved-priorReserved)*1000)return stop('budget')
        const next = queue.shift()
        if (next === 'commit') {
          phase = 'committing'
          committedAt = elapsed()
          deadline(8000)
          send('input_audio_buffer.commit')
          return
        }
        if (utterance >= limits.frames) return stop('utterance')
        // Arrival rate starts at the phone connection (including local preflight).
        // Each upstream still gets only its own paid frames, including catch-up.
        if ((frames+1)*40 > elapsed()+2000) return stop('rate')
        if (frames-priorFrames >= (reserved-priorReserved)*25) {
          if(!await book())return stop('budget')
          if(access && !await access.check())return
        }
        if (phase === 'closed' || phone.readyState !== 1) return
        if (!utterance) began = elapsed()
        ++frames
        ++utterance
        send('input_audio_buffer.append',{audio:next.toString('base64')})
        if(utterance===2 && phase!=='closed')speaking?.(true)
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
    if (!upstream && scribeKey && wakingAt==null) {
      wakingAt = elapsed()
      reopen = setTimeout(() => stop('reopenTimeout'),2000)
      openProvider().catch(()=>stop('open'))
    }
    if (wakingAt == null) void drain()
  })
  phone.on('error',() => stop('transport'))
  phone.on('close',() => stop('closed'))
  deadline(10000)
  async function begin() {
    if (navigation) {
      if (!access || !await access.check())return stop('session')
      // Ready means that the authorised relay can accept a guarded frame.
      // No microphone data has arrived and no provider is running yet.
      if (phase === 'connecting' && phone.readyState === 1)ready()
      return
    }
    if (!await book())return stop('budget')
    return openProvider()
  }
  void begin().catch(() => stop('open'))

  async function openProvider() {
    if (navigation) {
      if (!await access.check())return stop('session')
      if (phase==='closed' || phone.readyState!==1)return
      openedAt=wakingAt
      priorReserved=reserved
      priorFrames=frames
      if (!await book())return stop('budget')
    }
    if(access && !await access.check())return stop('session')
    if(navigation && elapsed()-openedAt>=2000)return stop('reopenTimeout')
    if(phase==='closed' || phone.readyState!==1)return
    const source = scribeKey ? connect(scribeEndpoint,{headers:{'xi-api-key':scribeKey}})
      : connect(endpoint,{headers:{Authorization:'Bearer '+apiKey}})
    upstream = source
    source.addEventListener('message',event => {
      if(source!==upstream || phase==='closed')return
      if(!access)return receive(event)
      if(replies.length>=16 || typeof event.data!=='string' || event.data.length>65536)return stop('size')
      replies.push({source,event})
      void relay()
    })
    source.addEventListener('error',() => { if (source === upstream) stop('upstream') })
    source.addEventListener('close',() => { if (source === upstream) stop('disconnect') })
  }
}
