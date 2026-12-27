// Codecs only translate data. Network, cancellation, limits and billing stay here.
function check(ok) {
  if (!ok) throw Error('Invalid generation')
}

const jpegPrefix = 'data:image/jpeg;base64,'

function chatMessage({ role, content, call, responseTo, jpeg }) {
  if (jpeg) return { role, content: [
    { type: 'text', text: content }, { type: 'image_url', image_url: { url: jpegPrefix + jpeg } }
  ] }
  if (call) return { role, content, tool_calls: [{ type: 'function', id: call.id,
    function: { name: call.name, arguments: call.arguments } }] }
  if (responseTo) return { role, content, tool_call_id: responseTo }
  return { role, content }
}

export function chatCodec(kind) {
  return {
    tools: true, structured: true, vision: true, streaming: true, auth: 'bearer',
    encode({ model, messages, tools, toolChoice, schema, temperature, maxOutput }) {
      return {
        model, messages: messages.map(chatMessage), stream: true, stream_options: { include_usage: true }, temperature,
        max_completion_tokens: maxOutput, ...(kind === 'qwen' ? { enable_thinking: false } : {}),
        ...(schema ? { response_format: { type: 'json_schema', json_schema: schema } } : {}),
        ...(tools.length ? {
          tools: tools.map(fn => ({ type: 'function', function: fn })),
          parallel_tool_calls: false, tool_choice: toolChoice
        } : {})
      }
    },
    decode(chunk, validate) {
      validate('frame', !chunk.error && Array.isArray(chunk.choices))
      if (chunk.choices.length === 0 && chunk.usage) {
        const { prompt_tokens: input, completion_tokens: output, total_tokens: total } = chunk.usage
        return { usage: { input, output, total } }
      }
      validate('delta', chunk.choices.length === 1 && chunk.usage == null)
      const { index, delta, finish_reason: reason } = chunk.choices[0]
      validate('finish', index === 0 && (reason == null || reason === 'stop' || reason === 'tool_calls'))
      validate('delta', delta && !delta.function_call && !delta.refusal && !delta.reasoning_content &&
        (delta.role == null || delta.role === 'assistant'))
      const calls = delta.tool_calls
      validate('delta', calls == null || Array.isArray(calls) && calls.length <= 1)
      const part = calls?.[0]
      if (calls?.length) {
        const fn = part?.function
        validate('delta', part?.index === 0 && fn && typeof fn === 'object' && !Array.isArray(fn) &&
          (part.type === 'function' || part.type == null && !fn.name) &&
          (part.id == null || typeof part.id === 'string') &&
          (fn.name == null || typeof fn.name === 'string') &&
          (fn.arguments == null || typeof fn.arguments === 'string'))
      }
      return {
        text: delta.content,
        call: part && { id: part.id, name: part.function.name, arguments: part.function.arguments },
        finish: reason == null ? null : reason === 'stop' ? 'text' : 'tool'
      }
    }
  }
}

