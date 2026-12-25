import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createHash, randomBytes } from 'node:crypto'
import { spawn } from 'node:child_process'
import { request as httpRequest } from 'node:http'
import { once } from 'node:events'
import { setTimeout as delay } from 'node:timers/promises'
import { settings, makeServer, statistics } from './server.mjs'
import { eleven } from './eleven.mjs'

const bearer = randomBytes(32).toString('base64url')
const hash = createHash('sha256').update(bearer).digest('hex')
const headers = { authorization: 'Bearer ' + bearer, 'content-type': 'application/json; charset=utf-8' }
const turn = { text: 'Syntetyczna próba.', history: [], voices: ['local', 'ola', 'iga'] }
const speech = { voice: 'ola', text: 'Próba testowa.' }
const active = {
  DEVICE_TOKEN_SHA256: hash, QWEN_API_KEY: 'fixture', QWEN_SCOPE: 'international',
  MAX_TURNS: '100', MAX_SPEECH_CHARS: '10000'
}
const frames = async response => (await response.text()).trim().split('\n').map(l => JSON.parse(l))

async function server(t, options = {}) {
  const log = []
  const gateway = makeServer({
    ...settings(active), voices: ['ola'], log: item => log.push(item),
    turn: async function* ({ input, onUsage }) {
      onUsage({ input: 1000, output: 100, usd: 0.000197 })
      yield { type: 'voice', id: input.voices.at(-1) }
    },
    ...options
  })
  gateway.listen(0, '127.0.0.1')
  await once(gateway, 'listening')
  t.after(() => { gateway.closeAllConnections(); gateway.close() })
  const post = (body, route = '/turn', init = {}) =>
    fetch('http://127.0.0.1:' + gateway.address().port + (route.startsWith('/v2/') ? '' : '/v1') + route, {
      method: 'POST', headers, body: JSON.stringify(body), ...init
    })
  return { post, log, gateway }
}

test('v2 requires auth and respects check-only mode even before parsing', async t => {
  const { post, log } = await server(t, { maxTurns: 0 })
  assert.equal((await post(turn, '/v2/turn', { headers: {} })).status, 401)
  assert.equal((await post(null, '/v2/turn')).status, 403)
  assert.equal((await post(turn, '/v2/turn')).status, 403)
  assert.equal((await post(speech, '/v2/speech')).status, 404)
  assert.deepEqual(log, [])
})

test('v2 validates context, shares the v1 budget, keeps its own samples and never logs questions or plans', async t => {
  const received = []
  async function* plan({ input }) {
    received.push(input)
    yield { type: 'plan', steps: 'first.battery,now.battery' }
  }
  const { post, log } = await server(t, { maxTurns: 2, plan })
  const user = 'Czy zostało coś w akumulatorze?'
  const marker = '[plan:now.battery,now.charging]'
  const request = answer => ({ ...turn, history: [{ user, answer }] })
  for (const bad of [null, { ...turn, text: '' }, { ...turn, fact: '50%' }, { ...turn, voices: ['iga'] },
    ...['[plan:]', '[plan:last.fake]', '[plan:now.wifi,now.wifi]', '[plan:now.time] 13:15', '[battery]',
      'Bateria ma 50 procent.', 'Internet działa.', 'Mila działa lokalnie.', 'Jest dwunasta.'].map(request)]) {
    assert.equal((await post(bad, '/v2/turn')).status, 400, JSON.stringify(bad))
  }
  assert.equal((await post(request(marker))).status, 400)
  assert.deepEqual(received, [])
  assert.equal((await post(turn)).status, 200)
  const result = await post(request(marker), '/v2/turn')
  assert.equal(result.status, 200)
  assert.equal(result.headers.get('x-mila-control'),'62')
  assert.equal(result.headers.get('x-mila-features'),'control63')
  assert.deepEqual(await frames(result), [{ type: 'plan', steps: 'first.battery,now.battery' }, { type: 'done' }])
  assert.deepEqual(received, [{ ...request(marker), voices: ['local', 'ola'] }])
  assert.equal((await post(turn)).status, 429)
  assert.equal((await post(turn, '/v2/turn')).status, 429)
  assert.deepEqual(log.map(item => item.samples), [1, 1])
  assert.doesNotMatch(JSON.stringify(log), /ola|Syntetyczna|fixture|battery|akumulator/)
})

