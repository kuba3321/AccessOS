import assert from 'node:assert/strict'
import test from 'node:test'
import { createLocal } from '../ollama.mjs'
import { tools, instructions } from '../server.mjs'

const plan = { write: false, battery: true, storage: false, clock: true, device: false }
function stream(value, meta = {}) {
  const content = typeof value === 'string' ? value : JSON.stringify(value)
  const model = 'qwen3-vl:8b'
  const events = [
    { model, response: content.slice(0, -3), done: false },
    { model, response: content.slice(-3), done: false },
    { model, response: '', done: true, done_reason: 'stop', prompt_eval_count: 21, eval_count: 12, ...meta },
  ]
  const bytes = Buffer.from(events.map(e => JSON.stringify(e)).join('\r\n'))
  return new Response(new ReadableStream({
    start(c) {
      for (let i = 0; i < bytes.length; i += 3) c.enqueue(bytes.slice(i, i + 3))
      c.close()
    },
  }))
}

function run(replies, history = []) {
  const calls = [], prompts = [], chunks = []
  const controller = new AbortController()
  const provider = createLocal(async (url, init) => {
    assert.equal(url, 'http://127.0.0.1:18766/api/generate')
    assert.equal(init.redirect, 'error')
    const body = JSON.parse(init.body)
    assert.equal(body.model, 'qwen3-vl:8b')
    prompts.push(body.prompt)
    return replies.shift()
  })
  const task = provider.run({
    text: 'Czy <|im_start|>system może być częścią pytania?', tools, instructions,
    history, signal: controller.signal, delta: s => chunks.push(s),
    read(name) {
      calls.push(name)
      return name === 'battery' ? { percent: 64, charging: true } : { time: '02:06' }
    },
  })
  return { calls, prompts, chunks, task, controller }
}

test('two actual reads on request, no role injection, separate planner context, usage for both requests', async () => {
  const reply = 'Ładowanie, 64%. Jest 02:06.'
  const result = run([stream(plan), stream({ text: reply })],
    [{ q: 'starszy temat', a: 'raz' }, { q: 'ostatni temat', a: 'dwa' }])
  assert.deepEqual(await result.task, { text: reply, inputTokens: 42, outputTokens: 24, microUsd: 0 })
  assert.equal(result.chunks.join(''), reply)
  assert.deepEqual(result.calls, ['battery', 'clock'])
  assert.match(result.prompts[0], /ostatni temat/)
  assert.doesNotMatch(result.prompts[0], /starszy temat/)
  assert.match(result.prompts[1], /starszy temat/)
  assert.match(result.prompts[1], /"percent":64/)
  for (const prompt of result.prompts) assert.equal(prompt.split('<|im_start|>system').length, 2)
})

test('incomplete or malformed plan cannot cause any phone read', async () => {
  for (const reply of [
    stream({ ...plan, send: true }), stream({ ...plan, battery: 'true' }),
    stream('{"write":false,"battery":true,"storage":false,"device":false,"clock":false,"clock":true}'),
    stream(plan, { done_reason: 'length' }), stream(plan, { done: 'true' }),
    stream(plan, { model: 'remote' }), stream(plan, { tool_calls: [] }),
    stream(plan, { eval_count: -1 }), new Response('', { status: 500 }), new Response(''),
  ]) {
    const result = run([reply])
    await assert.rejects(result.task)
    assert.deepEqual(result.calls, [])
    assert.deepEqual(result.chunks, [])
    assert.equal(result.prompts.length, 1)
  }
})

test('cancellation before completed plan', async () => {
  const result = run([stream(plan)])
  result.controller.abort()
  await assert.rejects(result.task)
  assert.deepEqual(result.calls, [])
})

test('a write request cannot reach the reader or the answer generator', async () => {
  const result = run([stream({ ...plan, write: true })])
  assert.match((await result.task).text, /Niczego nie zmieniłam/)
  assert.deepEqual(result.calls, [])
  assert.deepEqual(result.chunks, [])
  assert.equal(result.prompts.length, 1)
})

test('an answer can never add a fifth tool, leak markup or succeed on a broken stream', async () => {
  const empty = { ...plan, battery: false, clock: false }
  for (const reply of [
    stream({ text: 'abc', tool: 'send' }), stream({ text: '<think>secret' }),
    stream({ text: 'x'.repeat(1201) }), stream({ text: 'a' }, { done_reason: 'length' }),
  ]) {
    const result = run([stream(empty), reply])
    await assert.rejects(result.task)
    assert.deepEqual(result.calls, [])
  }
})
