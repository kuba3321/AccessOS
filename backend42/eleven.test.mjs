import test from 'node:test'
import assert from 'node:assert/strict'
import { eleven, elevenVoices, speechText } from './eleven.mjs'

const env = {
  ELEVENLABS_API_KEY: 'test-only',
  ELEVENLABS_REGION: 'eu',
  ELEVENLABS_RETENTION: 'zero',
  ELEVENLABS_VOICE_ADA: 'A'.repeat(20)
}
const sentence = { voice: 'ada', text: 'Czy mam powtórzyć?' }
const options = (overrides = {}) => ({ ...sentence, signal: new AbortController().signal, ...overrides })
const audio = (chunks, headers = {}) => new Response(new ReadableStream({
  start(c) { for (const chunk of chunks) c.enqueue(Uint8Array.from(chunk)); c.close() }
}), { headers: { 'content-type': 'audio/pcm', ...headers } })
const read = async (iterable) => {
  const buffers = []
  for await (const chunk of iterable) buffers.push([...chunk])
  return buffers
}

async function spoken(text) {
  let sent
  await read(await eleven(options({ text }), { env, request: async (_, init) => {
    sent = JSON.parse(init.body).text
    return audio([[1, 2]])
  } }))
  return sent
}

test('preserve both Polish currency units in the exact preview sentence', async () => {
  assert.equal(await spoken('Kwota wynosi 123,45 zł. Czy mam powtórzyć?'),
    'Kwota wynosi sto dwadzieścia trzy złote i czterdzieści pięć groszy. Czy mam powtórzyć?')
})

test('whole amounts, zero, tenths and grosze use correct Polish forms without float rounding', async () => {
  for (const [amount, expected] of [
    ['0 zł', 'zero złotych'], ['0,00 zł', 'zero złotych'],
    ['0,01 zł', 'jeden grosz'], ['0,02 zł', 'dwa grosze'], ['0,12 zł', 'dwanaście groszy'],
    ['1,00 zł', 'jeden złoty'], ['1,01 zł', 'jeden złoty i jeden grosz'],
    ['2,4 zł', 'dwa złote i czterdzieści groszy'], ['4,04 zł', 'cztery złote i cztery grosze'],
    ['12,14 zł', 'dwanaście złotych i czternaście groszy'], ['14 zł', 'czternaście złotych'],
    ['21,21 zł', 'dwadzieścia jeden złotych i dwadzieścia jeden groszy'],
    ['22,23 zł', 'dwadzieścia dwa złote i dwadzieścia trzy grosze'],
    ['111,13 zł', 'sto jedenaście złotych i trzynaście groszy'],
    ['112,99 zł', 'sto dwanaście złotych i dziewięćdziesiąt dziewięć groszy'],
    ['1001 zł', 'tysiąc jeden złotych']
  ]) assert.equal(await spoken(amount), expected, amount)
})

test('grouped prices, explicit signs and multiple amounts leave unrelated numbers alone', async () => {
  assert.equal(await spoken('12 maja o 15:30. Ceny 1\u00a0234,56\u00a0zł i 1\u202f000\u202f000 PLN.'),
    '12 maja o 15:30. Ceny tysiąc dwieście trzydzieści cztery złote i pięćdziesiąt sześć groszy i milion złotych.')
  assert.equal(await spoken('Saldo: −12,50zł. Korekta: +2,02 PLN.'),
    'Saldo: minus dwanaście złotych i pięćdziesiąt groszy. Korekta: plus dwa złote i dwa grosze.')
  assert.equal(await spoken('1 004 012 002,10 zł'), 'miliard cztery miliony dwanaście tysięcy dwa złote i dziesięć groszy')
})

test('never reformat a numeric suffix or infer the scale of ambiguous prices', async () => {
  for (const literal of ['1.234,56 zł', '12.50 zł', '1,234.56 zł', '1,234 zł', '12, zł', ',45 zł',
    '001,20 zł', '12 34,56 zł', '1_234,56 zł', '1/2 zł', '1e5 zł', '23:50 zł',
    'ID123,45 zł', '1 234 567 890 123,99 zł', '1234567890123,45 zł', '23 złotych', '12 zł2',
    '14,40 EUR', '22,22 PLNnetto', '123,45%', 'ul. Łąkowej 8']) {
    assert.equal(await spoken(literal), literal)
  }
})