test('v2 disconnect aborts waiting provider and excludes concurrent v1 calls', { timeout: 5000 }, async t => {
  const started = Promise.withResolvers()
  const logged = Promise.withResolvers()
  const controller = new AbortController()
  const { post } = await server(t, { maxTurns: 2, log: logged.resolve,
    plan: async function* ({ signal }) {
      started.resolve()
      await once(signal, 'abort')
      yield { type: 'plan', steps: 'now.battery' }
    } })
  const pending = post(turn, '/v2/turn', { signal: controller.signal })
  await Promise.race([started.promise, pending.then(result => assert.fail('Unexpected ' + result.status))])
  assert.equal((await post(turn)).status, 429)
  controller.abort()
  await assert.rejects(pending, { name: 'AbortError' })
  const stats = await logged.promise
  assert.equal(stats.outcome, 'cancel')
  assert.equal(stats.firstMs, undefined)
  assert.equal((await post(turn)).status, 200)
  assert.equal((await post(turn)).status, 429)
})

test('live configuration requires explicit Qwen scope, key, non-test token hash and finite allowances', () => {
  for (const [k,v] of [
    ['DEVICE_TOKEN_SHA256', bearer], ['DEVICE_TOKEN_SHA256', ''],
    ['DEVICE_TOKEN_SHA256', createHash('sha256').update('A'.repeat(43)).digest('hex')],
    ['QWEN_SCOPE','global'], ['QWEN_API_KEY', ''], ['MAX_TURNS', '0'],
    ['MAX_TURNS', 'Infinity'], ['MAX_SPEECH_CHARS', '-1']
  ]) assert.throws(() => settings({ ...active, [k]:v }))
})

test('only an explicit zero and no provider keys permit an authenticated check without Qwen', () => {
  const check = { DEVICE_TOKEN_SHA256: hash, MAX_TURNS: '0' }
  for (const env of [check, { ...check, MAX_SPEECH_CHARS: '0' }]) {
    const config = settings(env)
    assert.equal(config.maxTurns, 0)
    assert.equal(config.maxSpeechChars, 0)
    assert.equal(config.apiKey, undefined)
    assert.deepEqual(config.voices, [])
  }
  for (const bad of [
    { DEVICE_TOKEN_SHA256: '' }, { DEVICE_TOKEN_SHA256: createHash('sha256').update('A'.repeat(43)).digest('hex') },
    { MAX_TURNS: '1' }, { MAX_TURNS: '' }, { MAX_TURNS: undefined }, { MAX_TURNS: '  ' },
    { MAX_TURNS: '-0' }, { MAX_TURNS: '0e0' }, { MAX_SPEECH_CHARS: '1' },
    { QWEN_API_KEY: 'fixture' }, { ELEVENLABS_API_KEY: 'fixture' }
  ]) assert.throws(() => settings({ ...check, ...bad }))
})

test('check mode denies both POSTs before body validation even with adapters and speech allowance', async t => {
  let calls = 0
  const forbidden = async function* () { calls++; throw Error() }
  const { post, log } = await server(t, { maxTurns: 0, turn: forbidden, speech: forbidden })
  for (const [body, route] of [[turn, '/turn'], [speech, '/speech']]) {
    assert.equal((await post(body, route, { headers: {} })).status, 401)
    for (const data of [body, null]) {
      const response = await post(data, route)
      assert.equal(response.status, 403)
      assert.equal(await response.text(), '')
    }
  }
  const catalog = await post(undefined, '/voices', { method: 'GET' })
  assert.equal(catalog.headers.get('x-mila-mode'), 'check')
  assert.deepEqual(await catalog.json(), { voices: ['local'] })
  assert.equal(calls, 0)
  assert.deepEqual(log, [])
})

