import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createHmac, randomBytes } from 'node:crypto'
import { once } from 'node:events'
import { createConnection } from 'node:net'
import { createInterface } from 'node:readline'
import { setImmediate } from 'node:timers/promises'
import { createBridge, instructions, tools } from '../server.mjs'
import { strictJson } from '../json.mjs'

const hex = () => randomBytes(32).toString('hex')
const answer = { text: 'Odpowiedź.', inputTokens: 123, outputTokens: 5, microUsd: 0 }
const check = (name, fn) => test(name, { timeout: 10_000 }, fn)

check('shared parser preserves provider decimals, rejects duplicate members and redacts errors', () => {
  const valid = { temperature: 0.125, items: [{ name: 'a:b' }, { name: 'c' }] }
  assert.deepEqual(strictJson(JSON.stringify(valid)), valid)
  for (const raw of [
    '\ufeff{}', null, '{"value":1e309}', '{"invalid":"\\udc00"}', '{"\\ud800":1}',
    '{"item":{"name":"x","\\u006eame":"y"}}', '[{"name":1,"name":2}]', '{"test-only detail":',
  ]) {
    assert.throws(() => strictJson(raw), e => e instanceof Error && !e.message)
  }
  for (const raw of ['1.5', '1e-500', '1.000000000000000001', '9007199254740993']) {
    assert.throws(() => strictJson(raw, { integersOnly: true }))
  }
})

// Each test uses an ephemeral loopback port and fresh, synthetic credentials.
async function fixture(t, run, { mode = 'local', timeoutMs = 3000 } = {}) {
  const token = hex()
  const server = createBridge({ token, provider: { mode, run }, timeoutMs })
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  const clients = new Set()
  t.after(async () => {
    for (const socket of clients) socket.destroy()
    await new Promise(resolve => server.close(resolve))
  })

  return async function connect(authenticateServer = true) {
    const socket = createConnection(server.address().port, '127.0.0.1')
    clients.add(socket)
    socket.once('close', () => clients.delete(socket))
    await once(socket, 'connect')
    const lines = createInterface({ input: socket, crlfDelay: Infinity })[Symbol.asyncIterator]()
    async function next() {
      const { done, value } = await lines.next()
      return done ? null : JSON.parse(value)
    }
    const send = value => socket.write(JSON.stringify(value) + '\n')
    const question = { type: 'ask', mode, token, text: 'Która godzina?', history: [] }
    const ask = changes => send({ ...question, ...changes })
    async function error(code) {
      assert.deepEqual(await next(), { type: 'error', code })
      assert.equal(await next(), null)
    }
    if (authenticateServer) {
      const nonce = hex()
      send({ type: 'hello', nonce })
      const proof = createHmac('sha256', token).update(nonce).digest('hex')
      assert.deepEqual(await next(), { type: 'ready', proof })
    }
    return { socket, send, next, question, ask, error }
  }
}

check('invalid launcher configuration never starts a listener', () => {
  const provider = { mode: 'local', run: () => answer }
  for (const token of ['', undefined, '0'.repeat(63), 'F'.repeat(64), 'x'.repeat(64)]) {
    assert.throws(() => createBridge({ token, provider }), TypeError)
  }
  for (const timeoutMs of [0, -1, 0.1, NaN, Infinity, 2 ** 31]) {
    assert.throws(() => createBridge({ token: hex(), provider, timeoutMs }), TypeError)
  }
  assert.throws(() => createBridge({ token: hex(), provider: { mode: 'other', run: provider.run } }), TypeError)
  assert.throws(() => createBridge({ token: hex(), provider: { mode: 'local' } }), TypeError)
})

check('no question before hello, no token reuse in a different mode, no provider on failure', async t => {
  let calls = 0
  const connect = await fixture(t, () => { calls++; return answer })
  const noHello = await connect(false)
  noHello.ask()
  await noHello.error('invalid')
  for (const nonce of [hex() + 'a', 'G'.repeat(64), [], null]) {
    const client = await connect(false)
    client.send({ type: 'hello', nonce })
    await client.error('invalid')
  }
  for (const changes of [{ mode: 'openai' }, { mode: 'gemini' }, { token: hex() }, { token: 0 }, { token: 'wrong' }]) {
    const client = await connect()
    client.ask(changes)
    await client.error('auth')
  }
  assert.equal(calls, 0)
})

