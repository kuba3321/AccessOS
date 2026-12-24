import test from 'node:test'
import assert from 'node:assert/strict'
import { deviceVoice, forSpeech } from '../device-voice.mjs'
import { fitResult, fitRequest } from '../device-registry.mjs'

test('spoken data retains exact volume, uses words and preserves the byte-level fit decision', () => {
  const raw = { available_bytes: 9710776320, total_bytes: 10411143168, available_gb: 9.71, total_gb: 10.411 }
  const formatted = forSpeech('storage', raw)
  assert.equal(formatted.available_bytes, raw.available_bytes)
  assert.match(formatted.available_spoken, /dziewięć gigabajtów i siedemset megabajtów/)
  assert.equal(formatted.available_gb, undefined)
  assert.equal(raw.available_gb, 9.71)
  const plan = fitRequest({ size_mb: 600, count: 3 })
  for (const remaining of [0, -1, 1, 7910776320]) {
    const fit = fitResult(plan, { available_bytes: plan.required_bytes + remaining })
    const output = forSpeech('storage_fit', fit)
    assert.equal(output.fits, remaining >= 0)
    assert.match(output.summary, /jeden gigabajt i osiemset megabajtów/)
    assert.doesNotMatch(output.summary, /[0-9]/)
    if (remaining === -1) assert.match(output.summary, /Nie, zabraknie miejsca/)
  }
  assert.deepEqual(forSpeech('memory', { unavailable: 'denied' }), { unavailable: 'denied' })
})
import { createHybrid } from '../hybrid.mjs'

const usage = { total_tokens: 4, input_tokens: 2, output_tokens: 2,
  input_tokens_details: { text_tokens: 1, audio_tokens: 1 },
  output_tokens_details: { text_tokens: 1, audio_tokens: 1 } }

function pair(budgetMicroUsd = 50000) {
  const frames = [], rows = []
  let gate, ended
  const hybrid = createHybrid({
    style: 0, deviceMode: true, deviceCapabilities: [], qwenOnly: true, budgetMicroUsd,
    openVoice({ emit }) {
      gate = deviceVoice({
        emit, practice: false, metric: row => rows.push(row),
        end: reason => hybrid.close(reason),
      })
      return { close() {} }
    },
    send(frame) {
      frames.push(frame)
      if (frame.type === 'audio') gate.forward()
      if (frame.type === 'drain') gate.drain(frame.id)
    },
    finish(reason, stats) { gate.close(reason); ended = { reason, stats } },
  })
  const push = (type, options = {}) => gate.incoming({ type, ...options })
  function ask() { push('speechStart'); push('speechEnd') }
  function answer(data = 'AAE=', counters = usage) {
    push('audio', { data })
    push('transcript', { text: 'Poufna odpowiedź.' })
    push('done', { usage: counters })
  }
  push('ready')
  ask()
  return { frames, rows, push, ask, answer, get ended() { return ended },
    played() { hybrid.played(1); gate.played(1) }, stop() { hybrid.close('stop') } }
}

test('device audio is held until the controller settles the whole response', () => {
  for (const [budget, counters] of [[4, usage], [1000, { ...usage, total_tokens: 5 }]]) {
    const p = pair(budget)
    p.answer('AAE=', counters)
    assert.equal(p.ended.reason, 'limit')
    assert(!p.frames.some(f => f.type === 'audio' || f.type === 'drain'))
    assert.equal(p.rows[0].forwardMs, undefined)
  }
})

test('interruption discards the PCM and late usage counts only in the session total', () => {
  const p = pair()
  p.push('audio', { data: 'AP8=' })
  p.push('transcript', { text: 'Bateria ma 3%.' })
  p.ask()
  p.push('usage', { usage })
  p.answer()
  assert.deepEqual(p.frames.filter(f => f.type === 'audio'), [{ type: 'audio', data: 'AAE=' }])
  p.played()
  p.stop()
  assert.deepEqual(p.rows.map(r => [r.outcome, r.microUsd]), [['interrupted', 0], ['played', 4]])
  assert.equal(p.ended.stats.qwenMicroUsd, 8)
  assert.equal(p.rows[1].peak, 256)
  assert(!JSON.stringify(p.rows).includes('Poufna'))
})

test('a size correction answered without a fresh comparison cannot reach playback', () => {
  for (const text of [
    'Teraz potrzebny jest tylko półtora gigabajta, więc miejsca starczy z dużym zapasem. Po zapisaniu zostanie ponad dziewięć i pół gigabajta wolnego miejsca.',
    'Po pobraniu zostanie 7,9 GB.',
    'Tak, wystarczy miejsca.',
    'Nie, zabraknie miejsca.',
  ]) {
    const p = pair()
    p.push('audio', { data: 'AAE=' })
    p.push('transcript', { text })
    p.push('done', { usage })
    assert.equal(p.ended?.reason, 'evidence')
    assert(!p.frames.some(f => f.type === 'audio' || f.type === 'drain'))
  }
})

