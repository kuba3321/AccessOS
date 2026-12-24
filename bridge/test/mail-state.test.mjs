import assert from 'node:assert/strict'
import test from 'node:test'
import { setImmediate } from 'node:timers/promises'
import { createHybrid } from '../hybrid.mjs'
import { deviceVoice } from '../device-voice.mjs'

const usage = {
  input_tokens: 2, output_tokens: 2, total_tokens: 4,
  input_tokens_details: { text_tokens: 1, audio_tokens: 1 },
  output_tokens_details: { text_tokens: 1, audio_tokens: 1 },
}

// Exercise the controller and evidence gate together. Only the two transports
// are fakes. A single nonzero PCM sample stands in for a provider audio frame.
function session(t, labWait) {
  const frames = [], results = [], metrics = [], repairs = [], ends = []
  let gate, sequence = 0, responses = 0
  const hybrid = createHybrid({
    style: 0, budgetMicroUsd: 10000, deviceMode: true, qwenOnly: true, deviceCapabilities: ['screen'], labWait,
    openVoice({ emit, requestPlanRepair }) {
      gate = deviceVoice({
        emit, requestPlanRepair, metric: m => metrics.push(m), end: reason => hybrid.close(reason),
      })
      return {
        result(id, value) { results.push({ id, speech: gate.result(id, value) }); return true },
        respond() { ++responses; return true },
        text(prompt) { repairs.push(prompt); return true },
        close() { gate.close() },
      }
    },
    read() { throw Error('Mailbox must not read the phone') },
    send(frame) {
      frames.push(frame)
      if (frame.type === 'audio') gate.forward()
      if (frame.type === 'drain') gate.drain(frame.id)
    },
    finish(reason) { ends.push(reason) },
  })
  t.after(() => hybrid.close('stop'))
  const emit = (type, fields) => gate.incoming({ type, ...fields })
  emit('ready')
  function start(op, query) {
    const id = 'mail' + ++sequence
    emit('speechStart')
    emit('speechEnd')
    emit('call', { name: 'mailbox', id, args: query === undefined ? { op } : { op, query } })
    emit('done', { usage })
    return id
  }
  async function ask(op, query) {
    const id = start(op, query)
    await setImmediate()
    assert.equal(results.at(-1)?.id, id)
    const { speech } = results.at(-1)
    assert.deepEqual(Object.keys(speech).sort(), ['status', 'summary'])
    return speech
  }
  function answer(text) {
    emit('transcript', { text })
    emit('audio', { data: 'AAE=' })
    emit('done', { usage })
  }
  function playback() {
    const at = frames.length
    answer(results.at(-1).speech.summary)
    assert.deepEqual(frames.slice(at).map(frame => frame.type), ['audio', 'drain'])
    return frames.at(-1).id
  }
  function played(id) {
    hybrid.played(id)
    gate.played(id)
  }
  async function hear(op, query) {
    const speech = await ask(op, query)
    played(playback())
    assert.equal(metrics.at(-1).sourceVerified, true)
    assert.equal(metrics.at(-1).outcome, 'played')
    return speech
  }
  return {
    frames, results, metrics, ends, repairs, start, ask, answer, playback, played, hear,
    noCall(text) { emit('speechStart'); emit('speechEnd'); answer(text) },
    stages: () => frames.filter(frame => frame.type === 'stage').map(frame => frame.stage),
    stop: () => hybrid.close('stop'),
    get responses() { return responses },
  }
}

test('barge-in retires a delayed comparison even while the next selection is playing', async t => {
  const hold = Promise.withResolvers()
  const s = session(t, stage => stage === 'compare' ? hold.promise : undefined)
  s.start('compare', 'administracja')
  await setImmediate()
  assert.deepEqual(s.stages(), ['search', 'compare'])
  assert.deepEqual(s.results, [])
  assert.equal(s.responses, 0)
  const book = await s.ask('read', 'biblioteka')
  assert.match(book.summary, /biblioteki/i)
  const id = s.playback()
  const emitted = s.frames.length
  hold.resolve()
  await setImmediate()
  assert.equal(s.results.length, 1)
  assert.equal(s.responses, 1)
  assert.equal(s.frames.length, emitted)
  assert.deepEqual(s.ends, [])
  s.played(id)
  assert.match((await s.hear('deadline')).summary, /książkę/i)
  assert.equal(s.metrics[0].outcome, 'interrupted')
})

