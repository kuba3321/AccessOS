import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createGemini, GEMINI_MODEL } from '../gemini.mjs'
import { cloudProvider, helperEnvironment } from '../providers.mjs'
import { instructions, tools } from '../server.mjs'

const options = { apiKey: 'fixture-key', budgetMicroUsd: 1_000_000 }
const usage = { promptTokenCount: 150, cachedContentTokenCount: 40, toolUsePromptTokenCount: 10,
  thoughtsTokenCount: 10, candidatesTokenCount: 30, totalTokenCount: 200, serviceTier: 'standard' }
const answer = { text: 'Stan odczytany.' }
const request = { text: 'Co słychać?', tools, instructions, history: [] }
const call = (name, id = 'id-' + name) => ({ functionCall: { id, name, args: {} }, thoughtSignature: 'c2ln' })
const frame = (...parts) => ({ modelVersion: GEMINI_MODEL, usageMetadata: usage,
  candidates: [{ content: { role: 'model', parts }, finishReason: 'STOP' }] })
const encode = data => 'data: ' + JSON.stringify(data) + '\r\n\r\n'
const sse = (...data) => new Response(data.map(encode).join(''), { headers: { 'Content-Type': 'text/event-stream; charset=utf-8' } })

test.beforeEach(t => {
  const unexpected = t.mock.method(globalThis, 'fetch', () => { throw Error('Forbidden network') })
  t.after(() => assert.equal(unexpected.mock.callCount(), 0))
})

function fixture(responses, config = {}) {
  const requests = [], reads = [], deltas = []
  const provider = createGemini({ ...options, ...config, fetchImpl: async (url, init) => {
    requests.push({ url, init, body: JSON.parse(init.body) })
    return responses.shift()
  } })
  const run = (input = {}) => provider.run({ ...request, read: name => {
    reads.push(name)
    return { fixture: name }
  }, delta: value => deltas.push(value), ...input })
  return { requests, reads, deltas, run }
}

test('mode, scope, model, key and budget are provider specific, child processes get none', () => {
  const env = { GEMINI_API_KEY: 'test', ACCESSOS_BUDGET_MICRO_USD: '30000',
    ACCESSOS_CONFIRM: 'GEMINI_FIXTURES_ONLY', OPENAI_API_KEY: 'other', GOOGLE_API_KEY: 'third',
    gemini_foo: 'hidden', Path: 'adb' }
  assert.equal(cloudProvider('gemini', 'FIXTURES', env).mode, 'gemini')
  assert.deepEqual(helperEnvironment(env), { Path: 'adb' })
  assert.throws(() => cloudProvider('gemini', 'SYNTHETIC', env))
  assert.throws(() => cloudProvider('openai', 'FIXTURES', env))
  assert.throws(() => cloudProvider('local', 'SYNTHETIC', env))
  assert.equal(cloudProvider('openai', 'SYNTHETIC', { ...env, ACCESSOS_CONFIRM: 'OPENAI_SYNTHETIC_ONLY' }).mode, 'openai')
  for (const change of [{ ACCESSOS_BUDGET_MICRO_USD: '0' }, { ACCESSOS_BUDGET_MICRO_USD: '1.2' },
    { ACCESSOS_CONFIRM: 'OPENAI_SYNTHETIC_ONLY' }, { GEMINI_API_KEY: undefined }, { GEMINI_API_KEY: 'bad\nkey' },
    { ACCESSOS_MODEL: 'gemini-flash-latest' }, { ACCESSOS_MODEL: 'gpt-6.2-sol' }]) {
    assert.throws(() => cloudProvider('gemini', 'FIXTURES', { ...env, ...change }))
  }
})

