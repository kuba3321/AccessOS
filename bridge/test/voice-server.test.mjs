import test from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { connect } from 'node:net'
import { createInterface } from 'node:readline'
import { createHmac } from 'node:crypto'
import { QWEN_ENDPOINT, QWEN_MODEL } from '../qwen-rt.mjs'
import { createVoiceServer } from '../voice-server.mjs'
import { helperEnvironment } from '../providers.mjs'

const nonce = 'b'.repeat(64), token = 'a'.repeat(64)
const open = { type: 'open', mode: 'voice-test', token, style: 2 }

async function setup(t, checkCloudGate = false, qwenOnly = false, deviceMode = false) {
  const recorder = { messages: [], opened: 0, closed: 0, completed: [] }
  const mock = {
    socketFactory(url, options) {
      assert.equal(url, QWEN_ENDPOINT)
      assert.equal(options.headers.Authorization, checkCloudGate ? 'Bearer fixture-qwen' : 'Bearer offline')
      recorder.opened++
      const socket = new EventTarget()
      socket.readyState = 1
      socket.close = () => { recorder.closed++ }
      const send = event => socket.dispatchEvent(new MessageEvent('message', { data: JSON.stringify(event) }))
      const session = { model: QWEN_MODEL }
      socket.send = data => {
        const message = JSON.parse(data)
        recorder.messages.push(message)
        if (message.type === 'session.update') {
          queueMicrotask(() => send({ type: 'session.updated', session: { ...session, ...message.session } }))
        }
      }
      queueMicrotask(() => send({ type: 'session.created', session }))
      recorder.send = send
      return socket
    },
    fetchImpl() { throw new Error() },
  }
  if (checkCloudGate) {
    // No network access even if the wrong provider is selected.
    t.mock.method(globalThis, 'WebSocket', function (...args) { return mock.socketFactory(...args) })
    t.mock.method(globalThis, 'fetch', mock.fetchImpl)
  }
  const config = checkCloudGate ? { env: {
    ACCESSOS_CONFIRM: 'QWEN_SG_SOL_SYNTHETIC_ONCE', DASHSCOPE_API_KEY: 'fixture-qwen', OPENAI_API_KEY: 'fixture-sol',
  } } : { mock }
  if (checkCloudGate && qwenOnly) {
    config.env.ACCESSOS_CONFIRM = deviceMode ? 'QWEN_SG_DEVICE_SYNTHETIC_ONCE' : 'QWEN_SG_SYNTHETIC_ONCE'
    delete config.env.OPENAI_API_KEY
  }
  const server = createVoiceServer({ token, qwenOnly, deviceMode, ...config, complete: (reason, stats) => recorder.completed.push({ reason, stats }) })
  const port = await server.listen()
  t.after(() => server.close())
  async function client() {
    const socket = connect(port, '127.0.0.1')
    socket.setTimeout(3000, () => socket.destroy())
    await once(socket, 'connect')
    const lines = createInterface({ input: socket })[Symbol.asyncIterator]()
    function write(value) { socket.write((typeof value === 'string' ? value : JSON.stringify(value)) + '\n') }
    async function read() {
      const row = await lines.next()
      return row.done ? null : JSON.parse(row.value)
    }
    write({ type: 'hello', nonce })
    assert.deepEqual(await read(), { type: 'ready', proof: createHmac('sha256', token).update(nonce).digest('hex') })
    return { write, read, socket }
  }
  return { recorder, client, port }
}

test('no provider without explicit cloud scope, credentials, paired token and guarded mock', () => {
  const keys = { DASHSCOPE_API_KEY: 'test', OPENAI_API_KEY: 'test' }
  const scope = { ACCESSOS_CONFIRM: 'QWEN_SG_SOL_SYNTHETIC_ONCE' }
  for (const env of [{}, scope, keys, { ...keys, ACCESSOS_CONFIRM: 'OPENAI_SYNTHETIC_ONLY' }]) {
    assert.throws(() => createVoiceServer({ token, env }))
  }
  assert.throws(() => createVoiceServer({ token: 'bad', env: { ...keys, ...scope } }))
  assert.throws(() => createVoiceServer({ token, mock: { fetchImpl() {} } }))
  assert.deepEqual(helperEnvironment({ ...scope, ...keys, qwen_api_key: 'test', PATH: 'ok' }), { PATH: 'ok' })
})

test('expanded device scope cannot reuse the old approval, access Sol, or expand the approved tool list', async t => {
  const env = { ACCESSOS_CONFIRM: 'QWEN_SG_DEVICE_SYNTHETIC_ONCE', DASHSCOPE_API_KEY: 'fixture-qwen' }
  assert.throws(() => createVoiceServer({ token, env, qwenOnly: true }))
  assert.throws(() => createVoiceServer({ token, env, deviceMode: true }))
  assert.throws(() => createVoiceServer({ token, qwenOnly: true, deviceMode: true,
    env: { ...env, ACCESSOS_CONFIRM: 'QWEN_SG_SYNTHETIC_ONCE' } }))
  const { client, recorder } = await setup(t, true, true, true)
  const req = { ...open, mode: 'device-qwen', capabilities: ['permissions', 'network'] }
  for (const bad of [{ ...req, mode: 'device-qwen-test' }, { ...req, capabilities: ['apps', 'apps'] },
    { ...req, capabilities: ['read_messages'] }, { ...open, mode: 'device-qwen' }]) {
    const wrong = await client()
    wrong.write(bad)
    assert.equal(await wrong.read(), null)
  }
  assert.equal(recorder.opened, 0)
  const c = await client()
  c.write(req)
  assert.equal((await c.read()).type, 'listening')
  assert.deepEqual(recorder.messages[0].session.tools.map(x => x.function.name).sort(),
    ['finish_conversation', 'network', 'permissions', 'scale_plan', 'time_plan'])
  c.socket.end()
  assert.equal(await c.read(), null)
  assert.equal(globalThis.fetch.mock.callCount(), 0)
})

