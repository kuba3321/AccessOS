export const voiceNames = Object.freeze([
  'luna', 'selena', 'elara', 'diana', 'kalisto', 'hekate', 'lira', 'wega',
  'astra', 'leda', 'miranda', 'rea', 'talasa', 'dione', 'asteria',
  // Legacy mappings remain independent of the fifteen named voices.
  'ada', 'ewa', 'iga', 'ola', 'zosia'
])
const voiceId = (env, name) => env['ELEVENLABS_VOICE_' + name.toUpperCase()]
const failure = () => new Error('ElevenLabs unavailable')

const small = ['zero', 'jeden', 'dwa', 'trzy', 'cztery', 'pięć', 'sześć', 'siedem', 'osiem', 'dziewięć',
  'dziesięć', 'jedenaście', 'dwanaście', 'trzynaście', 'czternaście', 'piętnaście', 'szesnaście',
  'siedemnaście', 'osiemnaście', 'dziewiętnaście']
const tens = ['', '', 'dwadzieścia', 'trzydzieści', 'czterdzieści', 'pięćdziesiąt',
  'sześćdziesiąt', 'siedemdziesiąt', 'osiemdziesiąt', 'dziewięćdziesiąt']
const hundreds = ['', 'sto', 'dwieście', 'trzysta', 'czterysta', 'pięćset', 'sześćset',
  'siedemset', 'osiemset', 'dziewięćset']
const scales = [null, ['tysiąc', 'tysiące', 'tysięcy'], ['milion', 'miliony', 'milionów'],
  ['miliard', 'miliardy', 'miliardów']]

function form(n, one, few, many) {
  if (n === 1) return one
  const digit = n % 10
  return digit >= 2 && digit <= 4 && (n % 100 < 12 || n % 100 > 14) ? few : many
}

function numberWords(n) {
  if (!n) return small[0]
  const words = []
  for (let scale = scales.length - 1; scale >= 0; scale--) {
    const group = Math.floor(n / (1000 ** scale)) % 1000
    if (!group) continue
    if (group >= 100) words.push(hundreds[Math.floor(group / 100)])
    const rest = group % 100
    if (rest >= 20) words.push(tens[Math.floor(rest / 10)])
    const last = rest < 20 ? rest : rest % 10
    if (last && !(scale && group === 1)) words.push(small[last])
    if (scale) words.push(form(group, ...scales[scale]))
  }
  return words.join(' ')
}

// Match the whole candidate before validating grouping. An invalid number must not
// fall through to a valid-looking suffix. Keep dates, addresses and other currencies intact.
const candidate = /(?:([+\-−])\p{Zs}?)?(\d[\d\p{Zs}.,]*)(?:zł|pln)(?![\p{L}\p{M}\p{N}_])/giu
const amount = /^(0|[1-9]\d{0,11}|[1-9]\d{0,2}(?:[ \u00a0\u202f]\d{3}){1,3})(?:,(\d{1,2}))?$/
// A sign immediately after a number may be a range separator, not a negative price.
const attached = /[\p{L}\p{M}_.,/’']$|[\p{Pd}+−±]\p{Zs}*$|\p{N}(?:\p{Zs}*[:/.,_’'])?\p{Zs}*$/u

// Both the preflight budget and the actual request use this idempotent expansion.
export function speechText(text) {
  return text.replace(candidate, (raw, sign, number, offset) => {
    const match = amount.exec(number.trimEnd())
    if (!match || attached.test(text.slice(0, offset))) return raw
    const zl = Number(match[1].replace(/\p{Zs}/gu, ''))
    const gr = Number((match[2] ?? '').padEnd(2, '0'))
    const units = []
    if (zl || !gr) units.push(numberWords(zl) + ' ' + form(zl, 'złoty', 'złote', 'złotych'))
    if (gr) units.push(numberWords(gr) + ' ' + form(gr, 'grosz', 'grosze', 'groszy'))
    const prefix = sign === '+' ? 'plus ' : sign ? 'minus ' : ''
    return prefix + units.join(' i ')
  })
}

// The phone may ask about availability. Never expose a key, provider ID or rejected response.
export function elevenVoices(env = process.env) {
  if (!['global', 'eu'].includes(env.ELEVENLABS_REGION) ||
      !['zero', 'standard'].includes(env.ELEVENLABS_RETENTION) ||
      !env.ELEVENLABS_API_KEY?.trim()) return []
  return voiceNames.filter(name => {
    const id = voiceId(env, name)
    return /^[a-zA-Z0-9]{20}$/.test(id ?? '') &&
      !voiceNames.some(other => name !== other && voiceId(env, other) === id)
  })
}