test('asserting the internet is back requires a fresh validated observation', () => {
  const p = pair()
  p.push('audio', { data: 'AAE=' })
  p.push('transcript', { text: 'Internet wrócił. Możesz teraz pobrać bilet.' })
  p.push('done', { usage })
  assert.equal(p.ended?.reason, 'evidence')
  assert(!p.frames.some(f => f.type === 'audio' || f.type === 'drain'))
})

test('a camera, flash and microphone assertion without system evidence cannot reach playback', () => {
  const p = pair()
  p.push('audio', { data: 'AAE=' })
  p.push('transcript', { text: 'Tak, twój telefon ma aparat z lampą błyskową i mikrofon.' })
  p.push('done', { usage })
  assert.equal(p.ended?.reason, 'evidence')
  assert(!p.frames.some(f => f.type === 'audio' || f.type === 'drain'))
})

test('digital silence never acknowledges a delivered device answer', () => {
  const p = pair()
  p.answer('AAA=')
  assert.equal(p.ended.reason, 'evidence')
  assert.equal(p.ended.stats.qwenMicroUsd, 4)
  assert(!p.frames.some(f => f.type === 'audio' || f.type === 'drain'))
})

test('buffer size is bounded even when the supplier never signals completion', () => {
  const p = pair()
  const data = Buffer.alloc(48000, 1).toString('base64')
  for (let i = 0; i < 22; i++) p.push('audio', { data })
  assert.throws(() => p.push('audio', { data }))
  assert(!p.frames.some(f => f.type === 'audio'))
  p.stop()
})

// Keep the real controller, budget, planner and device gate. The fake adapter
// exposes every attempt to write to the model or read a physical sensor.
function planner(t, { budget = 50000, accept = true, repair = true } = {}) {
  const rows = [], frames = [], results = [], prompts = [], calls = [], reviews = [], reads = []
  let gate, ended, serial = 0
  const owner = createHybrid({
    style: 0, deviceMode: true, deviceCapabilities: ['battery'], qwenOnly: true, budgetMicroUsd: budget,
    openVoice({ emit, requestPlanRepair }) {
      gate = deviceVoice({
        emit, practice: false, metric: m => rows.push(m), end: reason => owner.close(reason),
        inspectCall(turn, name) { calls.push(name) },
        inspectAnswer(turn, readings, text) { reviews.push({ turn, readings, text }) },
        requestPlanRepair: repair ? requestPlanRepair : undefined,
      })
      return {
        close() {}, respond() { return true },
        result(id, result) { results.push(gate.result(id, result)); return true },
        text(prompt) { prompts.push(prompt); return accept },
      }
    },
    read(name) { reads.push(name); return { percent: 63, charging: false } },
    send(frame) {
      frames.push(frame)
      if (frame.type === 'audio') gate.forward()
      if (frame.type === 'drain') gate.drain(frame.id)
    },
    finish(reason, stats) { gate.close(reason); ended = { reason, stats } },
  })
  t.after(() => owner.close('stop'))
  const push = (type, options = {}) => gate.incoming({ type, ...options })
  const ask = () => { push('speechStart'); push('speechEnd') }
  const done = () => push('done', { usage })
  const call = (name, args = {}) => push('call', { id: 'tool_' + ++serial, name, args })
  function plan() {
    call('time_plan', { name1: 'poczta', minutes1: 4, name2: 'kiosk', minutes2: 3, budget: 9 })
    done()
    const result = results.at(-1)
    assert.deepEqual(Object.keys(result).sort(), ['slots', 'status', 'summary'])
    assert.deepEqual(result.slots, { name1: 'poczta', name2: 'kiosk' })
    assert.equal(result.status, 'ok')
    return result.summary
  }
  function answer(text, data = 'AAE=', invalid = false) {
    push('audio', { data })
    push('transcript', { text, invalid })
    done()
  }
  function played() {
    const { type, id } = frames.at(-1)
    assert.equal(type, 'drain')
    owner.played(id)
    gate.played(id)
  }
  push('ready'); ask()
  return { push, ask, done, call, plan, answer, played, rows, frames, prompts, calls, reviews, reads,
    audio: () => frames.filter(f => f.type === 'audio'), stop: () => owner.close('stop'),
    get ended() { return ended } }
}

