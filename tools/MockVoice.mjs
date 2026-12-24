// Isolated QA only. The recordings are fixed Paulina fixtures from VoiceSamples.ps1.
// The sound detector sequences a script. It does not recognize words or synthesize speech.
import { readFileSync } from 'node:fs'
import { setTimeout as delay } from 'node:timers/promises'
import { QWEN_MODEL } from '../bridge/qwen-rt.mjs'

function check(ok) {
  if (!ok) throw new Error()
}

export function recording(name) {
  const file = readFileSync(new URL('../.local/v-' + name + '.wav', import.meta.url))
  check(file.toString('ascii', 0, 4) === 'RIFF' && file.toString('ascii', 8, 12) === 'WAVE')
  let pcm, format = false
  for (let i = 12; i + 8 <= file.length;) {
    const tag = file.toString('ascii', i, i + 4)
    const size = file.readUInt32LE(i + 4)
    i += 8
    check(i + size <= file.length)
    if (tag === 'fmt ') {
      check(size >= 16 && file.readUInt16LE(i) === 1 && file.readUInt16LE(i + 2) === 1 &&
        file.readUInt32LE(i + 4) === 24000 && file.readUInt16LE(i + 14) === 16)
      format = true
    }
    if (tag === 'data') pcm = file.subarray(i, i + size)
    i += size + (size & 1)
  }
  check(format && pcm?.length && !(pcm.length % 2))
  return pcm
}

export function usage(audioTokens) {
  return { input_tokens: 120, output_tokens: 30 + audioTokens, total_tokens: 150 + audioTokens,
    input_tokens_details: { text_tokens: 100, audio_tokens: 20 },
    output_tokens_details: { text_tokens: 30, audio_tokens: audioTokens } }
}

export function mockVoice(log, { qwenOnly = false } = {}) {
  check(typeof qwenOnly === 'boolean')
  const samples = JSON.parse(readFileSync(new URL('voice-samples.json', import.meta.url), 'utf8'))
  const clips = {
    battery: [recording('battery'), 'pcmBattery', 'endBattery'],
    stop: [recording('stop'), 'pcmStop', 'endStop'],
  }
  if (!qwenOnly) {
    clips.start = [recording('start'), 'pcmStart', 'endStart']
    clips.result = [recording('result'), 'pcmResult', 'endResult']
  }
  // The launcher keeps the same provider when the user stops and starts again.
  // Give each new socket its own VAD state, playback timer and pending Sol latch.
  let active
  function socketFactory() {
    check(!active || active.closed)
    active = scenario(log, samples, clips, qwenOnly)
    return active.socketFactory()
  }
  if (qwenOnly) return { socketFactory }
  function fetchImpl(url, options) {
    options.signal.throwIfAborted()
    check(active && !active.closed)
    return active.fetchImpl(url, options)
  }
  return { socketFactory, fetchImpl }
}