// Each child gets only a synthetic token hash, no inherited provider configuration.
async function checkProcess(t, tokenHash) {
  const code = [
    "import { makeServer, settings } from './server.mjs'",
    'globalThis.fetch = () => process.exit(91)',
    'const gateway = makeServer(settings(process.env))',
    "gateway.listen(0, '127.0.0.1', () => process.send(gateway.address().port))",
    "process.once('disconnect', () => gateway.close())"
  ].join('\n')
  const child = spawn(process.execPath, ['--input-type=module', '--eval', code], {
    cwd: import.meta.dirname, stdio: ['ignore', 'ignore', 'ignore', 'ipc'], windowsHide: true,
    env: { DEVICE_TOKEN_SHA256: tokenHash, MAX_TURNS: '0', MAX_SPEECH_CHARS: '0' }, timeout: 8000
  })
  const exit = once(child, 'exit')
  const stop = async () => {
    if (child.connected) child.disconnect()
    assert.deepEqual(await exit, [0, null])
  }
  t.after(stop)
  const [port] = await Promise.race([once(child, 'message'), exit.then(() => { throw Error('Unexpected shutdown') })])
  const request = (route, auth = headers, body) => fetch('http://127.0.0.1:' + port + '/v1/' + route, {
    headers: auth, method: body ? 'POST' : 'GET', body: JSON.stringify(body)
  })
  return { request, stop }
}

test('check mode holds on two concurrent processes and after restart with a revoked device code', async t => {
  async function verify({ request }, auth) {
    assert.equal((await request('voices', {})).status, 401)
    const catalog = await request('voices', auth)
    assert.equal(catalog.status, 200)
    assert.equal(catalog.headers.get('x-mila-mode'), 'check')
    assert.deepEqual(await catalog.json(), { voices: ['local'] })
    assert.equal((await request('turn', auth, turn)).status, 403)
    assert.equal((await request('speech', auth, speech)).status, 403)
  }
  const processes = await Promise.all([checkProcess(t, hash), checkProcess(t, hash)])
  await Promise.all(processes.map(p => verify(p, headers)))
  await Promise.all(processes.map(p => p.stop()))
  const rotated = randomBytes(32).toString('base64url')
  const next = await checkProcess(t, createHash('sha256').update(rotated).digest('hex'))
  assert.equal((await next.request('voices', headers)).status, 401)
  await verify(next, { ...headers, authorization: 'Bearer ' + rotated })
})

test('anonymous, malformed, invalid or oversized requests never reach either provider', async t => {
  let calls = 0
  const stop = async function* () { calls++; throw Error() }
  const { post } = await server(t, { turn: stop, speech: stop })
  for (const auth of ['', 'Bearer ' + 'A'.repeat(43), 'Bearer ' + hash, headers.authorization + '=']) {
    assert.equal((await post(turn, '/turn', { headers: { ...headers, authorization: auth } })).status, 401)
  }
  for (const body of [null, [], { ...turn, text: 'a'.repeat(501) }, { ...turn, extra: 'x' },
    { ...turn, text: ' ' }, { ...turn, voices: [] }, { ...turn, voices: ['local','local'] },
    { ...turn, voices: ['x'] }, { ...turn, history: [{ user: 'p', answer:'q', value:1 }] },
    { ...turn, history: new Array(7).fill({ user: 'p', answer: 'q' }) }]) {
    assert.equal((await post(body)).status, 400)
  }
  for (const voice of ['local','iga','unknown']) assert.equal((await post({ ...speech, voice }, '/speech')).status, 400)
  assert.equal((await post({ ...speech, text: 'x'.repeat(451) }, '/speech')).status, 400)
  assert.equal((await post(turn, '/turn?q=bad')).status, 404)
  assert.equal((await post(turn, '/turn', { headers: { ...headers, 'content-type': 'text/plain' } })).status, 400)
  assert.equal((await post(turn, '/turn', { body: Buffer.from([255]) })).status, 400)
  assert.equal((await post(turn, '/turn', { body: 'x'.repeat(65537) })).status, 413)
  assert.equal(calls, 0)
})

