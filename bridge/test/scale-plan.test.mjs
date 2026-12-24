import test from 'node:test'
import assert from 'node:assert/strict'
import { resolveScalePlan, scalePlanTool, spokenLevel } from '../scale-plan.mjs'

test('flat integer-only scale tool with separate frozen session inputs', () => {
  assert.equal(scalePlanTool.name, 'scale_plan')
  const { properties, required } = scalePlanTool.parameters
  assert.deepEqual(required, [])
  assert.deepEqual(Object.keys(properties).sort(), ['delta1', 'delta2', 'delta3', 'maximum', 'new_plan', 'start'])
  for (const spec of Object.values(properties)) assert.equal(spec.type, 'integer')
  assert.throws(() => { properties.fake = { type: 'string' } })
  const input = { new_plan: 1, start: 5, maximum: 12, delta1: -2 }
  const { state, result } = resolveScalePlan(input)
  input.start = 7
  result.steps[0].level = 0
  assert.deepEqual(state, { start: 5, maximum: 12, delta1: -2 })
  assert.ok(Object.isFrozen(state))
  assert.equal(resolveScalePlan({}, state).result.final, 3)
  assert.equal(resolveScalePlan({ delta1: -2 }).result.status, 'need_data')
})

test('a later step starts at the ceiling even if the previous raw result was much higher', () => {
  const { result } = resolveScalePlan({ start: 4, maximum: 9, delta1: 2, delta2: 7, delta3: -5 })
  assert.deepEqual(result.steps, [
    { delta: 2, raw: 6, level: 6, overflow: 0, underflow: 0 },
    { delta: 7, raw: 13, level: 9, overflow: 4, underflow: 0 },
    { delta: -5, raw: 4, level: 4, overflow: 0, underflow: 0 },
  ])
  assert.equal(result.final, 4)
  assert.equal(result.exceeded, true)
  assert.equal(result.summary, 'W symulacji po pierwszym ruchu poziom to sześć, po drugim dziewięć, a po trzecim cztery. Drugi ruch dałby trzynaście, czyli cztery ponad maksimum.')
})

test('lower bound and exact endpoints distinguish clamping from touching the limit', () => {
  const { result } = resolveScalePlan({ start: 1, maximum: 8, delta1: -4, delta2: 2 })
  assert.equal(result.final, 2)
  assert.equal(result.steps[0].raw, -3)
  assert.equal(result.steps[0].underflow, 3)
  assert.match(result.summary, /minus trzy, czyli trzy poniżej zera\.$/)
  const exact = resolveScalePlan({ start: 0, maximum: 8, delta1: 8, delta2: -8, delta3: 0 }).result
  assert.equal(exact.exceeded, false)
  assert.equal(exact.final, 0)
  assert.match(exact.summary, /Bez przekroczenia skali\.$/)
})

test('corrections replace specific movements and recompute every later result', () => {
  const initial = resolveScalePlan({ start: 3, maximum: 10, delta1: 9, delta2: -6, delta3: 3 })
  const fixFirst = resolveScalePlan({ delta1: 1 }, initial.state)
  assert.deepEqual(fixFirst.state, { ...initial.state, delta1: 1 })
  assert.deepEqual(fixFirst.result.steps.map(s => s.level), [4, 0, 3])
  const fixSecond = resolveScalePlan({ delta2: 2 }, fixFirst.state)
  assert.deepEqual(fixSecond.result.steps.map(s => s.level), [4, 6, 9])
  assert.equal(fixSecond.result.exceeded, false)
  const reduced = resolveScalePlan({ maximum: 5, delta3: -1 }, fixSecond.state)
  assert.deepEqual(reduced.result.steps.map(s => s.level), [4, 5, 4])
  assert.deepEqual(initial.state, { start: 3, maximum: 10, delta1: 9, delta2: -6, delta3: 3 })
})

test('missing data is clarified rather than guessed and a new simulation cannot inherit old steps', () => {
  const previous = resolveScalePlan({ start: 6, maximum: 10, delta1: 1, delta2: 2 })
  const reset = resolveScalePlan({ new_plan: 1, maximum: 3, delta3: 1 }, previous.state)
  assert.deepEqual(reset.state, { maximum: 3, delta3: 1 })
  assert.equal(reset.result.status, 'need_data')
  const gap = resolveScalePlan({ start: 3, delta1: -1 }, reset.state)
  assert.match(gap.result.summary, /drugim ruchu\?$/)
  assert.equal(resolveScalePlan({ delta2: -2 }, gap.state).result.final, 1)
  for (const input of [{}, { start: 1 }, { maximum: 2 }, { start: 4, maximum: 2, delta1: -1 },
    { start: 0, maximum: 3 }, { start: 0, maximum: 3, delta2: 1 }]) {
    const { result } = resolveScalePlan(input)
    assert.equal(result.status, 'need_data')
    assert.equal(result.final, undefined)
    assert.match(result.summary, /\?$/)
  }
})

test('successive crossings preserve all raw results and use only spoken words', () => {
  const values = { maximum: 2, start: 2, delta1: 5, delta2: -6 }
  assert.match(resolveScalePlan(values).result.summary, /siedem, a drugi minus cztery, oba poza skalą\.$/)
  const three = resolveScalePlan({ ...values, delta3: 4 }).result
  assert.deepEqual(three.steps.map(s => s.raw), [7, -4, 4])
  assert.match(three.summary, /siedem, drugi minus cztery, a trzeci cztery, wszystkie poza skalą\.$/)
  assert.doesNotMatch(three.summary, /\d|[-+]/)
  for (const [value, words] of [[-10000, 'minus dziesięć tysięcy'], [0, 'zero'], [1, 'jeden'],
    [22, 'dwadzieścia dwa'], [111, 'sto jedenaście'], [1004, 'tysiąc cztery'],
    [2000, 'dwa tysiące'], [15015, 'piętnaście tysięcy piętnaście'], [20000, 'dwadzieścia tysięcy']]) {
    assert.equal(spokenLevel(value), words)
  }
})

test('reject invalid bounds, unexpected properties, non-integers and non-numeric actions', () => {
  for (const bad of [null, [], 0, 'start', { start: -1 }, { start: 10001 }, { maximum: 0 },
    { maximum: 10001 }, { delta1: -10001 }, { delta2: 10001 }, { delta3: '3' },
    { delta1: null }, { delta2: 0.1 }, { delta3: Infinity }, { new_plan: true }, { new_plan: 2 },
    { delta4: 1 }, { set_volume: 3 }, JSON.parse('{"__proto__":9}'), Object.create({ delta1: 2 })]) {
    assert.throws(() => resolveScalePlan(bad))
  }
  assert.throws(() => resolveScalePlan({}, { new_plan: 1 }))
  for (const number of [20001, -10001, '0', false, 1.1]) assert.throws(() => spokenLevel(number))
})
