import test from 'node:test'
import assert from 'node:assert/strict'
import { providers } from './providers.mjs'
import { qwenPlan } from './plan.mjs'
import { qwen, modelChunks } from './qwen.mjs'

// Test-only wire format. Neither the old request nor its SSE parser can consume it.
const env = {
  QWEN_API_KEY: 'fast-fixture', ADVANCED_PROVIDER: 'fixture', ADVANCED_MODEL: 'other-model',
  ADVANCED_API_KEY: 'separate-fixture', ADVANCED_APPROVED_ORIGIN: 'https://other.invalid',
  ADVANCED_ENDPOINT: 'https://other.invalid/infer', ADVANCED_INPUT_NANO: '20', ADVANCED_OUTPUT_NANO: '30',
  ADVANCED_MAX_OUTPUT: '160'
}
const fixture = {
  path: '/infer', auth: 'x-api-key',
  tools: true, vision: false, structured: false, streaming: false,
  encode: ({ model, messages, tools, maxOutput }) => ({
    engine: model, turns: messages.map(m => [m.role, m.content, m.call ?? m.responseTo ?? null]),
    operations: tools.map(t => [t.name, t.description, t.parameters]), limit: maxOutput
  }),
  decode: ({ decision, counts, status }) => ({
    finish: status, call: { id: decision[0], name: decision[1], arguments: decision[2] },
    usage: { input: counts[0], output: counts[1], total: counts[2] }
  })
}
const result = { status: 'tool', decision: ['id', 'read_phone', '{"steps":["now.wifi"]}'], counts: [1000, 100, 1100] }
const input = { text: 'Syntetyczny cel.', voices: ['local'], history: [] }
const options = (provider, fetchImpl) => ({ provider, fetchImpl, input, apiKey: env.QWEN_API_KEY,
  signal: new AbortController().signal, onUsage() {} })

test('a registered single-JSON adapter reaches the same validated plan with its own wire format and cost', async () => {
  const { fast, advanced } = providers(env, { fixture })
  let wire, bill
  const request = options(advanced, async (url, opts) => {
    wire = { url, ...opts, body: JSON.parse(opts.body) }
    return Response.json(result)
  })
  request.input = { ...input, history: [{ user: 'Test.', answer: '[plan:now.battery]' }] }
  request.onUsage = value => { bill = value }
  assert.deepEqual(await Array.fromAsync(qwenPlan(request)), [{ type: 'plan', steps: 'now.wifi' }])
  assert.equal(wire.url, env.ADVANCED_ENDPOINT)
  assert.equal(wire.signal, request.signal)
  assert.equal(wire.redirect, 'error')
  assert.equal(wire.headers['x-api-key'], env.ADVANCED_API_KEY)
  assert.equal(wire.headers.accept, 'application/json')
  assert.equal(JSON.stringify(wire).includes(env.QWEN_API_KEY), false)
  for (const secret of [env.QWEN_API_KEY, env.ADVANCED_API_KEY])
    assert.equal(JSON.stringify([fast, advanced]).includes(secret), false)
  assert.equal(wire.body.engine, 'other-model')
  assert.equal(wire.body.limit, 160)
  assert.deepEqual(wire.body.turns.at(-1), ['user', input.text, null])
  const previous = wire.body.turns[2][2]
  assert.equal(previous?.name, 'read_phone')
  assert.equal(previous.arguments, '{"steps":["now.battery"]}')
  assert.equal(wire.body.turns[3][2], previous.id)
  assert.ok(wire.body.operations.some(([name]) => name === 'read_phone'))
  assert.equal(wire.body.stream, undefined)
  assert.equal(bill.usd, 0.000023)
  assert.equal(advanced.reserve, 660160)
})

test('unsupported tools, schema, large context and image requests stop before any fetch', async () => {
  const { fast, advanced } = providers(env, { fixture })
  const body = { messages: [{ role: 'user', content: 'X' }] }
  const jpeg = '/9j/' + 'A'.repeat(319992) + '/9k='
  const photo = { messages: [{ role: 'user', content: [
    { type: 'text', text: 'X' }, { type: 'image_url', image_url: { url: 'data:image/jpeg;base64,' + jpeg } }
  ] }] }
  assert.equal(fast.supports(photo), true)
  assert.equal(advanced.supports(photo), false)
  assert.equal(advanced.supports(body), true)
  assert.equal(fast.supports({ messages: [{ role: 'user', content: 'X'.repeat(40000) }] }), false)
  let attempts = 0
  const denied = async () => { attempts++; throw Error('unexpected dispatch') }
  for (const settings of [{ FAST_TOOLS: 'false' }, { FAST_CONTEXT: '2048' }]) {
    const disabled = providers({ QWEN_API_KEY: env.QWEN_API_KEY, ...settings }).fast
    await assert.rejects(Array.fromAsync(qwenPlan(options(disabled, denied))))
  }
  await assert.rejects(Array.fromAsync(qwen(options(advanced, denied))))
  assert.equal(attempts, 0)
})