function requestFor(body, provider) {
  const { capabilities, max, maxInput, model, temp } = provider
  const { messages, tools = [], tool_choice: toolChoice, response_format: format } = body
  check(Array.isArray(messages) && messages.length && Array.isArray(tools))
  check(!tools.length || capabilities.tools && ['auto', 'required'].includes(toolChoice) &&
    tools.every(t => t.type === 'function' && typeof t.function?.name === 'string'))
  check(!format || capabilities.structured && format.type === 'json_schema' && format.json_schema?.schema)
  const maxOutput = Math.min(body.max_completion_tokens ?? max, max)
  check(Number.isSafeInteger(maxOutput) && maxOutput > 0)

  // A text budget counts UTF-8 bytes conservatively. Base64 is transport only.
  // Reserve a separate allowance for at most one locally supplied JPEG.
  let jpeg
  const turns = messages.map(({ role, content, tool_calls, tool_call_id }) => {
    check(['system', 'assistant', 'user', 'tool'].includes(role))
    if (role === 'tool') {
      check(capabilities.tools && typeof content === 'string' && typeof tool_call_id === 'string' && tool_call_id)
      return { role, content, responseTo: tool_call_id }
    }
    if (tool_calls) {
      check(capabilities.tools && role === 'assistant' && typeof content === 'string' &&
        Array.isArray(tool_calls) && tool_calls.length === 1)
      const { id, type, function: fn } = tool_calls[0]
      check(type === 'function' && typeof id === 'string' && id && typeof fn.name === 'string' &&
        typeof fn.arguments === 'string')
      return { role, content, call: { id, name: fn.name, arguments: fn.arguments } }
    }
    if (typeof content === 'string') return { role, content }
    check(!jpeg && capabilities.vision && role === 'user' && Array.isArray(content) && content.length === 2 &&
      content[0].type === 'text' && typeof content[0].text === 'string' && content[1].type === 'image_url')
    const url = content[1].image_url?.url
    check(typeof url === 'string' && url.length <= jpegPrefix.length + 330000 && url.startsWith(jpegPrefix + '/9j/'))
    jpeg = url.slice(jpegPrefix.length)
    const bytes = Buffer.from(jpeg, 'base64')
    check(bytes.toString('base64') === jpeg && bytes.readUInt16BE(bytes.length - 2) === 0xffd9)
    return { role, content: content[0].text, jpeg }
  })
  const request = { model, messages: turns, tools: tools.map(t => t.function), toolChoice, schema: format?.json_schema,
    temperature: body.temperature === 0 ? 0 : temp / 100, maxOutput }
  const text = JSON.stringify(request, (key, value) => key === 'jpeg' ? undefined : value)
  check(Buffer.byteLength(text) + (jpeg ? 4096 : 0) <= maxInput)
  return request
}

export function providerAdapter(config, codec, key) {
  const provider = {
    ...config,
    supports(body) {
      try { if(codec.quote)provider.quote(body); else requestFor(body, config); return true } catch { return false }
    },
    quote(body) { return codec.quote ? codec.quote(provider.adapt(body),config) : config.reserve },
    adapt(body) {
      return codec.encode(requestFor(body, config),body)
    },
    chunks(options, body) {
      return exchange(provider, codec, options, body)
    }
  }
  // Old server code can read the key. It is not included in spreads or JSON.
  Object.defineProperty(provider, 'key', { value: key })
  return Object.freeze(provider)
}

function cost({ input, output, total }, provider) {
  check(Number.isSafeInteger(input) && input > 0 && input <= provider.maxInput)
  check(Number.isSafeInteger(output) && output > 0 && output <= provider.maxBilled && input + output === total)
  return { input, output, usd: (input * provider.input + output * provider.output) / 1e9 }
}

// A caller can cancel after the last SSE event, while HTTP is still waiting for EOF.
async function* bytesFrom(body, signal) {
  const reader = body.getReader()
  const cancel = () => { reader.cancel().catch(() => {}) }
  signal.addEventListener('abort', cancel, { once: true })
  try {
    while (true) {
      signal.throwIfAborted()
      const { done, value } = await reader.read()
      signal.throwIfAborted()
      if (done) return
      yield value
    }
  } finally {
    signal.removeEventListener('abort', cancel)
    cancel()
    reader.releaseLock()
  }
}

async function* packets(body, signal, streaming, responses) {
  const decoder = new TextDecoder('utf-8', { fatal: true })
  let pending = '', bytes = 0
  for await (const chunk of bytesFrom(body, signal)) {
    bytes += chunk.byteLength
    check(bytes <= 512 * 1024)
    pending += decoder.decode(chunk, { stream: true })
    if (!streaming) continue
    const parts = pending.split('\n')
    pending = parts.pop()
    check(pending.length <= (responses?256*1024:16384))
    for (const line of parts) {
      if (!line.trim() || line.startsWith(':')) continue
      if(responses && line.startsWith('event: '))continue
      check(line.length <= (responses?256*1024:16384) && line.startsWith('data:'))
      yield line.slice(5).trim()
    }
  }
  pending += decoder.decode()
  if (streaming) check(!pending.trim())
  else yield pending
}