check('fragmented UTF-8 and quoted punctuation survive, credentials stay out of the provider', async t => {
  let input
  const connect = await fixture(t, values => { input = values; return answer })
  const client = await connect()
  const history = [{ q: 'Kiedy?', a: 'O 13:15. "Próba: \\".' }]
  const question = { ...client.question, text: 'Zażółć gęślą jaźń.', history }
  const wire = Buffer.from(JSON.stringify(question) + '\n')
  const split = wire.indexOf(Buffer.from('ż')) + 1
  client.socket.write(wire.subarray(0, split))
  await setImmediate()
  client.socket.write(wire.subarray(split))
  const { ttftMs, ...done } = await client.next()
  assert.deepEqual(done, { type: 'done', ...answer })
  assert.ok(Number.isInteger(ttftMs) && ttftMs >= 0)
  assert.equal(await client.next(), null)
  assert.deepEqual(Object.keys(input).sort(), ['delta', 'history', 'instructions', 'read', 'signal', 'text', 'tools'])
  assert.equal(input.instructions, instructions)
  assert.equal(input.tools, tools)
  assert.equal(input.text, question.text)
  assert.deepEqual(input.history, history)
})

check('model uses four single-purpose reads with matching IDs, streamed prefix may differ from final text', async t => {
  const readings = {
    battery: { percent: 71, charging: false },
    storage: { available_bytes: 0, total_bytes: 123456789012 },
    clock: { date: '2024-02-29', time: '23:59', zone: 'Europe/Warsaw' },
    device: { model: 'Test AVD', android_release: '16' },
  }
  const observed = {}
  const connect = await fixture(t, async ({ read, delta }) => {
    delta('Sprawdzam.')
    for (const name of Object.keys(readings)) observed[name] = await read(name)
    delta('Telefon ')
    delta('ma 71 procent baterii.')
    return { ...answer, microUsd: 12, text: 'Telefon ma 71 procent baterii.' }
  }, { mode: 'openai' })
  const client = await connect()
  client.ask()
  assert.deepEqual(await client.next(), { type: 'delta', text: 'Sprawdzam.' })
  let id = 0
  for (const [name, value] of Object.entries(readings)) {
    assert.deepEqual(await client.next(), { type: 'tool', id: ++id, name })
    client.send({ type: 'result', value, id })
  }
  assert.deepEqual(await client.next(), { type: 'delta', text: 'Telefon ' })
  assert.deepEqual(await client.next(), { type: 'delta', text: 'ma 71 procent baterii.' })
  const { ttftMs, ...done } = await client.next()
  assert.deepEqual(done, { type: 'done', ...answer, microUsd: 12, text: 'Telefon ma 71 procent baterii.' })
  assert.ok(ttftMs >= 0)
  assert.deepEqual(observed, {
    ...readings, storage: { ...readings.storage, available_gb: 0, total_gb: 123.456 },
  })
  assert.equal(await client.next(), null)
})

check('storage reports decimal GB truncated to three places and preserves exact bytes', async t => {
  let observed
  const connect = await fixture(t, async ({ read }) => { observed = await read('storage'); return answer })
  const client = await connect()
  client.ask()
  assert.deepEqual(await client.next(), { type: 'tool', id: 1, name: 'storage' })
  const value = { available_bytes: 12_345_999_999, total_bytes: 256_999_999_999 }
  client.send({ type: 'result', id: 1, value })
  assert.equal((await client.next()).type, 'done')
  assert.deepEqual(observed, { ...value, available_gb: 12.345, total_gb: 256.999 })
  const tampered = await connect()
  tampered.ask()
  await tampered.next()
  tampered.send({ type: 'result', id: 1, value: { ...value, available_gb: 14 } })
  await tampered.error('invalid')
})

