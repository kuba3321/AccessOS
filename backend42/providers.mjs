import {openaiConfig, responses101} from './openai101.mjs'
import { chatCodec, providerAdapter } from './adapter70.mjs'

// Only the deployment selects models, credentials, codecs, destinations and prices.
const singapore = 'https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1/chat/completions'
export const defaultModel = 'qwen3.8-flash'

function valid(ok) {
  if (!ok) throw Error('provider configuration')
}

function integer(value, min, max) {
  valid(/^\d+$/.test(value) && Number.isSafeInteger(+value) && +value >= min && +value <= max)
  return +value
}

export function providers(env, registry = {}) {
  function read(prefix) {
    const get = name => env[prefix + '_' + name]
    const kind = get('PROVIDER') ?? 'qwen'
    if(kind==='openai'){
      const key=get('API_KEY')
      valid(typeof key==='string' && /^[!-~]{1,512}$/.test(key))
      return providerAdapter(openaiConfig(prefix,get),responses101,key)
    }
    const builtin = kind === 'qwen' || kind === 'compatible'
    valid(/^[a-z][a-z0-9_-]{0,40}$/.test(kind) && (builtin || Object.hasOwn(registry, kind)))
    const codec = builtin ? chatCodec(kind) : Object.freeze({ ...registry[kind] })
    valid(typeof codec.encode === 'function' && typeof codec.decode === 'function' &&
      ['bearer', 'x-api-key'].includes(codec.auth) &&
      ['tools', 'vision', 'structured', 'streaming'].every(k => typeof codec[k] === 'boolean'))

    const standard = prefix === 'FAST' && kind === 'qwen' &&
      (get('MODEL') ?? defaultModel) === defaultModel && (get('ENDPOINT') ?? singapore) === singapore
    const model = get('MODEL') ?? (standard ? defaultModel : '')
    const endpoint = get('ENDPOINT') ?? (standard ? singapore : '')
    const key = get('API_KEY') ?? (standard ? env.QWEN_API_KEY : undefined)
    valid(typeof key === 'string' && /^[!-~]{1,512}$/.test(key) && /^[a-zA-Z0-9._/-]{1,100}$/.test(model))
    const url = URL.parse(endpoint)
    valid(url && url.protocol === 'https:' && !url.port && !url.username && !url.password &&
      endpoint === url.origin + url.pathname && /^[a-zA-Z0-9._/-]+$/.test(url.pathname) &&
      (standard || url.origin === get('APPROVED_ORIGIN')) &&
      (builtin ? url.pathname.endsWith('/chat/completions') : url.pathname === codec.path))

    function enabled(name, fallback) {
      const setting = get(name.toUpperCase())
      valid(setting === undefined || setting === 'false' || (setting === 'true' && codec[name]))
      return setting === undefined ? fallback : setting === 'true'
    }
    const capabilities = Object.freeze({
      tools: enabled('tools', codec.tools), structured: enabled('structured', codec.structured),
      vision: enabled('vision', standard && codec.vision), streaming: codec.streaming
    })
    const input = integer(get('INPUT_NANO') ?? (standard ? 150 : null), 1, 1000000)
    const output = integer(get('OUTPUT_NANO') ?? (standard ? 470 : null), 1, 1000000)
    const max = integer(get('MAX_OUTPUT') ?? 384, 96, 384)
    const temp = integer(get('TEMPERATURE_PERCENT') ?? 20, 0, 100)
    // Keep the existing ten-token accounting margin for chat completions.
    const maxBilled = max + (builtin ? 10 : 0)
    const context = integer(get('CONTEXT') ?? 32768 + maxBilled, maxBilled + 1, 1048576)
    const maxInput = Math.min(integer(get('MAX_INPUT') ?? 32768, 1, 32768), context - maxBilled)
    const reserve = maxInput * input + maxBilled * output
    return providerAdapter({ kind, model, endpoint, capabilities, input, output, max, temp,
      context, maxInput, maxBilled, reserve }, codec, key)
  }
  return Object.freeze({ fast: read('FAST'), advanced: env.ADVANCED_MODEL ? read('ADVANCED') : null })
}

export async function* modelChunks(options, body) {
  // Old callers without a configured pair pass a standalone Qwen credential.
  const provider = options.provider === undefined ? providers({ QWEN_API_KEY: options.apiKey }).fast : options.provider
  yield* provider.chunks(options, body)
}
