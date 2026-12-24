import test from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate } from 'node:timers/promises'
import { inspect } from 'node:util'
import { createGemini } from '../gemini.mjs'
import { instructions, tools } from '../server.mjs'

// Keep even a regression to the default fetch transport inside this process.
test.beforeEach(t => {
  const unexpected = t.mock.method(globalThis, 'fetch', () => { throw Error('Unexpected transport') })
  t.after(() => assert.equal(unexpected.mock.callCount(), 0))
})

const battery = { functionCall: { id: 'id-1', name: 'battery', args: {} }, thoughtSignature: 'YWJj' }
const value = { percent: 63, charging: false }
const frame = (parts, finishReason = 'STOP') => 'data: ' + JSON.stringify({
  modelVersion: 'gemini-3.8-flash',
  candidates: [{ index: 0, content: { role: 'model', parts }, finishReason: finishReason || undefined }],
  usageMetadata: { promptTokenCount: 100, candidatesTokenCount: 10, totalTokenCount: 110 },
}) + '\n\n'
const sse = body => new Response(body, { headers: { 'Content-Type': 'text/event-stream' } })

function attempt(first, read = () => value) {
  const stop = new AbortController()
  const posts = [], reads = [], deltas = []
  const client = createGemini({
    apiKey: 'synthetic', budgetMicroUsd: 1_000_000,
    fetchImpl: async (url, options) => {
      posts.push({ url: String(url), ...options })
      if (posts.length === 1) return first()
      return sse(frame([{ text: 'Bateria ma 63%.' }]))
    },
  })
  const run = client.run({
    text: 'Ile mam baterii?', history: [], tools, instructions, signal: stop.signal,
    read: async name => { reads.push(name); return read(name) },
    delta: fragment => deltas.push(fragment),
  })
  return { run, stop, posts, reads, deltas }
}

test('Gemini control: a valid complete exchange reaches the phone and returns the final answer', async () => {
  const { run, posts, reads } = attempt(() => sse(frame([battery])))
  assert.equal((await run).text, 'Bateria ma 63%.')
  assert.deepEqual(reads, ['battery'])
  assert.deepEqual(posts.map(p => p.method), ['POST', 'POST'])
})

test('Gemini cancellation after a tool frame but before EOF does not authorize a read', async () => {
  let cancelled = false
  const { run, stop, posts, reads, deltas } = attempt(() => sse(new ReadableStream({
    start(controller) { controller.enqueue(Buffer.from(frame([battery]))) },
    cancel() { cancelled = true },
  })))
  const rejection = assert.rejects(run)
  await setImmediate()
  stop.abort()
  await rejection
  await setImmediate()
  assert.equal(cancelled, true)
  assert.equal(posts.length, 1)
  assert.deepEqual(reads, [])
  assert.deepEqual(deltas, [])
})

test('Gemini cancellation during a stalled phone read discards its late result', async () => {
  const pending = Promise.withResolvers()
  const { run, stop, posts, reads, deltas } = attempt(() => sse(frame([battery])), () => pending.promise)
  const rejection = assert.rejects(run)
  await setImmediate()
  stop.abort()
  await rejection
  pending.resolve(value)
  await setImmediate()
  assert.deepEqual(reads, ['battery'])
  assert.equal(posts.length, 1)
  assert.deepEqual(deltas, [])
})

test('Gemini errors expose neither a key nor a raw server error, and never retry', async () => {
  const detail = 'private-fixture synthetic'
  for (const fail of [
    () => { throw new Error(detail, { cause: new Error(detail) }) },
    () => new Response(detail, { status: 403 }),
    () => sse('data: ' + JSON.stringify({ error: { message: detail } }) + '\n\n'),
  ]) {
    const { run, posts, reads, deltas } = attempt(fail)
    await assert.rejects(run, error => {
      assert.doesNotMatch(inspect(error, { showHidden: true }), /synthetic|private-fixture/)
      return true
    })
    assert.equal(posts.length, 1)
    assert.doesNotMatch(posts[0].url + posts[0].body, /synthetic/)
    assert.deepEqual(reads, [])
    assert.deepEqual(deltas, [])
  }
})

const forbidden = { functionCall: { id: 'id-2', name: 'send', args: {} } }
for (const [label, body] of [
  ['a forbidden second call', frame([battery, forbidden])],
  ['missing STOP', frame([battery], null)],
  ['a token limit', frame([battery], 'MAX_TOKENS')],
  ['an unterminated SSE frame', frame([battery]).slice(0, -1)],
  ['a truncated event after STOP', frame([battery]) + 'data: {"candidates":'],
]) {
  test('Gemini rejects ' + label + ' before any phone read', async () => {
    const { run, posts, reads } = attempt(() => sse(body))
    await assert.rejects(run)
    assert.deepEqual(reads, [])
    assert.equal(posts.length, 1)
  })
}
