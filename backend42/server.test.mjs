import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createHash, randomBytes } from 'node:crypto'
import { once } from 'node:events'
import { setTimeout as delay } from 'node:timers/promises'
import { settings, makeServer, statistics } from './server.mjs'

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
    fetch('http://127.0.0.1:' + gateway.address().port + '/v1' + route, {
      method: 'POST', headers, body: JSON.stringify(body), ...init
    })
  return { post, log }
}

test('live configuration requires explicit Qwen scope, key, non-test token hash and finite allowances', () => {
  for (const [k,v] of [
    ['DEVICE_TOKEN_SHA256', bearer], ['DEVICE_TOKEN_SHA256', ''],
    ['DEVICE_TOKEN_SHA256', createHash('sha256').update('A'.repeat(43)).digest('hex')],
    ['QWEN_SCOPE','global'], ['QWEN_API_KEY', ''], ['MAX_TURNS', '0'],
    ['MAX_TURNS', 'Infinity'], ['MAX_SPEECH_CHARS', '-1']
  ]) assert.throws(() => settings({ ...active, [k]:v }))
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
  assert.deepEqual(await list.json(), { voices: ['local', 'ola'] })
  const result = await post(turn)
  assert.equal(result.status, 200)
  assert.match(result.headers.get('content-type'), /^application\/x-ndjson/)
  assert.match(result.headers.get('cache-control'), /no-store/)
  assert.deepEqual(await frames(result), [{ type:'voice', id:'ola' }, { type:'done' }])
  assert.equal(log.at(-1).usd, 0.000197)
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

test('the speech budget includes Polish currency expansion before any provider call', async t => {
  const request = { ...speech, text: '123,45 zł.' }
  let calls = 0
  const { post } = await server(t, { speech: async function* () { calls++; yield new Uint8Array(2) },
    maxSpeechChars: request.text.length })
  assert.equal((await post(request, '/speech')).status, 429)
  assert.equal((await post({ ...request, text: 'x'.repeat(432) + ' 123,45 zł.' }, '/speech')).status, 400)
  assert.equal(calls, 0)
})