test('expanded request must still fit before making any provider request', async () => {
  let count = 0
  await assert.rejects(eleven(options({ text: 'a'.repeat(430) + ' 123,45 zł' }), {
    env, request: () => { count++; return audio([[1, 2]]) }
  }))
  assert.equal(count, 0)
})

test('preserve ambiguous ranges, distinguish unary signs and keep budget and provider aligned', async () => {
  for (const range of ['10–20 zł', '10—20 zł', '10-20 zł', '10 – 20 zł', '10– 20 zł',
    '10 -20 zł', '10 − 20 PLN', '1 200,50–1 248,01 zł', '2 ± 1 zł', '−−1 zł']) {
    assert.equal(await spoken(range), range)
  }
  for (const [amount, expected] of [
    ['Kwota: − 12,45 zł', 'Kwota: minus dwanaście złotych i czterdzieści pięć groszy'],
    ['Saldo: +\u00a02 zł', 'Saldo: plus dwa złote'],
    ['-0,09 zł', 'minus dziewięć groszy'],
    ['123,45 zł', 'sto dwadzieścia trzy złote i czterdzieści pięć groszy']
  ]) {
    const budget = speechText(amount)
    assert.equal(budget, expected)
    assert.equal(await spoken(budget), expected)
  }
})

test('stream PCM at 24 kHz with the selected Polish voice, no model fallback or history', async () => {
  const usage = []
  const requests = []
  const data = await eleven(options({ onUsage: value => usage.push(value) }), {
    env,
    request: async (url, init) => {
      requests.push({ url: new URL(url), init })
      return audio([[1], [2,3], [4,5,6]], { 'character-cost': '18' })
    }
  })
  assert.deepEqual(await read(data), [[1,2], [3,4,5,6]])
  assert.equal(requests.length, 1)
  const { url, init } = requests[0]
  assert.equal(url.origin, 'https://api.eu.residency.elevenlabs.io')
  assert.equal(url.pathname, '/v1/text-to-speech/AAAAAAAAAAAAAAAAAAAA/stream')
  assert.equal(url.searchParams.get('output_format'), 'pcm_24000')
  assert.equal(url.searchParams.get('enable_logging'), 'false')
  assert.equal(init.redirect, 'error')
  assert.equal(init.method, 'POST')
  assert.equal(init.headers['xi-api-key'], env.ELEVENLABS_API_KEY)
  assert.deepEqual(JSON.parse(init.body), { text: sentence.text, language_code: 'pl', model_id: 'eleven_flash_v2_5' })
  assert.deepEqual(usage, [{ characters: 18 }])
})

test('global endpoint and standard logging are explicit, missing cost stays unknown', async () => {
  const usage = []
  let endpoint
  const data = await eleven(options({ onUsage: value => usage.push(value) }), {
    env: { ...env, ELEVENLABS_REGION: 'global', ELEVENLABS_RETENTION: 'standard' },
    request: async url => { endpoint = new URL(url); return audio([[1,2]]) }
  })
  assert.deepEqual(await read(data), [[1,2]])
  assert.equal(endpoint.origin, 'https://api.elevenlabs.io')
  assert.equal(endpoint.searchParams.get('enable_logging'), 'true')
  assert.deepEqual(usage, [{ characters: null }])
})

test('refuse unknown mapping, empty text, missing consent settings and prior STOP before network access', async () => {
  let count = 0
  const request = () => { count++ }
  assert.deepEqual(elevenVoices(env), ['ada'])
  for (const config of [{}, { ...env, ELEVENLABS_VOICE_ADA: 'a/b' },
    { ...env, ELEVENLABS_REGION: 'us' }, { ...env, ELEVENLABS_RETENTION: '' }]) {
    assert.deepEqual(elevenVoices(config), [])
    await assert.rejects(eleven(options(), { env: config, request }))
  }
  for (const input of [{ text: '   ' }, { text: 'x'.repeat(451) }, { voice: '__proto__' },
    { voice: 'ewa' }, { voice: 'local' }, { signal: AbortSignal.abort() }]) {
    await assert.rejects(eleven(options(input), { env, request }))
  }
  assert.equal(count, 0)
})