test('voices listing is authenticated, selected voice intersects configured ids, response ends in done', async t => {
  const { post, log } = await server(t)
  assert.equal((await post(undefined, '/voices', { method: 'GET', headers: {} })).status, 401)
  const list = await post(undefined, '/voices', { method:'GET' })
  assert.equal(list.headers.get('x-mila-mode'), null)
  assert.deepEqual(await list.json(), { voices: ['local', 'ola'] })
  const result = await post(turn)
  assert.equal(result.status, 200)
  assert.match(result.headers.get('content-type'), /^application\/x-ndjson/)
  assert.match(result.headers.get('cache-control'), /no-store/)
  assert.deepEqual(await frames(result), [{ type:'voice', id:'ola' }, { type:'done' }])
  assert.equal(log.at(-1).usd, 0.000197)
  assert.doesNotMatch(JSON.stringify(log), /ola|Syntetyczna|fixture/)
})

const voiceConfig = {
  ...active, ELEVENLABS_API_KEY: 'synthetic', ELEVENLABS_REGION: 'eu', ELEVENLABS_RETENTION: 'zero'
}

test('all 15 voice choices and five legacy names route to distinct library voices under one budget', async t => {
  const names = ['luna', 'selena', 'elara', 'diana', 'kalisto', 'hekate', 'lira', 'wega',
    'astra', 'leda', 'miranda', 'rea', 'talasa', 'dione', 'asteria', 'ada', 'ewa', 'iga', 'ola', 'zosia']
  const ids = names.map((_, i) => String(i + 1).padStart(20, '0'))
  const env = { ...voiceConfig, MAX_SPEECH_CHARS: String(names.length * speech.text.length) }
  names.forEach((name, i) => { env['ELEVENLABS_VOICE_' + name.toUpperCase()] = ids[i] })
  const paths = []
  const request = async url => {
    paths.push(url.pathname)
    return new Response(new Uint8Array(2), { headers: { 'content-type': 'audio/pcm' } })
  }
  const { post, log } = await server(t, {
    ...settings(env), speech: options => eleven(options, { env, request })
  })
  const catalog = await (await post(undefined, '/voices', { method: 'GET' })).json()
  assert.deepEqual(catalog.voices, ['local', ...names])
  assert.deepEqual(paths, [])
  for (const voice of names) {
    const result = await post({ ...speech, voice }, '/speech')
    assert.equal(result.status, 200, voice)
    assert.equal((await result.arrayBuffer()).byteLength, 2)
  }
  assert.equal((await post({ ...speech, voice: 'luna' }, '/speech')).status, 429)
  assert.deepEqual(paths, ids.map(id => '/v1/text-to-speech/' + id + '/stream'))
  assert.doesNotMatch(JSON.stringify(log), /luna|asteria|synthetic|Próba|0000000000/)
})