test('fixed Google REST endpoint, no query key, bounded conversation, 3.8 supported settings only', async () => {
  const f = fixture([sse(frame(answer))])
  await f.run({ history: [{ q: 'Pytanie', a: 'Odpowiedź' }] })
  const [{ url, init, body }] = f.requests
  assert.equal(url, 'https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:streamGenerateContent?alt=sse')
  assert.equal(init.redirect, 'error')
  assert.equal(init.headers['x-goog-api-key'], options.apiKey)
  assert.deepEqual(body, {
    systemInstruction: { parts: [{ text: instructions }] },
    contents: [{ role: 'user', parts: [{ text: 'Pytanie' }] },
      { role: 'model', parts: [{ text: 'Odpowiedź' }] }, { role: 'user', parts: [{ text: request.text }] }],
    tools: [{ functionDeclarations: tools }], toolConfig: { functionCallingConfig: { mode: 'AUTO' } },
    generationConfig: { thinkingConfig: { thinkingLevel: 'LOW' }, maxOutputTokens: 1024 },
  })
  for (const invalid of [{ text: 'a'.repeat(601) }, { history: Array(5).fill({ q: 'a', a: 'b' }) },
    { tools: [tools[0], tools[0]] }, { tools: [{ name: 'email', description: 'mail' }] }]) {
    await assert.rejects(f.run(invalid))
  }
  assert.equal(f.requests.length, 1)
})

test('arbitrary UTF-8 boundaries, trailing usage and an empty signed text part', async () => {
  const start = frame({ thought: true, text: 'ukryte' }, { text: 'Łączę ' })
  delete start.candidates[0].finishReason
  const stop = frame({ text: 'źródła.' }, { text: '', thoughtSignature: 'c2ln' })
  delete stop.usageMetadata
  const payload = Buffer.from([start, stop, { usageMetadata: usage }].map(encode).join(''))
  const stream = new ReadableStream({ start(c) {
    for (const byte of payload) c.enqueue(Uint8Array.of(byte))
    c.close()
  } })
  const f = fixture([new Response(stream, { headers: { 'Content-Type': 'text/event-stream' } })])
  assert.equal((await f.run()).text, 'Łączę źródła.')
  assert.deepEqual(f.deltas, ['Łączę ', 'źródła.'])
})

test('parallel batch then another step, ordered responses, first signature in each batch, no replay next turn', async () => {
  const first = [{ text: 'Sprawdzam.' }, call('battery'), { functionCall: { id: 'id-2', name: 'clock' } }]
  const next = [call('device')]
  const f = fixture([sse(frame(...first)), sse(frame(...next)), sse(frame(answer)), sse(frame(answer))])
  const result = await f.run()
  assert.equal(result.text, answer.text)
  assert.equal(result.inputTokens, 480)
  assert.equal(result.outputTokens, 120)
  assert.deepEqual(f.reads, ['battery', 'clock', 'device'])
  const expected = (name, id) => ({ functionResponse: { name, id, response: { fixture: name } } })
  assert.deepEqual(f.requests[2].body.contents.slice(1), [
    { role: 'model', parts: first }, { role: 'user', parts: [expected('battery','id-battery'), expected('clock','id-2')] },
    { role: 'model', parts: next }, { role: 'user', parts: [expected('device','id-device')] },
  ])
  await f.run()
  assert.equal(f.requests[3].body.contents.length, 1)
})

test('untrusted groups, wrong model, missing signature, duplicate IDs and blocked candidates cannot trigger reads', async () => {
  const battery = call('battery')
  const bad = [
    frame({ functionCall: battery.functionCall }),
    frame(call('battery'), call('clock', 'id-battery')),
    frame(call('battery'), call('battery', 'different')),
    frame(call('battery'), call('clock', 'bad\nid')),
    frame({ ...battery, functionCall: { ...battery.functionCall, args: { size: 2 } } }),
    frame({ ...battery, functionCall: { ...battery.functionCall, args: null } }),
    frame({ ...battery, text: 'duplicate' }), frame({ ...battery, executableCode: 'hidden' }),
    frame({ ...battery, thought: true }), frame({ ...battery, thoughtSignature: '' }),
    { ...frame(battery), modelVersion: 'gemini-3.7-flash' },
    { ...frame(battery), promptFeedback: { blockReason: 'SAFETY' } },
    { ...frame(battery), candidates: [frame(battery).candidates[0], frame(answer).candidates[0]] },
    { ...frame(battery), candidates: [{ ...frame(battery).candidates[0], safetyRatings: [{ blocked: true }] }] },
  ]
  for (const record of bad) {
    const f = fixture([sse(record)])
    await assert.rejects(f.run())
    assert.deepEqual(f.reads, [])
  }
  for (const repeated of [call('battery', 'id2'), call('clock', 'id-battery')]) {
    const f = fixture([sse(frame(battery)), sse(frame(repeated))])
    await assert.rejects(f.run())
    assert.deepEqual(f.reads, ['battery'])
  }
})

