import { isDeepStrictEqual } from 'node:util'
import { strictJson } from './json.mjs'

export const QWEN_MODEL = 'qwen3.8-omni-flash-realtime'
export const QWEN_ENDPOINT = 'wss://ap-southeast-1.maas.qwencloudapi.com/api-ws/v1/realtime?model=' + QWEN_MODEL

function check(ok) {
  if (!ok) throw new Error()
}

function object(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

function text(value, limit) {
  check(typeof value === 'string' && value.length <= limit && value.trim() && value.isWellFormed() &&
    !/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f-\x9f\u202a-\u202e\u2066-\u2069]/u.test(value))
  return value
}

function id(value) {
  check(typeof value === 'string' && /^[A-Za-z0-9._:-]{1,200}$/.test(value))
  return value
}

function pcm(data, maximum) {
  check(typeof data === 'string' && data.length > 0 && data.length <= 4 * Math.ceil(maximum / 3))
  const raw = Buffer.from(data, 'base64')
  check(raw.length <= maximum && raw.length % 2 === 0 && raw.toString('base64') === data)
  return raw.length
}

function usageFor(response) {
  const usage = response.usage
  // Never hide an unsupported billable channel by projecting it away.
  check(object(usage) && Object.keys(usage).length === 5)
  const result = {}
  for (const kind of ['input', 'output']) {
    const key = kind + '_tokens'
    const details = usage[key + '_details']
    check(object(details) && Object.keys(details).length > 0 &&
      Object.keys(details).every(k => k === 'text_tokens' || k === 'audio_tokens'))
    const { text_tokens = 0, audio_tokens = 0 } = details
    check([text_tokens, audio_tokens].every(n => Number.isSafeInteger(n) && n >= 0))
    check(usage[key] === text_tokens + audio_tokens && usage[key] <= (kind === 'input' ? 196608 : 65536))
    result[key] = usage[key]
    result[key + '_details'] = { text_tokens, audio_tokens }
  }
  check(usage.total_tokens > 0 && usage.total_tokens === result.input_tokens + result.output_tokens)
  if (response.status === 'completed') check(result.input_tokens > 0 && result.output_tokens > 0)
  return { ...result, total_tokens: usage.total_tokens }
}

function definitions(tools) {
  // Device.3 adds the allowlisted screen and synthetic mailbox.
  check(Array.isArray(tools) && tools.length <= 20)
  const names = new Map()
  for (const tool of tools) {
    check(tool.type === 'function' && object(tool.function))
    const { name, parameters } = tool.function
    check(typeof name === 'string' && /^[a-zA-Z_][a-zA-Z_0-9-]{0,63}$/.test(name) && !names.has(name))
    if (parameters !== undefined) {
      check(parameters.type === 'object' && object(parameters.properties ?? {}) &&
        Array.isArray(parameters.required ?? []))
    }
    names.set(name, parameters ?? {})
  }
  return names
}

function argumentsFor(fn, schema) {
  const args = strictJson(text(fn.arguments, 8192))
  check(object(args) && (schema.required ?? []).every(k => Object.hasOwn(args, k)))
  for (const [k, value] of Object.entries(args)) {
    check(Object.hasOwn(schema.properties ?? {}, k))
    const spec = schema.properties[k]
    check(spec.type === 'integer' ? Number.isSafeInteger(value) :
      ['string', 'boolean', 'number'].includes(spec.type) && typeof value === spec.type)
    if (typeof value === 'string') text(value, 4096)
    if (spec.enum) check(spec.enum.includes(value))
  }
  return args
}