check('malformed or ambiguous JSON and excessive lines fail before provider access', async t => {
  let calls = 0
  const connect = await fixture(t, () => { calls++; return answer })
  for (const encode of [
    () => '\n',
    () => '{\n',
    () => '[]\n',
    q => JSON.stringify(q).replace('{', '{"text":"inne",') + '\n',
    q => JSON.stringify(q).replace('[]', '[{"q":"x","\\u0071":"y","a":"z"}]') + '\n',
    q => JSON.stringify(q) + '\n{}\n',
    q => {
      const wire = Buffer.from(JSON.stringify(q) + '\n')
      wire[wire.indexOf('Która')] = 0xff
      return wire
    },
  ]) {
    const client = await connect()
    client.socket.write(encode(client.question))
    await client.error('invalid')
  }
  const huge = await connect()
  huge.socket.write(Buffer.alloc(65_537, 65))
  await huge.error('limit')
  assert.equal(calls, 0)
})

check('strict question and history bounds permit the exact maximum', async t => {
  let calls = 0
  const connect = await fixture(t, () => { calls++; return answer })
  const pair = { q: 'ą'.repeat(600), a: 'b'.repeat(1200) }
  for (const changes of [
    { extra: 'x' }, { text: '  ' }, { text: 'a\u0000' }, { text: '\ud800' }, { text: 'a\u202e' },
    { history: [{ ...pair, a: 'a\u2066' }] },
    { text: false }, { history: null }, { history: ['x'] }, { history: [{ ...pair, type: 'tool' }] },
    { history: [{ q: '', a: 'abc' }] }, { history: [{ q: 'abc', a: 2 }] },
  ]) {
    const client = await connect()
    client.ask(changes)
    await client.error('invalid')
  }
  for (const changes of [
    { text: pair.q + 'a' }, { history: Array(5).fill(pair) },
    { history: [{ ...pair, q: pair.q + 'a' }] }, { history: [{ ...pair, a: pair.a + 'b' }] },
  ]) {
    const client = await connect()
    client.ask(changes)
    await client.error('limit')
  }
  const client = await connect()
  client.ask({ text: pair.q, history: Array(4).fill(pair) })
  assert.equal((await client.next()).type, 'done')
  assert.equal(calls, 1)
})

check('out-of-contract tool names, arguments, concurrent reads and replay are refused', async t => {
  const connect = await fixture(t, async ({ read, text }) => {
    if (text === 'unknown') await read('sms')
    if (text === 'argument') await read('device', { id: 'secret' })
    if (text === 'parallel') {
      const first = read('clock')
      await read('storage')
      await first
    }
    if (text === 'repeat') {
      await read('clock')
      await read('clock')
    }
    return answer
  })
  for (const text of ['unknown', 'argument', 'parallel', 'repeat']) {
    const client = await connect()
    client.ask({ text })
    if (text === 'parallel' || text === 'repeat') {
      assert.deepEqual(await client.next(), { type: 'tool', id: 1, name: 'clock' })
    }
    if (text === 'repeat') {
      client.send({ type: 'result', id: 1, value: { date: '2026-01-30', time: '00:00', zone: 'GMT+01:00' } })
    }
    await client.error('invalid')
  }
})

check('the next provider call never receives a malformed phone result', async t => {
  let forwarded = 0
  const connect = await fixture(t, async ({ read, text }) => {
    await read(text)
    forwarded++
    return answer
  })
  const battery = { percent: 60, charging: false }
  const clock = { date: '2026-02-28', time: '15:20', zone: 'UTC' }
  for (const [name, value, changes] of [
    ['battery', battery, { id: 2 }], ['battery', battery, { id: '1' }], ['battery', battery, { foo: 1 }],
    ['battery', battery, { type: 'ask' }], ['battery', { ...battery, percent: 101 }],
    ['battery', { ...battery, charging: 1 }], ['battery', { ...battery, model: 'added' }],
    ['clock', { ...clock, date: '2026-02-29' }], ['clock', { ...clock, time: '24:00' }],
    ['clock', { ...clock, zone: 'Invalid/Place' }],
    ['storage', { available_bytes: 10, total_bytes: 2 }], ['storage', { available_bytes: 1.5, total_bytes: 2 }],
    ['device', { model: 'Test', android_release: 16 }], ['device', { model: '', android_release: '16' }],
    ['device', { model: 'Phone\u202a', android_release: '16' }],
  ]) {
    const client = await connect()
    client.ask({ text: name })
    assert.deepEqual(await client.next(), { type: 'tool', id: 1, name })
    client.send({ type: 'result', id: 1, value, ...changes })
    await client.error('invalid')
  }
  assert.equal(forwarded, 0)
})