test('partial discovery drops ambiguous, invalid and unknown mappings without substituting a voice', async t => {
  const env = { ...voiceConfig, ELEVENLABS_VOICE_ADA: 'A'.repeat(20), ELEVENLABS_VOICE_LUNA: 'A'.repeat(20),
    ELEVENLABS_VOICE_REA: 'R'.repeat(20), ELEVENLABS_VOICE_DIONE: 'invalid',
    ELEVENLABS_VOICE_OTHER: 'X'.repeat(20) }
  const { post, log } = await server(t, { ...settings(env), speech: () => { throw Error() } })
  const list = await post(undefined, '/voices', { method: 'GET' })
  assert.deepEqual(await list.json(), { voices: ['local', 'rea'] })
  for (const voice of ['ada', 'luna', 'dione', 'other', 'asteria', env.ELEVENLABS_VOICE_REA]) {
    assert.equal((await post({ ...speech, voice }, '/speech')).status, 400, voice)
  }
  assert.deepEqual(log, [])
  assert.deepEqual(settings({ ...env, MAX_SPEECH_CHARS: '0' }).voices, [])
})

test('metrics distinguish refusals without logging the rejected text or extending mobile frames', async t => {
  const { post, log } = await server(t, { turn: async function* ({ onRefusal }) {
    onRefusal?.('source')
    yield { type: 'refuse' }
  } })
  const response = await post(turn)
  assert.deepEqual(await frames(response), [{ type: 'refuse' }, { type: 'done' }])
  assert.equal(log[0].refusal, 'source')
  assert.doesNotMatch(JSON.stringify(log), /ola|Syntetyczna|fixture/)
})

test('turn and speech overlap, excess in-flight calls are rejected', async t => {
  const signals = []
  const first = { type: 'say', text: 'Pierwsze zdanie.' }
  async function* hold({ signal, input }) {
    signals.push(signal)
    yield input ? first : new Uint8Array([0, 0])
    await once(signal, 'abort')
  }
  const { post } = await server(t, { turn: hold, speech: hold })
  const a = await post(turn)
  const b = await post(speech, '/speech')
  assert.match(b.headers.get('content-type'), /^audio\/pcm/)
  assert.deepEqual(JSON.parse(new TextDecoder().decode((await a.body.getReader().read()).value)), first)
  assert.deepEqual((await b.body.getReader().read()).value, new Uint8Array([0, 0]))
  assert.equal((await post(turn)).status, 429)
  assert.equal((await post(speech, '/speech')).status, 429)
  assert.ok(signals.every(s => !s.aborted))
})

test('disconnect during upload starts no provider and leaves the allowance for the next request', { timeout: 5000 }, async t => {
  const { post, log, gateway } = await server(t, { maxTurns: 1 })
  const arrival = once(gateway, 'request')
  const upload = httpRequest({ host: '127.0.0.1', port: gateway.address().port,
    method: 'POST', path: '/v1/turn', headers })
  upload.on('error', () => {}) // The client deliberately closes its own socket.
  upload.flushHeaders()
  const [req] = await arrival
  const chunk = once(req, 'data')
  // Aborting a chunked body can raise a parser error before the socket closes.
  const errors = []
  req.socket.on('error', error => errors.push(error.code))
  const close = new Promise(resolve => req.socket.once('close', resolve))
  upload.write('{"text":"')
  await chunk
  upload.destroy()
  await close
  for (const code of errors) assert.equal(code, 'HPE_INVALID_EOF_STATE')
  assert.deepEqual(log, [])
  assert.equal((await post(turn)).status, 200)
})

test('disconnect while waiting aborts either provider and consumes just the started call', { timeout: 5000 }, async t => {
  for (const [body, route] of [[turn, '/turn'], [speech, '/speech']]) {
    const started = Promise.withResolvers()
    const logged = Promise.withResolvers()
    const stop = new AbortController()
    async function* wait({ signal }) {
      started.resolve()
      await once(signal, 'abort')
      yield route === '/turn' ? { type: 'end' } : new Uint8Array(2)
    }
    const { post } = await server(t, {
      turn: wait, speech: wait, maxTurns: 1, maxSpeechChars: speech.text.length, log: logged.resolve
    })
    const pending = post(body, route, { signal: stop.signal })
    await started.promise
    stop.abort()
    await assert.rejects(pending, { name: 'AbortError' })
    const stats = await logged.promise
    assert.equal(stats.outcome, 'cancel')
    assert.equal(stats.firstMs, undefined)
    assert.equal((await post(body, route)).status, 429)
  }
})