// Only the buffered device pilot relies on this text for playback. It accepts
// one unambiguous audio part per answer. A final version, when present, must
// agree with every other final version and with any streamed fragments.
function deviceTranscript() {
  let fragments = '', final, invalid = false
  const source = {}
  function bind({ item_id, output_index, content_index }) {
    for (const [k, value] of Object.entries({ item_id, output_index, content_index })) {
      if (value === undefined) continue
      if (k === 'item_id' ? typeof value !== 'string' || !value || value.length > 200 :
        !Number.isSafeInteger(value) || value < 0) invalid = true
      if (source[k] !== undefined && source[k] !== value) invalid = true
      source[k] = value
    }
  }
  function complete(value) {
    try { text(value, 8192) } catch { invalid = true; return }
    if (final !== undefined && final !== value) invalid = true
    final = value
  }
  function item(message, index) {
    bind({ item_id: message.id, output_index: index })
    if (message.content === undefined) return
    if (!Array.isArray(message.content) || message.content.length !== 1) { invalid = true; return }
    const [part] = message.content
    if (!object(part) || !['audio', 'output_audio'].includes(part.type)) { invalid = true; return }
    bind({ content_index: 0 })
    if (Object.hasOwn(part, 'transcript')) complete(part.transcript)
  }
  return {
    collect(event) {
      if (event.type === 'response.audio.delta' || event.type === 'response.audio_transcript.delta' ||
          event.type === 'response.audio_transcript.done') bind(event)
      if (event.type === 'response.audio_transcript.delta') {
        if (final !== undefined) invalid = true
        fragments += event.delta
      } else if (event.type === 'response.audio_transcript.done') complete(event.transcript)
      else if (event.type === 'response.content_part.done' && event.part?.transcript !== undefined) {
        bind(event)
        complete(event.part.transcript)
      } else if (event.type === 'response.output_item.done' && event.item?.type === 'message') {
        item(event.item, event.output_index)
      }
    },
    finish(output) {
      const index = output.findIndex(v => v.type === 'message')
      if (index < 0 || output.some((v, i) => v.type === 'message' && i !== index)) invalid = true
      else item(output[index], index)
      if (final === undefined) complete(fragments)
      if (invalid || (fragments && fragments !== final)) return { type: 'transcript', invalid: true }
      return { type: 'transcript', text: final }
    },
  }
}