check('busy is scoped to an accepted turn and disconnect cancels outstanding reads', async t => {
  const aborted = Promise.withResolvers()
  const connect = await fixture(t, async ({ read, signal, text }) => {
    if (text === 'wait') {
      signal.addEventListener('abort', aborted.resolve, { once: true })
      await read('battery')
    }
    return answer
  })
  const first = await connect()
  first.ask({ text: 'wait' })
  assert.equal((await first.next()).type, 'tool')
  const second = await connect()
  second.ask()
  await second.error('busy')
  first.socket.destroy()
  await aborted.promise
  const next = await connect()
  next.ask()
  assert.equal((await next.next()).type, 'done')
})

check('authentication and active turn both expire, late output cannot reach a new socket', async t => {
  const release = Promise.withResolvers()
  let old
  const connect = await fixture(t, async ({ delta, signal, text }) => {
    if (text === 'slow') {
      old = signal
      await release.promise
      delta('Spóźniona wiadomość')
    }
    return answer
  }, { timeoutMs: 200 })
  const idle = await connect(false)
  idle.socket.write('{')
  await idle.error('timeout')
  const stalled = await connect()
  stalled.ask({ text: 'slow' })
  await stalled.error('timeout')
  assert.equal(old.aborted, true)
  const next = await connect()
  release.resolve()
  next.ask()
  assert.equal((await next.next()).type, 'done')
  assert.equal(await next.next(), null)
})

check('provider errors disclose no details, reject malformed final metadata and enforce stream caps', async t => {
  const connect = await fixture(t, ({ text, delta }) => {
    switch (text) {
      case 'error': throw new Error('test-only detail')
      case 'budget': throw Object.assign(new Error('test-only detail'), { code: 'limit' })
      case 'blank': return { ...answer, text: ' ' }
      case 'bidi': return { ...answer, text: 'a\u2069' }
      case 'format': return { ...answer, text: { content: 'abc' } }
      case 'extra': return { ...answer, key: 'secret' }
      case 'negative': return { ...answer, outputTokens: -1 }
      case 'fraction': return { ...answer, inputTokens: 0.1 }
      case 'cost': return { ...answer, microUsd: 500 }
      case 'long': return { ...answer, text: 'x'.repeat(1201) }
      case 'stream': delta('x'.repeat(1200)); delta('x'); return answer
    }
  })
  for (const text of ['error', 'blank', 'bidi', 'format', 'extra', 'negative', 'fraction', 'cost', 'long', 'budget', 'stream']) {
    const client = await connect()
    client.ask({ text })
    if (text === 'stream') assert.equal((await client.next()).text.length, 1200)
    await client.error(['long', 'budget', 'stream'].includes(text) ? 'limit' : 'provider')
  }
})

check('thirty accepted turns in a minute exhaust the quota even on provider failure', async t => {
  let calls = 0
  const connect = await fixture(t, () => { calls++; throw new Error() })
  for (let i = 0; i < 31; i++) {
    const client = await connect()
    client.ask()
    await client.error(i < 30 ? 'provider' : 'limit')
  }
  assert.equal(calls, 30)
})

check('all three modes reject invented readings before done and cannot reuse last turn or history', async t => {
  for (const mode of ['local', 'openai', 'gemini']) {
    const connect = await fixture(t, async ({ text, read, delta }) => {
      if (text !== 'skip') await read('battery')
      delta('Stan baterii')
      return { ...answer, text: text === 'wrong' ? '75 procent' : '60 procent' }
    }, { mode })
    for (const text of ['correct', 'skip', 'wrong']) {
      const client = await connect()
      client.ask({ text, history: [{ q: 'Bateria?', a: '60 procent' }] })
      if (text !== 'skip') {
        assert.deepEqual(await client.next(), { type: 'tool', name: 'battery', id: 1 })
        client.send({ type: 'result', id: 1, value: { percent: 60, charging: false } })
      }
      assert.equal((await client.next()).type, 'delta')
      if (text === 'correct') assert.equal((await client.next()).type, 'done')
      else await client.error('evidence')
    }
  }
})