function scenario(log, samples, clips, qwenOnly) {
  const question = 'Porównaj kopię na dysku i w chmurze.'
  const analysis = samples['v-result']
  const batterySent = Promise.withResolvers()
  let closed = false, requested = false, answered = false

  async function fetchImpl(_url, init) {
    const body = JSON.parse(init.body)
    check(!closed && !requested && body.model === 'gpt-6.2-sol' && !body.tools.length &&
      body.input.at(-1).content.includes(question))
    requested = true
    log('solStart')
    const { signal } = init
    signal.throwIfAborted()
    const abort = () => batterySent.resolve(false)
    signal.addEventListener('abort', abort, { once: true })
    try { check(await batterySent.promise) } finally { signal.removeEventListener('abort', abort) }
    await delay(500, undefined, { signal })
    check(!closed)
    const result = { type: 'response.completed', response: {
      model: body.model, status: 'completed',
      usage: { input_tokens: 100, output_tokens: 40, total_tokens: 140,
        input_tokens_details: { cached_tokens: 0, cache_write_tokens: 0 },
        output_tokens_details: { reasoning_tokens: 4 } },
      output: [{ type: 'message', role: 'assistant', status: 'completed',
        content: [{ type: 'output_text', text: analysis }] }],
    } }
    answered = true
    log('solDone')
    return new Response('event: response.completed\ndata: ' + JSON.stringify(result) + '\n\n',
      { headers: { 'Content-Type': 'text/event-stream; charset=utf-8' } })
  }

  function socketFactory() {
    const socket = new EventTarget()
    socket.readyState = 1
    let turn = 0, serial = 0, elapsed = 0, silence = 0, speaking = false
    let stream, pending, next, configured = false
    function event(type, fields) {
      if (closed) return
      socket.dispatchEvent(new MessageEvent('message', { data: JSON.stringify({ type, ...fields }) }))
    }
    function begin() {
      const id = 'resp_' + ++serial
      event('response.created', { response: { id, status: 'in_progress' } })
      return id
    }
    function call(name, args, label) {
      const response_id = begin()
      const item = { type: 'function_call', status: 'completed', name, arguments: JSON.stringify(args),
        id: 'item_' + serial, call_id: 'call_' + serial }
      pending = item
      log(label)
      event('response.function_call_arguments.done', { response_id, item_id: item.id,
        name, arguments: item.arguments, call_id: item.call_id })
      event('response.done', { response: { id: response_id, status: 'completed', output: [item], usage: usage(0) } })
    }
    function interrupt() {
      if (!stream) return
      clearTimeout(stream.timer)
      const { id, position } = stream
      stream = undefined
      log('interrupted')
      event('response.done', { response: { id, status: 'cancelled', output: [],
        usage: usage(Math.ceil(position / 3840)) } })
    }
    function play(name) {
      check(!stream)
      const [pcm, start, end] = clips[name]
      const id = begin()
      const transcript = samples['v-' + name]
      stream = { id, position: 0 }
      log(start)
      event('response.audio_transcript.delta', { response_id: id, delta: transcript })
      // Short clips arrive faster than playback. The long result is paced in real time
      // so the third input actually interrupts a still-active remote generation.
      function chunk() {
        if (closed || stream?.id !== id) return
        const packet = pcm.subarray(stream.position, stream.position + 4800)
        stream.position += packet.length
        event('response.audio.delta', { response_id: id, delta: packet.toString('base64') })
        if (closed || stream?.id !== id) return
        if (stream.position < pcm.length) {
          stream.timer = setTimeout(chunk, name === 'result' ? 100 : 50)
          return
        }
        stream = undefined
        log(end)
        if (name === 'battery') batterySent.resolve(true)
        event('response.audio.done', { response_id: id })
        event('response.done', { response: { id, status: 'completed', usage: usage(Math.ceil(pcm.length / 3840)),
          output: [{ type: 'message', status: 'completed', role: 'assistant', content: [{ type: 'audio', transcript }] }] } })
      }
      chunk()
    }
    function listen(base64) {
      const pcm = Buffer.from(base64, 'base64')
      const ms = pcm.length / 32
      elapsed += ms
      if (elapsed <= 750 || (turn === (qwenOnly ? 2 : 3) && !speaking)) return
      let sum = 0
      for (let i = 0; i < pcm.length; i += 2) sum += pcm.readInt16LE(i) ** 2
      if (sum / (pcm.length / 2) >= 600 ** 2) {
        silence = 0
        if (!speaking) {
          speaking = true
          log(['speech1', 'speech2', 'speech3'][turn++])
          event('input_audio_buffer.speech_started', { item_id: 'voice_' + turn })
          interrupt()
        }
        return
      }
      if (!speaking) return
      silence += ms
      // The first generated question has a 920 ms sentence break.
      if (silence < (turn === 1 ? 1100 : 550)) return
      speaking = false
      event('input_audio_buffer.speech_stopped', { item_id: 'voice_' + turn })
      if (turn === 1 && qwenOnly) return play('stop')
      if (turn === 1) call('ask_sol', { question }, 'callAsk')
      if (turn === 2) call('battery', {}, 'callBattery')
      if (turn === 3) play('stop')
    }
    function accept({ type, item, session, audio }) {
      if (type === 'session.update') {
        check(!configured)
        if (qwenOnly) {
          const allowed = new Set(['battery', 'clock', 'storage', 'device', 'finish_conversation'])
          check(session.tools.every(t => t.type === 'function' && allowed.has(t.function.name)))
          check(session.tools.some(t => t.function.name === 'battery'))
        }
        configured = true
        log('ready')
        event('session.updated', { session: { ...session, model: QWEN_MODEL } })
      } else if (type === 'input_audio_buffer.append') {
        check(configured)
        listen(audio)
      } else if (type === 'conversation.item.create') {
        check(!next)
        if (item.type === 'message') {
          check(answered && !pending && item.role === 'user' && item.content[0].type === 'input_text')
          next = 'get'
        } else {
          check(item.type === 'function_call_output' && pending && item.call_id === pending.call_id)
          if (pending.name === 'battery') check(item.output.includes('percent'))
          if (pending.name === 'get_analysis') check(item.output.includes(analysis))
          next = { ask_sol: 'start', battery: 'battery', get_analysis: 'result' }[pending.name]
          pending = undefined
        }
      } else if (type === 'response.create') {
        const step = next
        next = undefined
        if (step === 'get') call('get_analysis', {}, 'callGet')
        else play(step)
      } else if (type === 'response.cancel') interrupt()
      else if (type === 'input_audio_buffer.clear') speaking = false
      else throw new Error()
    }
    socket.send = raw => queueMicrotask(() => {
      if (closed) return
      try { accept(JSON.parse(raw)) } catch {
        log('mockError')
        event('error')
      }
    })
    socket.close = () => {
      if (closed) return
      closed = true
      socket.readyState = 3
      clearTimeout(stream?.timer)
      batterySent.resolve(false)
      log('closed')
      socket.dispatchEvent(new Event('close'))
    }
    queueMicrotask(() => event('session.created', { session: { model: QWEN_MODEL } }))
    return socket
  }
  return { socketFactory, fetchImpl, get closed() { return closed } }
}