// Node 24's bundled Undici supports WebSocketInit.headers. The injection point
// is for tests only. No alternative host, credentials in URLs or reconnects.
export function createQwenRealtime({
  apiKey, endpoint = QWEN_ENDPOINT, instructions, tools = [], emit, deviceMode = false,
  socketFactory = (url, options) => new WebSocket(url, options),
}) {
  check(endpoint === QWEN_ENDPOINT && typeof apiKey === 'string' && /^[\x21-\x7e]{1,512}$/.test(apiKey))
  check(typeof emit === 'function' && typeof socketFactory === 'function' && typeof deviceMode === 'boolean')
  const session = {
    instructions: text(instructions, 16384), modalities: ['text', 'audio'],
    audio: { input: { format: { type: 'pcm', sample_rate: 16000, channels: 1, sample_format: 's16le' } },
      output: { voice: 'Tina' } },
    input_audio_transcription: null,
    turn_detection: { type: 'server_vad', threshold: 0.5, silence_duration_ms: 800 },
    enable_search: false, max_tokens: 1024, tools: strictJson(JSON.stringify(tools)),
  }
  const schemas = definitions(session.tools)
  // The Omni client reference omits parameters for zero-argument functions.
  // Only modify the wire snapshot, not the caller's tool list or local schema.
  for (const { function: fn } of session.tools) {
    if (fn.parameters && !Object.keys(fn.parameters.properties ?? {}).length) {
      check(!fn.parameters.required?.length)
      delete fn.parameters
    }
  }
  check(Buffer.byteLength(JSON.stringify(session)) < 60 * 1024)

  let socket, timer, serial = 0, phase = 'connecting'
  let speech, lastInput, waiting = false, current, pending
  let interrupted = false, autoInterrupt = true, epoch = 0
  const responses = new Set(), cancelled = new Map(), calls = new Set(), inputs = new Set()
  function close() {
    if (phase === 'closed') return
    phase = 'closed'
    clearTimeout(timer)
    for (const timeout of cancelled.values()) clearTimeout(timeout)
    cancelled.clear()
    current = pending = undefined
    try { socket.close() } catch {}
  }
  function fail() {
    if (phase === 'closed') return
    close()
    try { emit({ type: 'error' }) } catch {}
  }
  function guard(fn) {
    return (...args) => {
      if (phase === 'closed') return false
      try { return fn(...args) ?? true } catch { fail(); return false }
    }
  }
  function deadline(ms) {
    clearTimeout(timer)
    timer = setTimeout(fail, ms)
    timer.unref()
  }
  function send(type, fields) {
    check(socket.readyState === 1 && (socket.bufferedAmount ?? 0) <= 256 * 1024)
    const message = JSON.stringify({ event_id: 'event_' + ++serial, type, ...fields })
    check(Buffer.byteLength(message) <= 65536)
    socket.send(message)
  }
  function expectResponse() {
    // A response.created without a known ID cannot be assigned across two
    // overlapping requests. Never guess which turn an ambiguous frame belongs to.
    check(!interrupted && !current && !waiting && !speech)
    waiting = true
    deadline(60000)
  }
  function retire(key) {
    // Continue the new turn, but don't leave an unpriced interruption open
    // indefinitely if the service never sends its terminal accounting event.
    const timeout = setTimeout(fail, 15000)
    timeout.unref()
    cancelled.set(key, timeout)
  }
  function interrupt(automatic) {
    epoch++
    clearTimeout(timer)
    pending = undefined
    lastInput = undefined
    if (current) {
      retire(current.id)
      current = undefined
      if (!automatic || !autoInterrupt) send('response.cancel')
    }
    if (waiting || interrupted) {
      waiting = false
      interrupted = true
      deadline(15000)
    }
  }
  function configure({ type, session: info }) {
    check(info.model === QWEN_MODEL)
    if (phase === 'connecting') {
      check(type === 'session.created')
      phase = 'updating'
      send('session.update', { session })
      return
    }
    check(type === 'session.updated' && phase === 'updating' && !info.enable_search &&
      info.input_audio_transcription == null && Array.isArray(info.modalities) &&
      info.modalities.includes('text') && info.modalities.includes('audio') &&
      (info.audio?.output?.voice ?? info.voice) === 'Tina')
    check((info.input_audio_format ?? 'pcm') === 'pcm' && (info.output_audio_format ?? 'pcm') === 'pcm')
    for (const [kind, rate] of [['input', 16000], ['output', 24000]]) {
      const format = info.audio?.[kind]?.format
      if (format) check(format.type === 'pcm' && (format.sample_rate ?? rate) === rate &&
        (format.channels ?? 1) === 1 && (format.sample_format ?? 's16le') === 's16le')
    }
    const vad = info.turn_detection
    check(vad?.type === 'server_vad' && vad.create_response !== false)
    autoInterrupt = vad.interrupt_response !== false
    if (info.tools) {
      const returned = definitions(info.tools)
      check(returned.size === schemas.size && [...returned.keys()].every(k => schemas.has(k)))
    }
    clearTimeout(timer)
    phase = 'ready'
    emit({ type: 'ready' })
  }

  function finish(response) {
    const turn = current
    current = undefined
    clearTimeout(timer)
    if (response.status === 'cancelled' || response.status === 'canceled') {
      emit({ type: 'usage', usage: usageFor(response) })
      return
    }
    const usage = usageFor(response)
    check(response.status === 'completed' && Array.isArray(response.output) &&
      response.output.length > 0 && response.output.length <= 16)
    const batch = new Map()
    for (const item of response.output) {
      check(item.status === 'completed')
      if (item.type === 'message') {
        check(item.role === 'assistant' && turn.bytes > 0)
        continue
      }
      const call = turn.calls.get(item.call_id)
      check(item.type === 'function_call' && call && !batch.has(call.id) &&
        call.name === item.name && item.id === call.item &&
        isDeepStrictEqual(call.args, argumentsFor(item, schemas.get(item.name))))
      batch.set(call.id, call)
    }
    check(batch.size === turn.calls.size)
    const generation = epoch
    if (turn.transcript && turn.bytes && !batch.size) emit(turn.transcript.finish(response.output))
    if (batch.size) {
      pending = new Set(batch.keys())
      for (const { id, name, args } of batch.values()) {
        if (phase !== 'ready' || generation !== epoch) break
        emit({ type: 'call', id, name, args })
      }
    }
    if (phase === 'ready') emit({ type: generation === epoch ? 'done' : 'usage', usage })
  }

  function handle(event) {
    const { type } = event
    check(typeof type === 'string' && type !== 'error' && !type.includes('mcp') &&
      !type.includes('search') && !event.item?.type?.startsWith('mcp'))
    if (phase !== 'ready') return configure(event)
    if (type === 'input_audio_buffer.speech_started') {
      if (inputs.has(id(event.item_id))) return
      check(inputs.size < 512)
      inputs.add(event.item_id)
      interrupt(true)
      speech = lastInput = event.item_id
      emit({ type: 'speechStart' })
    } else if (type === 'input_audio_buffer.speech_stopped') {
      if (id(event.item_id) !== speech) return
      speech = undefined
      expectResponse()
      emit({ type: 'speechEnd' })
    } else if (type === 'conversation.item.input_audio_transcription.completed') {
      if (id(event.item_id) === lastInput) {
        lastInput = undefined
        emit({ type: 'input', text: text(event.transcript, 4096) })
      }
    } else if (type === 'response.created') {
      const key = id(event.response.id)
      check(!responses.has(key) && responses.size < 256)
      responses.add(key)
      if (interrupted) {
        interrupted = false
        clearTimeout(timer)
        retire(key)
        if (!speech || !autoInterrupt) send('response.cancel')
        return
      }
      check(waiting && !current && !speech)
      waiting = false
      current = { id: key, calls: new Map(), bytes: 0, chars: 0 }
      if (deviceMode) current.transcript = deviceTranscript()
    } else if (type.startsWith('response.')) {
      const key = id(type === 'response.done' ? event.response.id : event.response_id)
      if (current?.id !== key) {
        check(responses.has(key))
        if (type === 'response.done' && cancelled.has(key)) {
          clearTimeout(cancelled.get(key))
          cancelled.delete(key)
          emit({ type: 'usage', usage: usageFor(event.response) })
        }
        return
      }
      if (type === 'response.audio.delta') {
        current.bytes += pcm(event.delta, 1024 * 1024)
        check(current.bytes <= 60 * 48000)
        current.transcript?.collect(event)
        emit({ type: 'audio', data: event.delta })
      } else if (type === 'response.audio_transcript.delta') {
        const fragment = event.delta
        check(typeof fragment === 'string' && fragment.length &&
          !/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f-\x9f\u202a-\u202e\u2066-\u2069]/u.test(fragment))
        current.chars += fragment.length
        check(current.chars <= 8192)
        if (deviceMode) current.transcript.collect(event)
        else emit({ type: 'transcript', text: fragment })
      } else if (type === 'response.function_call_arguments.done') {
        const key = id(event.call_id)
        check(schemas.has(event.name) && !calls.has(key) && current.calls.size < 8)
        calls.add(key)
        current.calls.set(key, { id: key, item: id(event.item_id), name: event.name,
          args: argumentsFor(event, schemas.get(event.name)) })
      } else if (type === 'response.done') {
        finish(event.response)
      } else current.transcript?.collect(event)
    } else if (type.startsWith('session.')) {
      throw new Error()
    }
  }

  try {
    socket = socketFactory(endpoint, { headers: { Authorization: 'Bearer ' + apiKey } })
    socket.addEventListener('message', guard(({ data }) => {
      check(typeof data === 'string' && Buffer.byteLength(data) <= 2 * 1024 * 1024)
      handle(strictJson(data))
    }))
    socket.addEventListener('close', fail)
    socket.addEventListener('error', fail)
    deadline(15000)
  } catch {
    close()
    throw new Error()
  }

  return {
    audio: guard(data => {
      check(phase === 'ready')
      pcm(data, 32000)
      send('input_audio_buffer.append', { audio: data })
    }),
    text: guard(value => {
      if (phase !== 'ready' || pending || speech || current || waiting || interrupted) return false
      lastInput = undefined
      send('conversation.item.create', { item: { type: 'message', role: 'user',
        content: [{ type: 'input_text', text: text(value, 4096) }] } })
      expectResponse()
      send('response.create')
    }),
    cancel: guard(() => {
      if (phase !== 'ready') return false
      interrupt(false)
      if (speech) {
        speech = undefined
        send('input_audio_buffer.clear')
      }
    }),
    result: guard((callId, value) => {
      if (!pending?.delete(callId)) return false
      const output = text(JSON.stringify(value), 16384)
      send('conversation.item.create', { item: { type: 'function_call_output', call_id: callId, output } })
    }),
    respond: guard(() => {
      if (!pending || pending.size) return false
      pending = undefined
      expectResponse()
      send('response.create')
    }),
    close,
  }
}