function compatiblePcm(contentType) {
  const [type, ...params] = (contentType ?? '').toLowerCase().split(';').map(part => part.trim())
  if (!['audio/pcm', 'audio/x-pcm', 'application/octet-stream'].includes(type)) return false
  // Inspect every occurrence so a repeated parameter cannot hide a conflict.
  return params.every(param => {
    const name = param.split('=', 1)[0].trim()
    if (name === 'rate') return /^rate\s*=\s*(?:24000|"24000")$/.test(param)
    if (name === 'channels') return /^channels\s*=\s*(?:1|"1")$/.test(param)
    return true
  })
}

// Owner-only check on the isolated revision. Never relay plan, identifiers,
// returned messages or billing details to a phone or a model.
export async function voiceAllowance101(env=process.env,request=fetch) {
  const host=env.ELEVENLABS_REGION==='eu'?'https://api.eu.residency.elevenlabs.io':'https://api.elevenlabs.io'
  const response=await request(host+'/v1/user/subscription',{headers:{'xi-api-key':env.ELEVENLABS_API_KEY},
    signal:AbortSignal.timeout(6000),redirect:'error'})
  if(!response.ok){
    await response.body?.cancel()
    return {status:response.status}
  }
  const {character_count:used,character_limit:limit}=await response.json()
  if(![used,limit].every(x=>Number.isSafeInteger(x)&&x>=0))return {status:502}
  return {limit,used}
}
const knownFailures101 = new Set(['quota_exceeded','missing_permissions','voice_not_found','model_not_found',
  'too_many_concurrent_requests','system_busy','detected_unusual_activity','invalid_api_key','invalid_voice_id',
  'voice_not_allowed','subscription_required','insufficient_credits','model_deprecated','rate_limit_exceeded'])
export async function eleven({ voice, text, signal, onUsage, onIssue }, { env = process.env, request = fetch } = {}) {
  if (!elevenVoices(env).includes(voice) || !(signal instanceof AbortSignal) || signal.aborted ||
      typeof text !== 'string' || !text.trim() || text.length > 450) throw failure()
  text = speechText(text)
  if (text.length > 450) throw failure()
  const origin = env.ELEVENLABS_REGION === 'eu'
    ? 'https://api.eu.residency.elevenlabs.io' : 'https://api.elevenlabs.io'
  const url = new URL('/v1/text-to-speech/' + voiceId(env, voice) + '/stream', origin)
  url.searchParams.set('output_format', 'pcm_24000')
  url.searchParams.set('enable_logging', String(env.ELEVENLABS_RETENTION === 'standard'))
  const active = AbortSignal.any([signal, AbortSignal.timeout(60000)])
  let response
  try {
    response = await request(url, {
      method: 'POST', redirect: 'error', signal: active,
      headers: { 'xi-api-key': env.ELEVENLABS_API_KEY, 'content-type': 'application/json' },
      body: JSON.stringify({ text, language_code: 'pl', model_id: 'eleven_flash_v2_5' })
    })
    if (response.status !== 200 && onIssue) {
      let reason
      const reader=response.body?.getReader()
      if(reader) {
        try {
          const buf=Buffer.alloc(8192)
          let used=0
          while(true){
            const {done,value}=await reader.read()
            if(done){reason=JSON.parse(buf.toString('utf8',0,used))?.detail?.status;break}
            if(value.byteLength>buf.length-used)break
            buf.set(value,used)
            used+=value.byteLength
          }
        } catch {} finally { void reader.cancel().catch(()=>{}) }
      }
      onIssue(knownFailures101.has(reason)?reason:'http_'+response.status)
      throw failure()
    }
    const cost = response.headers.get('character-cost')
    onUsage?.({ characters: /^\d{1,9}$/.test(cost ?? '') ? Number(cost) : null })
    if (active.aborted || response.status !== 200 || !response.body ||
        !compatiblePcm(response.headers.get('content-type'))) {
      onIssue?.('format')
      throw failure()
    }
    return pcmFrames(response.body, active)
  } catch {
    await response?.body?.cancel().catch(() => {})
    throw failure()
  }
}

// A network read may bisect a sample. Never acknowledge a cut-off last frame as complete.
async function* pcmFrames(body, signal) {
  let total = 0
  let pending
  try {
    for await (const chunk of body) {
      total += chunk.byteLength
      if (signal.aborted || total > 24000 * 2 * 60) throw failure()
      const bytes = pending === undefined ? chunk : Buffer.concat([Buffer.of(pending), chunk])
      const end = bytes.length - (bytes.length % 2)
      pending = bytes[end]
      if (end > 0) yield bytes.subarray(0, end)
    }
    if (signal.aborted || total === 0 || pending !== undefined) throw failure()
  } catch {
    throw failure()
  }
}