test('Qwen only has distinct consent, one key and no Sol tools or requests', async t => {
  const env = { ACCESSOS_CONFIRM: 'QWEN_SG_SYNTHETIC_ONCE', DASHSCOPE_API_KEY: 'fixture-qwen' }
  assert.throws(() => createVoiceServer({ token, env: { ...env, OPENAI_API_KEY: 'fixture-sol' } }))
  assert.throws(() => createVoiceServer({ token, qwenOnly: true, env: { ...env, ACCESSOS_CONFIRM: 'QWEN_SG_SOL_SYNTHETIC_ONCE' } }))
  assert.throws(() => createVoiceServer({ token, qwenOnly: true, env: { ...env, DASHSCOPE_API_KEY: '' } }))
  const { client, recorder } = await setup(t, true, true)
  for (const mode of ['voice', 'voice-test', 'voice-qwen-test']) {
    const wrong = await client()
    wrong.write({ ...open, mode })
    assert.equal(await wrong.read(), null)
  }
  assert.equal(recorder.opened, 0)
  const c = await client()
  c.write({ ...open, mode: 'voice-qwen' })
  assert.equal((await c.read()).type, 'listening')
  assert.deepEqual(recorder.messages[0].session.tools.map(x => x.function.name).sort(),
    ['battery', 'clock', 'device', 'finish_conversation', 'storage'])
  c.socket.end()
  assert.equal(await c.read(), null)
  assert.equal(globalThis.fetch.mock.callCount(), 0)
  assert.equal(recorder.completed[0].stats.jobsStarted, 0)
})

test('mode, token, style, extra keys, duplicate members and oversized lines fail before opening', async t => {
  const { recorder, client } = await setup(t)
  for (const message of [{ ...open, mode: 'voice' }, { ...open, token: nonce }, { ...open, style: 4 },
    { ...open, tool: 'battery' }, JSON.stringify(open).replace('2}', '2,"style":1}'), ' '.repeat(4097)]) {
    const c = await client()
    c.write(message)
    assert.equal(await c.read(), null)
  }
  assert.equal(recorder.opened, 0)
})

test('one connection owns real-time PCM, style and cancellation. STOP retains metering', async t => {
  const { recorder, client } = await setup(t)
  const c = await client()
  c.write(open)
  assert.deepEqual(await c.read(), { type: 'listening' })
  const second = await client()
  second.write(open)
  assert.equal(await second.read(), null)
  assert.equal(recorder.opened, 1)
  assert.match(recorder.messages[0].session.instructions, /na pan/)
  const data = Buffer.alloc(1280).toString('base64')
  c.write({ type: 'pcm', data })
  c.socket.end()
  assert.equal(await c.read(), null)
  assert.equal(recorder.messages[1].audio, data)
  assert.equal(recorder.closed, 1)
  assert.equal(recorder.completed[0].reason, 'stop')
  assert.equal(recorder.completed[0].stats.qwenMicroUsd, 0)
})

test('live admission rejects offline pairing and permits only one session, even after STOP', async t => {
  const { recorder, client, port } = await setup(t, true)
  const wrong = await client()
  wrong.write(open)
  assert.equal(await wrong.read(), null)
  assert.equal(recorder.opened, 0)
  const c = await client()
  c.write({ ...open, mode: 'voice' })
  assert.deepEqual(await c.read(), { type: 'listening' })
  c.socket.end()
  assert.equal(await c.read(), null)
  const again = connect(port, '127.0.0.1')
  let replied = false
  again.on('data', () => { replied = true })
  again.setTimeout(1500, () => { replied = true; again.destroy() })
  await new Promise(resolve => {
    again.on('connect', () => again.write(JSON.stringify({ type: 'hello', nonce }) + '\n'))
    again.on('error', err => assert.equal(err.code, 'ECONNRESET'))
    again.on('close', resolve)
  })
  assert.equal(replied, false)
  assert.equal(recorder.opened, 1)
  assert.equal(recorder.closed, 1)
})

test('bad PCM, invented tool results, future playback and extra control fields abort', async t => {
  const { client, recorder } = await setup(t)
  for (const message of [
    { type: 'pcm', data: 'AA==' }, { type: 'pcm', data: '!'.repeat(1708) }, { type: 'played', id: 1 },
    { type: 'result', id: 1, value: { percent: 5, charging: true } }, { type: 'open', token },
    '{"type":"pcm","data":"AA==","data":"BB=="}',
  ]) {
    const c = await client()
    c.write(open)
    assert.equal((await c.read()).type, 'listening')
    c.write(message)
    assert.deepEqual(await c.read(), { type: 'end', reason: 'error' })
    assert.equal(await c.read(), null)
  }
  assert.equal(recorder.closed, 6)
  assert.ok(recorder.messages.every(m => m.type === 'session.update'))
})