async function* exchange(provider, codec, options, body) {
  const { signal, onUsage, onProviderError = options.onQwenError, fetchImpl = fetch } = options
  signal.throwIfAborted()
  const started = performance.now()
  const elapsed = () => Math.round(performance.now() - started)
  const receipt = usage => ({ ...(codec.cost??cost)(usage, provider), qwenUsageMs: elapsed() })
  const { streaming } = provider.capabilities
  const accept = streaming ? 'text/event-stream' : 'application/json'
  const auth = codec.auth === 'x-api-key' ? { 'x-api-key': provider.key } : { authorization: 'Bearer ' + provider.key }
  let stage = 'request', qwenFirstMs, bill, stopped = false, done = false, callId
  const validate = (code, ok) => {
    if (ok) return
    stage = ['frame', 'delta', 'finish'].includes(code) ? code : 'frame'
    throw Error('Invalid generation')
  }
  try {
    const encoded = JSON.stringify(provider.adapt(body))
    check(encoded && Buffer.byteLength(encoded) <= 512 * 1024)
    const offered = new Set(body.tools?.map(t => t.function.name))
    signal.throwIfAborted()
    stage = 'fetch'
    options.beforeDispatch?.()
    const response = await fetchImpl(provider.endpoint, {
      method: 'POST', signal, redirect: 'error', body: encoded,
      headers: { ...auth, 'content-type': 'application/json', accept }
    })
    stage = 'http'
    if (signal.aborted || response.status !== 200 || !response.body ||
        response.headers.get('content-type')?.split(';')[0].trim().toLowerCase() !== accept) {
      response.body?.cancel().catch(() => {})
      check(false)
    }
    stage = 'stream'
    for await (const packet of packets(response.body, signal, streaming,provider.kind==='openai')) {
      signal.throwIfAborted()
      stage = 'frame'
      check(!done && (!bill || packet === '[DONE]'))
      if (streaming && packet === '[DONE]') {
        stage = 'done'
        check(stopped && bill)
        done = true
        continue
      }
      const frame = codec.decode(JSON.parse(packet), validate,provider)
      if(!frame && provider.kind==='openai')continue
      if (!stopped) {
        stage = 'finish'
        const { finish, text, call } = frame
        check(finish === 'tool' || finish === 'text' || streaming && finish == null)
        stage = 'delta'
        check(text == null || typeof text === 'string')
        check(!streaming || provider.kind==='openai' || frame.usage == null)
        const delta = { content: text }
        if (call != null) {
          check(typeof call === 'object' && !Array.isArray(call))
          stage = 'plan'
          if (callId === undefined) {
            check(offered.has(call.name) && typeof call.id === 'string' && call.id.length > 0 && call.id.length <= 256)
            callId = call.id
          } else {
            check((call.name == null || call.name === '') && (call.id == null || call.id === callId) &&
              typeof call.arguments === 'string' && call.arguments.length > 0)
          }
          delta.tool_calls = [{ index: 0, id: call.id, type: 'function',
            function: { name: call.name, arguments: call.arguments } }]
        }
        if (text?.trim() || call) qwenFirstMs ??= elapsed()
        if (!streaming || provider.kind==='openai') {
          stage = 'plan'
          check((finish === 'tool') === Boolean(call) && (!call || !text?.trim()))
          stage = 'usage'
          bill = receipt(frame.usage)
          done = true
        }
        stage = 'plan'
        yield { delta, reason: finish == null ? null : finish === 'tool' ? 'tool_calls' : 'stop' }
        stopped = finish != null
      } else {
        stage = 'usage'
        check(Object.keys(frame).length === 1)
        bill = receipt(frame.usage)
      }
      stage = 'stream'
    }
    signal.throwIfAborted()
    stage = 'done'
    check(done && stopped && bill)
    onUsage({ ...bill, qwenFirstMs })
    stage = null
  } catch {
    signal.throwIfAborted()
    throw Error('Generation unavailable')
  } finally {
    if (stage && !signal.aborted) onProviderError?.(stage)
  }
}