test('disconnect after first packet aborts upstream, releases slots and discards late packets', async t => {
  for (const route of ['/turn', '/speech']) {
    const stopped = Promise.withResolvers()
    async function* wait({ signal }) {
      yield route === '/turn' ? { type: 'say', text: 'Test.' } : new Uint8Array([0, 0])
      await once(signal, 'abort')
      stopped.resolve()
      yield null
    }
    const { post } = await server(t, { turn: wait, speech: wait })
    const body = route === '/turn' ? turn : speech
    const response = await post(body, route)
    await response.body.cancel()
    await stopped.promise
    const again = await post(body, route)
    assert.equal(again.status, 200)
    await again.body.cancel()
  }
})

test('timeout stops provider, refuses late response and returns an empty 504', async t => {
  const { post } = await server(t, { turnMs: 40, turn: async function* ({ signal }) {
    await once(signal, 'abort')
    yield { type: 'end' }
  } })
  const result = await post(turn)
  assert.equal(result.status, 504)
  assert.equal(await result.text(), '')
})

test('provider failures have no retry, leak no body or log details and count against limits', async t => {
  let calls = 0
  async function* fail() { calls++; throw Error('private-fixture') }
  const { post, log } = await server(t, { turn: fail, speech: fail, maxTurns:1, maxSpeechChars: speech.text.length })
  for (const [body, route] of [[turn, '/turn'], [speech, '/speech']]) {
    const result = await post(body, route)
    assert.equal(result.status, 502)
    assert.equal(await result.text(), '')
    assert.equal((await post(body, route)).status, 429)
  }
  assert.equal(calls, 2)
  assert.equal(log[0].usd, null)
  assert.doesNotMatch(JSON.stringify(log), /private|fixture|Syntetyczna/)
})

test('speech PCM is streamed without decoding and counts separately from the reported character cost', async t => {
  const { post, log } = await server(t, { speech: async function* ({ onUsage }) {
    onUsage({ characters: 6 })
    yield new Uint8Array([0, 0])
    yield new Uint8Array([0, 0])
  } })
  const response = await post(speech, '/speech')
  assert.deepEqual(new Uint8Array(await response.arrayBuffer()), new Uint8Array([0,0,0,0]))
  assert.equal(log.at(-1).requestedChars, speech.text.length)
  assert.equal(log.at(-1).reportedChars, 6)
})

test('a stream that fails after sending a packet is never ended as success', async t => {
  async function* fail({ input }) {
    yield input ? { type: 'say', text: 'Zaczynam.' } : new Uint8Array([0, 0])
    await delay(30)
    throw Error('private')
  }
  const { post } = await server(t, { turn: fail, speech: fail })
  for (const [body, route] of [[turn, '/turn'], [speech, '/speech']]) {
    const result = await post(body, route)
    assert.equal(result.status, 200)
    await assert.rejects(result.arrayBuffer())
  }
})

test('P95 needs 100 complete results per endpoint and excludes errors', () => {
  const record = statistics()
  for (let n = 1; n <= 99; n++) assert.equal(record('turn', 'ok', n).p95Ms, undefined)
  assert.equal(record('turn', 'error', 900).p95Ms, undefined)
  assert.equal(record('speech', 'ok', 10).p95Ms, undefined)
  assert.deepEqual(record('turn', 'ok', 100), { samples: 100, p95Ms: 95 })
})