test('STOP discards unresolved search or comparison and a new connection starts without a source', async t => {
  for (const op of ['search', 'compare']) {
    const hold = Promise.withResolvers()
    const s = session(t, stage => stage === op ? hold.promise : undefined)
    s.start(op, 'administracja')
    await setImmediate()
    assert.equal(s.stages().at(-1), op)
    assert.equal(s.results.length, 0)
    s.stop()
    const emitted = s.frames.length
    hold.resolve()
    await setImmediate()
    assert.deepEqual(s.ends, ['stop'])
    assert.equal(s.frames.length, emitted)
    assert.equal(s.results.length, 0)
    assert.equal(s.responses, 0)
  }
  const fresh = session(t)
  assert.equal((await fresh.hear('deadline')).status, 'need_data')
  assert.equal((await fresh.hear('read_draft')).status, 'need_data')
})

test('interrupting a long read keeps the reply deadline distinct from the visit and supports a spoken draft', async t => {
  const s = session(t)
  const pair = await s.hear('compare', 'administracja')
  assert.match(pair.summary, /siódmego.*dziesiątego/)
  assert.doesNotMatch(pair.summary, /piętnastego/)
  const read = await s.ask('read')
  assert.match(read.summary, /piętnastego.*dziesiątego/)
  const interrupted = s.playback()
  const deadline = await s.ask('deadline')
  assert.equal(s.stages().at(-1), 'check')
  assert.equal(s.metrics.at(-1).outcome, 'interrupted')
  assert.equal(deadline.summary, 'Do dziesiątego stycznia do szesnastej.')
  const current = s.playback()
  const recorded = s.metrics.length
  s.played(interrupted)
  assert.equal(s.metrics.length, recorded)
  s.played(current)
  const draft = await s.hear('draft')
  assert.match(draft.summary, /^Szkic do administracji.*Niczego nie wysłano\.$/)
  assert.deepEqual(await s.hear('read_draft'), draft)
  assert.deepEqual(s.ends, [])
})

test('first read selects the source on playback, but a new draft requires its own acknowledgement', async t => {
  const s = session(t)
  await s.ask('read', 'administracja')
  s.playback()
  assert.equal((await s.hear('deadline')).status, 'ok')
  await s.ask('draft')
  const late = s.playback()
  const absent = await s.ask('read_draft')
  assert.equal(absent.status, 'need_data')
  s.played(late)
  s.played(s.playback())
  assert.equal((await s.hear('read_draft')).status, 'need_data')
  const draft = await s.hear('draft')
  assert.deepEqual(await s.hear('read_draft'), draft)
})

test('switching threads, an empty search and ambiguity never replay a stale draft or deadline', async t => {
  const s = session(t)
  await s.hear('draft', 'administracja')
  assert.equal((await s.hear('compare', 'biblioteka')).status, 'need_data')
  assert.ok(!s.stages().includes('compare'))
  assert.equal((await s.hear('read_draft')).status, 'need_data')
  assert.match((await s.hear('deadline')).summary, /książkę/i)
  for (const [query, status] of [['bank', 'empty'], ['odbiór', 'ambiguous']]) {
    await s.hear('draft', 'administracja')
    assert.equal((await s.hear('search', query)).status, status)
    assert.equal((await s.hear('deadline')).status, 'need_data')
    assert.equal((await s.hear('read_draft')).status, 'need_data')
  }
})

test('a provider cannot replay an old answer without a fresh tool after no matches', async t => {
  const s = session(t)
  const old = await s.hear('deadline', 'administracja')
  await s.hear('search', 'bank')
  const before = s.frames.length
  s.noCall(old.summary)
  assert.equal(s.frames.slice(before).some(f => ['audio', 'drain'].includes(f.type)), false)
  assert.deepEqual(s.ends, ['evidence'])
})

test('a rejected transcript awaiting repair does not replace the previously heard source', async t => {
  const s = session(t)
  await s.hear('search', 'biblioteka')
  await s.ask('read', 'administracja')
  const at = s.frames.length
  s.answer('Zupełnie inna treść.')
  assert.equal(s.repairs.length, 1)
  assert.equal(s.frames.slice(at).some(f => ['audio', 'drain'].includes(f.type)), false)
  assert.match((await s.hear('deadline')).summary, /książkę/i)
  assert.deepEqual(s.ends, [])
})