test('incomplete usage or a decrease within a stream prevents any phone reads', async () => {
  for (const change of [{ totalTokenCount: 250 }, { thoughtsTokenCount: undefined },
    { cachedContentTokenCount: 200 }, { candidatesTokenCount: 30.1 }, { promptTokenCount: null }]) {
    const f = fixture([sse({ ...frame(call('clock')), usageMetadata: { ...usage, ...change } })])
    await assert.rejects(f.run())
    assert.deepEqual(f.reads, [])
  }
  const fragment = frame({ text: 'Chwila.' })
  delete fragment.candidates[0].finishReason
  fragment.usageMetadata = { promptTokenCount: 2000 }
  const f = fixture([sse(fragment, frame(call('clock')))])
  await assert.rejects(f.run())
  assert.deepEqual(f.reads, [])
})

test('unexpected premium rate or overrun locks the ledger even on an incomplete or failed response', async () => {
  for (const change of [{ serviceTier: 'priority' }, { promptTokenCount: 100_000 }, { thoughtsTokenCount: 1025 }]) {
    const failed = frame(call('clock'))
    failed.usageMetadata = change
    failed.candidates[0].finishReason = 'MAX_TOKENS'
    const f = fixture([sse(failed), sse(frame(answer))])
    await assert.rejects(f.run(), { code: 'limit' })
    await assert.rejects(f.run(), { code: 'limit' })
    assert.deepEqual(f.reads, [])
    assert.equal(f.requests.length, 1)
  }
})

test('price includes cached input, tool overhead and thinking, with January tariff rollover', async t => {
  for (const [year, cost] of [[2026, 243], [2027, 486]]) {
    const mock = t.mock.method(Date, 'now', () => Date.UTC(year, 0, 1))
    const sample = { ...frame(answer), usageMetadata: { ...usage, serviceTier: 'unspecified' } }
    const f = fixture([sse(sample), sse(sample)])
    for (let i = 0; i < 2; i++) {
      assert.deepEqual(await f.run(), { text: answer.text, inputTokens: 160, outputTokens: 40, microUsd: cost })
    }
    mock.mock.restore()
  }
})

test('budget is reserved before fetch, is retained on an uncertain POST and checked before a read', async () => {
  const base = fixture([sse(frame(answer))])
  await base.run()
  const held = Math.ceil((Buffer.byteLength(base.requests[0].init.body) + 2048) * 1.5 + 1024 * 7.5)
  const low = fixture([], { budgetMicroUsd: held - 1 })
  await assert.rejects(low.run(), { code: 'limit' })
  assert.equal(low.requests.length, 0)
  const failed = fixture([new Response('', { status: 429 })], { budgetMicroUsd: held })
  await assert.rejects(failed.run())
  await assert.rejects(failed.run(), { code: 'limit' })
  assert.equal(failed.requests.length, 1)
  const exact = fixture([sse(frame(call('clock')))], { budgetMicroUsd: held })
  await assert.rejects(exact.run(), { code: 'limit' })
  assert.equal(exact.requests.length, 1)
  assert.deepEqual(exact.reads, [])
})

test('a STOP from the first part suppresses all other deltas inside the same event', async () => {
  const controller = new AbortController()
  const fragments = []
  const f = fixture([sse(frame({ text: 'A' }, { text: 'B' }, { text: 'C' }))])
  await assert.rejects(f.run({ signal: controller.signal, delta: s => {
    fragments.push(s)
    controller.abort()
  } }))
  assert.deepEqual(fragments, ['A'])
})