test('read history must use a marker, rejects apparent device values before calling Qwen', async t => {
  let calls = 0
  const { post } = await server(t, { turn: async function* () { calls++; yield { type: 'end' } } })
  assert.equal((await post({ ...turn, history: [{ user: 'Która jest?', answer: 'Jest dwunasta.' }] })).status, 400)
  for (const answer of ['[battery] 50%', '[widgets]', 'Bateria ma 50 procent.', 'Masz 200 GB.', 'Teraz jest 15:43.']) {
    const response = await post({ ...turn, history: [{ user: 'Sprawdź.', answer }] })
    assert.equal(response.status, 400)
  }
  assert.equal(calls, 0)
  for (const answer of ['[charging]', 'Doba ma 24 godziny.']) {
    const response = await post({ ...turn, history: [{ user: 'Pytanie.', answer }] })
    assert.equal(response.status, 200)
  }
})

test('diagnostic markers cross the boundary, actual states and annotated markers do not', async t => {
  const received = []
  const { post } = await server(t, { turn: async function* ({ input }) {
    received.push(input.history.map(h => h.answer))
    yield { type: 'refuse' }
  } })
  for (const [user, answer] of [['Czemu nie mam internetu?', 'Tak.'], ['Nie słyszę dzwonka', 'Poziom trzy.'],
    ['Co słychać?', 'Internet działa.'], ['Co słychać?', 'Mila działa lokalnie.'],
    ['Sprawdź.', '[wifi] 1'], ['Sprawdź.', '[bluetooth] słuchawki'], ['Sprawdź.', '[unknown]']]) {
    assert.equal((await post({ ...turn, history: [{ user, answer }] })).status, 400, answer)
  }
  assert.deepEqual(received, [])
  const markers = [
    ['[supply]', '[saver]', '[wifi]', '[network]', '[internet]', '[airplane]'],
    ['[ring]', '[media]', '[bluetooth]', '[outputs]', '[microphone]', '[connection]']
  ]
  for (const group of markers) {
    const history = group.map(answer => ({ user: 'Sprawdź.', answer }))
    assert.equal((await post({ ...turn, history })).status, 200)
  }
  assert.deepEqual(received, markers)
})

test('the speech budget includes Polish currency expansion before any provider call', async t => {
  const request = { ...speech, text: '123,45 zł.' }
  let calls = 0
  const { post } = await server(t, { speech: async function* () { calls++; yield new Uint8Array(2) },
    maxSpeechChars: request.text.length })
  assert.equal((await post(request, '/speech')).status, 429)
  assert.equal((await post({ ...request, text: 'x'.repeat(432) + ' 123,45 zł.' }, '/speech')).status, 400)
  assert.equal(calls, 0)
})
test('owner can pair once, phone cannot mint an invitation or bypass shared caps',async t=>{
  const {ledger,memory}=await import('./ledger.mjs')
  const book=ledger(memory(),{dayTurns:1,monthTurns:10,dayChars:1000,monthChars:5000})
  const {post,log}=await server(t,{book})
  const open={headers:{'content-type':'application/json'}}
  assert.equal((await post({},'/invite',open)).status,401)
  const {pin}=await (await post({},'/invite')).json()
  assert.match(pin,/^[0-9]{8}$/)
  const {token}=await (await post({pin},'/pair',open)).json()
  assert.equal((await post({pin},'/pair',open)).status,401)
  const phone={headers:{...headers,authorization:'Bearer '+token}}
  assert.equal((await post({},'/invite',phone)).status,403)
  assert.equal((await post(turn,'/turn',phone)).status,200)
  assert.equal((await post(turn,'/turn')).status,429)
  assert.ok(!JSON.stringify(log).includes(token))
})

test('provider configuration does not need a second credential and disabled service rejects secrets',()=>{
 const off={DEVICE_TOKEN_SHA256:hash,MAX_TURNS:'0'}
 for(const key of ['FAST_API_KEY','ADVANCED_API_KEY'])assert.throws(()=>settings({...off,[key]:'fixture'}))
 const {QWEN_API_KEY,...rest}=active
 assert.ok(settings({...rest,FAST_API_KEY:'fixture'}).pair.fast)
 assert.throws(()=>settings({...rest,FAST_API_KEY:'   '}))
})
