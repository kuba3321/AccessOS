import test from 'node:test'
import assert from 'node:assert/strict'
import { createRealtimeBudget } from '../rt-budget.mjs'

// Shapes from QwenCloud's response.done examples, without the paid search plugin.
const voice = {
  total_tokens: 377, input_tokens: 336, output_tokens: 41,
  input_tokens_details: { text_tokens: 228, audio_tokens: 108 },
  output_tokens_details: { text_tokens: 9, audio_tokens: 32 },
}
const call = {
  total_tokens: 567, input_tokens: 524, output_tokens: 43,
  input_tokens_details: { text_tokens: 487, audio_tokens: 37 },
  output_tokens_details: { text_tokens: 43 },
}

function usage(audioIn, textIn, audioOut, textOut) {
  const input_tokens = audioIn + textIn
  const output_tokens = audioOut + textOut
  return {
    input_tokens, output_tokens, total_tokens: input_tokens + output_tokens,
    input_tokens_details: { audio_tokens: audioIn, text_tokens: textIn },
    output_tokens_details: { audio_tokens: audioOut, text_tokens: textOut },
  }
}

test('requires a positive whole budget in micro-USD', () => {
  for (const n of [null, undefined, '5', 0, -1, 0.1, NaN, Infinity, Number.MAX_SAFE_INTEGER + 1]) {
    assert.throws(() => createRealtimeBudget(n), RangeError)
  }
})

test('Singapore rates apply independently to audio and text in each direction', () => {
  for (const [counts, expected] of [
    [[100, 0, 0, 0], 93], [[0, 100, 0, 0], 23], [[0, 0, 100, 0], 187], [[0, 0, 0, 100], 70],
    [[100, 100, 100, 100], 373], [[1, 1, 1, 1], 4],
  ]) {
    const budget = createRealtimeBudget(expected)
    assert.equal(budget.spent, 0)
    assert.equal(budget.settle(usage(...counts)), true)
    assert.equal(budget.spent, expected)
  }
})

test('speech plus transcript and text-only tool calls round up once per response', () => {
  const budget = createRealtimeBudget(397)
  assert.equal(budget.settle(voice), true)
  assert.equal(budget.spent, 220) // 219.02
  assert.equal(budget.settle(call), true)
  assert.equal(budget.spent, 397) // +176.52
  assert.equal(budget.settle(usage(1, 0, 0, 0)), false)
  assert.equal(budget.spent, 398)
  assert.equal(budget.settle(voice), false)
  assert.equal(budget.spent, 398)
})

test('an interrupted turn with accurately reported input and no output is still charged', () => {
  const budget = createRealtimeBudget(10)
  assert.equal(budget.settle(usage(100, 10, 0, 0)), false)
  assert.equal(budget.spent, 96)
  assert.equal(budget.settle(usage(1, 1, 1, 1)), false)
  assert.equal(budget.spent, 96)
})

test('missing usage, unsupported fees and inconsistent totals permanently close the budget', () => {
  const bad = [
    undefined, null, [], {}, 'invalid', usage(0, 0, 0, 0),
    { ...voice, plugins: { search: { count: 1, strategy: 'agent' } } },
    { ...voice, total_tokens: 378 }, { ...voice, input_tokens: 337, total_tokens: 378 },
    { ...voice, output_tokens: 42, total_tokens: 378 },
    { ...voice, input_tokens_details: null }, { ...voice, output_tokens_details: [] },
    { ...voice, output_tokens_details: { text_tokens: 9 } },
    { ...voice, input_tokens_details: { text_tokens: 336, video_tokens: 1 } },
    { ...voice, output_tokens_details: { ...voice.output_tokens_details, cached_tokens: 1 } },
    { ...voice, input_tokens_details: { text_tokens: 337, audio_tokens: -1 } },
    { ...voice, output_tokens_details: { text_tokens: 1.5, audio_tokens: 39.5 } },
    usage(0, 0, Number.MAX_SAFE_INTEGER, 0),
  ]
  for (const key of Object.keys(voice)) {
    const partial = { ...voice }
    delete partial[key]
    bad.push(partial)
  }
  for (const n of [null, '108', 1.1, NaN, Infinity, Number.MAX_SAFE_INTEGER + 1]) {
    bad.push({ ...voice, input_tokens_details: { text_tokens: 228, audio_tokens: n } })
    bad.push({ ...voice, input_tokens: n })
  }
  for (const invalid of bad) {
    const budget = createRealtimeBudget(1_000_000)
    assert.equal(budget.settle(voice), true)
    assert.equal(budget.settle(invalid), false)
    assert.equal(budget.spent, 220)
    assert.equal(budget.settle(call), false)
    assert.equal(budget.spent, 220)
  }
})