test('one fixed repair retains the original result, charges both answers and releases only the corrected audio', t => {
  const p = planner(t)
  const summary = p.plan()
  const altered = summary.replace('siedem', 'pięć') + ' Nieufny dopisek.'
  p.answer(altered, 'AP8=')
  assert.equal(p.prompts.length, 1)
  assert.doesNotMatch(p.prompts[0], /poczta|kiosk|dopisek/u)
  assert.deepEqual(p.audio(), [])
  assert.deepEqual(p.reviews, [])
  p.answer(summary.replace('siedem minut', '7 min.'))
  p.played(); p.stop()
  assert.deepEqual(p.audio(), [{ type: 'audio', data: 'AAE=' }])
  assert.equal(p.reviews.length, 1)
  assert.equal(p.reviews[0].readings.get('time_plan').summary, summary)
  assert.equal(p.reviews[0].readings.get('time_plan').used_minutes, 7)
  assert.deepEqual(p.calls, ['time_plan'])
  assert.deepEqual(p.reads, [])
  assert.equal(p.ended.stats.qwenMicroUsd, 12)
  const [row] = p.rows
  assert.deepEqual([row.planUsed, row.planRepair, row.planVerified, row.planMissing], [true, true, true, false])
  assert.deepEqual([row.outcome, row.responses, row.microUsd], ['played', 3, 12])
  for (const key of ['firstMs', 'firstAttemptMs', 'lastPcmMs', 'bufferMs', 'verifyMs', 'forwardMs']) {
    assert.ok(Number.isFinite(row[key]) && row[key] >= 0, key)
  }
  assert.ok(row.firstAttemptMs <= row.firstMs && row.firstMs <= row.lastPcmMs && row.lastPcmMs <= row.forwardMs)
  assert.doesNotMatch(JSON.stringify(row), /poczta|kiosk|minut|dopisek|AAE=|AP8=/u)
})

test('a second mismatch or any tool call during repair is charged once and stops before audio or another read', t => {
  for (const tool of [null, 'time_plan', 'battery', 'finish_conversation']) {
    const p = planner(t)
    const summary = p.plan()
    p.answer(summary.replace('kiosk', 'szkoła'))
    if (tool) {
      p.call(tool)
      p.call('battery')
      p.push('audio', { data: 'AAE=' })
      p.push('transcript', { text: summary })
      p.done()
    } else p.answer(summary + ' Koniec.')
    assert.equal(p.ended.reason, 'evidence')
    assert.equal(p.ended.stats.qwenMicroUsd, 12)
    assert.equal(p.rows[0].microUsd, 12)
    assert.equal(p.rows[0].planVerified, false)
    assert.equal(p.rows[0].forwardMs, undefined)
    assert.equal(p.prompts.length, 1)
    assert.equal(p.reviews.length, 1)
    assert.deepEqual(p.calls, ['time_plan'])
    assert.deepEqual(p.reads, [])
    assert.deepEqual(p.audio(), [])
  }
})

test('a denied repair, exhausted budget, missing transcript, silence or independent device conflict cannot be retried', t => {
  for (const [options, text, data, invalid, reason, requests] of [
    [{ repair: false }, 'Inny wynik.', 'AAE=', false, 'evidence', 0],
    [{ accept: false }, 'Inny wynik.', 'AAE=', false, 'evidence', 1],
    [{ budget: 8 }, 'Inny wynik.', 'AAE=', false, 'limit', 0],
    [{}, '', 'AAE=', false, 'evidence', 0],
    [{}, 'Niespójne wersje.', 'AAE=', true, 'evidence', 0],
    [{}, 'Inny wynik.', 'AAA=', false, 'evidence', 0],
    [{}, 'Bateria ma 75%.', 'AAE=', false, 'evidence', 0],
  ]) {
    const p = planner(t, options)
    p.plan(); p.answer(text, data, invalid)
    assert.equal(p.ended.reason, reason)
    assert.equal(p.ended.stats.qwenMicroUsd, 8)
    assert.equal(p.prompts.length, requests)
    assert.deepEqual(p.audio(), [])
  }
})

test('interruption retires the rejected buffer, its pending repair and the plan evidence', t => {
  const p = planner(t)
  const summary = p.plan()
  p.answer(summary + ' Tak.', 'AP8=')
  p.ask()
  p.push('usage', { usage })
  p.answer(summary)
  assert.equal(p.ended.reason, 'evidence')
  assert.equal(p.ended.stats.qwenMicroUsd, 16)
  assert.deepEqual(p.rows.map(r => [r.outcome, r.planUsed, r.planRepair, r.planMissing]), [
    ['interrupted', true, true, false], ['evidence', false, false, true],
  ])
  assert.equal(p.prompts.length, 1)
  assert.equal(p.reviews.length, 1)
  assert.deepEqual(p.audio(), [])
})

test('missing planner evidence is separate from other vetoes and cannot initiate a repair', t => {
  const p = planner(t)
  p.answer('Najpierw zakupy, potem spacer. Razem pięć minut, zostanie minuta zapasu.')
  assert.equal(p.ended.reason, 'evidence')
  assert.equal(p.rows[0].planMissing, true)
  assert.equal(p.rows[0].planVerified, null)
  assert.deepEqual(p.prompts, [])
  assert.deepEqual(p.audio(), [])
})