test('invalid endpoints, credentials, limits and registry entries cannot inherit Fast credentials', () => {
  for (const change of [
    { ADVANCED_API_KEY: undefined }, { ADVANCED_INPUT_NANO: '-1' }, { ADVANCED_VISION: 'true' },
    { ADVANCED_ENDPOINT: 'https://other.invalid/new' }, { ADVANCED_APPROVED_ORIGIN: undefined },
    { ADVANCED_ENDPOINT: 'https://evil.invalid/infer' }, { ADVANCED_ENDPOINT: 'https://other.invalid/infer?secret' },
    { ADVANCED_ENDPOINT: 'bad private address' }, { ADVANCED_PROVIDER: 'toString' }
  ]) assert.throws(() => providers({ ...env, ...change }, { fixture }), { message: 'provider configuration' })
  assert.throws(() => providers(env))
})

test('invalid usage, unfinished results, unoffered tools and STOP suppress the plan without retry', async () => {
  const { advanced } = providers(env, { fixture })
  for (const [packet, stage] of [
    [{ counts: [1000, 100, 1101] }, 'usage'], [{ counts: [1000, 200, 1200] }, 'usage'],
    [{ status: 'partial' }, 'finish'], [{ decision: ['id', 'no_such_tool', '{}'] }, 'plan'],
    [null, 'fetch']
  ]) {
    const errors = []
    let attempts = 0
    const request = options(advanced, async () => {
      attempts++
      if (!packet) throw Error('private data')
      return Response.json({ ...result, ...packet })
    })
    request.onQwenError = code => errors.push(code)
    await assert.rejects(qwenPlan(request).next(), err => !err.message.includes('private data'))
    assert.deepEqual(errors, [stage])
    assert.equal(attempts, 1)
  }
  const stop = new AbortController()
  const request = options(advanced, async () => { stop.abort(); return Response.json(result) })
  await assert.rejects(qwenPlan({ ...request, signal: stop.signal }).next(), { name: 'AbortError' })
})

test('compatible SSE validates tool fragments and timestamps usage before the final EOF', async t => {
  const { advanced } = providers({ ...env, ADVANCED_PROVIDER: 'compatible',
    ADVANCED_ENDPOINT: 'https://other.invalid/chat/completions' })
  const call = { index: 0, type: 'function', id: 'id', function: { name: 'refuse', arguments: '{}' } }
  let wire, now = 0, bill
  t.mock.method(performance, 'now', () => now)
  const request = (...parts) => options(advanced, async (_, opts) => {
    wire = JSON.parse(opts.body)
    const packets = parts.map((part, i) => ({ choices: [{ index: 0, delta: { tool_calls: [part] },
      finish_reason: i === parts.length - 1 ? 'tool_calls' : null }] }))
    packets.push({ choices: [], usage: { prompt_tokens: 1000, completion_tokens: 100, total_tokens: 1100 } })
    const data = packets.map(p => 'data: ' + JSON.stringify(p) + '\n\n').join('') + 'data: [DONE]\n\n'
    const stream = new ReadableStream({
      start(controller) { controller.enqueue(Buffer.from(data)) },
      pull(controller) { now += 100; controller.close() }
    }, { highWaterMark: 0 })
    return new Response(stream, { headers: { 'content-type': 'text/event-stream' } })
  })
  const body = { messages: [{ role: 'user', content: input.text }], tool_choice: 'auto',
    tools: [{ type: 'function', function: { name: 'refuse', parameters: { type: 'object' } } }] }
  await assert.rejects(modelChunks(request({ ...call, function: { name: 'resume_reading', arguments: '{}' } }), body).next())
  assert.equal(wire.enable_thinking, undefined)
  assert.equal(wire.stream, true)
  const continuation = { index: 0, function: { arguments: ' ' } }
  for (const bad of [
    { function: 'uszkodzone' }, { function: [] }, { function: {} }, { function: { arguments: false } },
    { id: false }, { id: 'other' }, { function: { name: 0, arguments: ' ' } }
  ]) await assert.rejects(qwenPlan(request(call, { ...continuation, ...bad })).next())
  const valid = request({ ...call, function: { name: 'refuse', arguments: '{' } },
    { index: 0, id: call.id, function: { name: null, arguments: '}' } })
  const start = now
  valid.onUsage = value => { bill = [value.qwenUsageMs, now - start] }
  assert.deepEqual(await Array.fromAsync(qwenPlan(valid)), [{ type: 'refuse' }])
  assert.deepEqual(bill, [0, 100])
})