test('do not retry, follow redirects, forward upstream errors or accept broken PCM', async () => {
  for (const request of [
    () => new Response('private', { status: 429 }),
    () => new Response('private', { status: 307 }),
    () => { throw Error('private') },
    () => audio([[1,2]], { 'content-type': 'audio/mpeg' }),
    () => audio([]), () => audio([[1,2,3]]), () => audio([new Uint8Array(2880002)])
  ]) {
    let count = 0
    await assert.rejects(async () => read(await eleven(options(), { env, request: () => { count++; return request() } })),
      error => !error.message.includes('private'))
    assert.equal(count, 1)
  }
})

test('reject conflicting PCM metadata before forwarding any audio, even with repeated parameters', async () => {
  for (const type of ['audio/pcm;rate=16000', 'Audio/X-PCM; CHANNELS="2"',
    'application/octet-stream; rate=24000; Rate = 44100', 'audio/pcm;channels=1;channels=2']) {
    const request = async () => audio([[1, 2]], { 'content-type': type })
    await assert.rejects(eleven(options(), { env, request }), /ElevenLabs unavailable/, type)
  }
})

test('allow 24 kHz mono PCM with or without explicit parameters', async () => {
  for (const type of ['audio/pcm', 'audio/x-pcm', 'application/octet-stream',
    'Audio/PCM; RATE="24000"; Channels = 1', 'audio/x-pcm; channels=1;rate=24000']) {
    const request = async () => audio([[1, 2]], { 'content-type': type })
    assert.deepEqual(await read(await eleven(options(), { env, request })), [[1, 2]], type)
  }
})

test('STOP aborts a pending response, dropping later PCM chunks', async () => {
  const session = new AbortController()
  let signal
  const stream = await eleven(options({ signal: session.signal }), { env, request: async (_, init) => {
    signal = init.signal
    return audio([[1,2], [3,4]])
  } })
  const frames = stream[Symbol.asyncIterator]()
  assert.deepEqual([...(await frames.next()).value], [1,2])
  session.abort()
  assert.equal(signal.aborted, true)
  await assert.rejects(frames.next())
})

test('voice errors expose a finite category without including untrusted service text',async()=>{
 const observed=[]
 const request=async()=>Response.json({detail:{status:'quota_exceeded',message:'untrusted content'}},{status:401})
 await assert.rejects(eleven(options({onIssue:x=>observed.push(x)}),{env,request}))
 assert.deepEqual(observed,['quota_exceeded'])
})
test('voice trial account check returns only allowance and availability without raw identity',async()=>{
 const {voiceAllowance101}=await import('./eleven.mjs')
 const quota=await voiceAllowance101(env,async(url)=> {
  assert.ok(url.endsWith('/v1/user/subscription'))
  return Response.json({character_count:4,character_limit:15,customer:'untrusted'})
 })
 assert.deepEqual(quota,{limit:15,used:4})
 assert.deepEqual(await voiceAllowance101(env,async()=>Response.json({detail:{message:'untrusted'}},{status:403})),{status:403})
})

test('unbounded error body cannot forge the quota result or occupy the parser',async()=>{
 const issues=[]
 let stopped=false
 const fake=JSON.stringify({detail:{status:'quota_exceeded'}})+' '.repeat(9000)
 const request=async()=>new Response(new ReadableStream({
  start(c){c.enqueue(Buffer.from(fake))},
  cancel(){stopped=true}
 }),{status:401,headers:{'content-length':'3'}})
 const reply=eleven(options({onIssue:x=>issues.push(x)}),{env,request})
 await assert.rejects(Promise.race([reply,new Promise((_,no)=>setTimeout(()=>no(Error('timeout')),250))]))
 assert.deepEqual(issues,['http_401'])
 assert.equal(stopped,true)
})
