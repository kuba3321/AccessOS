import assert from 'node:assert/strict'
import test from 'node:test'
import { resolveTimePlan, spokenMinutes, timePlanTool } from '../time-plan.mjs'

const tasks = {
  name1: 'Śniadanie', minutes1: 5,
  name2: 'SPaCER', minutes2: 12,
  name3: 'Herbata', minutes3: 4,
}
const proposal = { ...tasks, required1: 1, reserve: 4, budget: 23, hypothetical: 1 }

test('flat tool contract has no custom enums or uncontrolled arguments', () => {
  assert.equal(timePlanTool.name, 'time_plan')
  const { parameters } = timePlanTool
  assert.equal(parameters.type, 'object')
  assert.deepEqual(parameters.required, [])
  for (const [name, field] of Object.entries(parameters.properties)) {
    assert.ok(['integer', 'string'].includes(field.type), name)
    assert.ok(field.description)
    assert.equal(field.enum, undefined)
  }
  assert.deepEqual(JSON.parse(JSON.stringify(timePlanTool)), timePlanTool)
  assert.throws(() => { parameters.properties.fake = { type: 'string' } })
})

test('a hypothetical sum, new constraints and a shorter deadline retain every unmodified field', () => {
  const first = resolveTimePlan({ ...tasks, mode: 'sum', budget: 20, hypothetical: 1 })
  assert.deepEqual(first.result, {
    status: 'sum', total_minutes: 21, used_minutes: 21, left_minutes: -1,
    reserve_minutes: 0, order: ['śniadanie', 'spacer', 'herbata'], hypothetical: true,
    summary: 'Przy tych założeniach razem dwadzieścia jeden minut. Jeśli limit to dwadzieścia minut, przekroczenie to jedna minuta.',
  })
  const second = resolveTimePlan({ required1: 1, priority2: 1, priority3: 2, reserve: 3 }, first.state)
  assert.deepEqual(second.result.order, ['śniadanie', 'spacer'])
  assert.equal(second.result.left_minutes, 3)
  const revised = resolveTimePlan({ budget: 12 }, second.state)
  assert.deepEqual(revised.state, { ...second.state, budget: 12 })
  assert.deepEqual(revised.result.order, ['śniadanie', 'herbata'])
  assert.equal(revised.result.status, 'ok')
  assert.equal(revised.result.used_minutes, 9)
  assert.equal(revised.result.left_minutes, 3)
  assert.equal(revised.result.reserve_minutes, 3)
  assert.match(revised.result.summary, /^Przy tych założeniach ważniejszy wariant narusza rezerwę, więc najpierw śniadanie, potem herbata, razem dziewięć minut, zapas to trzy minuty\.$/)
})

test('priority, duration, obligation, reserve and hypothetical changes are independent', () => {
  const first = resolveTimePlan(proposal)
  const swap = resolveTimePlan({ priority3: 1 }, first.state)
  assert.deepEqual(swap.result.order, ['śniadanie', 'herbata'])
  assert.equal(swap.result.left_minutes, 14)
  const faster = resolveTimePlan({ minutes2: 8, hypothetical: 0 }, swap.state)
  assert.deepEqual(faster.result.order, ['śniadanie', 'herbata', 'spacer'])
  assert.equal(faster.result.hypothetical, false)
  assert.match(faster.result.summary, /^Najpierw śniadanie, potem herbata, na końcu spacer/)
  const mandatory = resolveTimePlan({ required2: 1, priority2: 3, reserve: 10 }, faster.state)
  assert.deepEqual(mandatory.result.order, ['śniadanie', 'spacer'])
  const zero = resolveTimePlan({ reserve: 0, budget: 13 }, mandatory.state)
  assert.equal(zero.result.left_minutes, 0)
  assert.match(zero.result.summary, /zero minut/)
  const other = resolveTimePlan({ budget: 4, required1: 0, required2: 0 }, zero.state)
  assert.deepEqual(other.result.order, ['herbata'])
})

test('required tasks are never dropped to manufacture a plan and an impossible result can be corrected', () => {
  const impossible = resolveTimePlan({ ...proposal, budget: 12, required3: 1 })
  assert.equal(impossible.result.status, 'impossible')
  assert.deepEqual(impossible.result.order, [])
  assert.equal(impossible.result.used_minutes, null)
  assert.equal(impossible.result.left_minutes, null)
  assert.equal(impossible.result.shortfall_minutes, 1)
  assert.match(impossible.result.summary, /obowiązkowych zadań nie można pominąć/)
  assert.match(impossible.result.summary, /minimum z rezerwą to trzynaście minut, a potrzebny dodatkowy czas to jedna minuta/)
  assert.deepEqual(resolveTimePlan({ budget: 13 }, impossible.state).result.order, ['śniadanie', 'herbata'])
  for (const budget of [0, 3, 4, 7]) {
    const result = resolveTimePlan({ ...tasks, budget, reserve: 4 }).result
    assert.equal(result.status, 'impossible')
    assert.equal(result.shortfall_minutes, 8 - budget)
    assert.doesNotMatch(result.summary, /obowiązkowych/)
    assert.match(result.summary, /osiem minut/)
    assert.ok(result.summary.endsWith(spokenMinutes(8 - budget) + '.'))
  }
  assert.deepEqual(resolveTimePlan({ ...tasks, budget: 8, reserve: 4 }).result.order, ['herbata'])
})

test('a sum without deadline does not invent one, a missing budget alone permits a follow-up', () => {
  const sum = resolveTimePlan({ name1: 'Obiad', minutes1: 25, mode: 'sum' })
  assert.equal(sum.result.left_minutes, null)
  assert.equal(sum.result.summary, 'Razem dwadzieścia pięć minut.')
  const equal = resolveTimePlan({ mode: 'sum', budget: 25 }, sum.state)
  assert.equal(equal.result.summary, 'Razem dwadzieścia pięć minut. Jeśli limit to dwadzieścia pięć minut, zapas to zero minut.')
  const question = resolveTimePlan({ new_plan: 1, name1: 'Spacer', minutes1: 7 }, sum.state)
  assert.equal(question.result.status, 'need_data')
  assert.ok(Object.isFrozen(question.state))
  const reply = resolveTimePlan({ budget: 8 }, question.state)
  assert.deepEqual(reply.result.order, ['spacer'])
  assert.equal(reply.result.left_minutes, 1)
  assert.equal(reply.result.summary, 'Plan to spacer, razem siedem minut, zapas to jedna minuta.')
  const strict = resolveTimePlan({ mode: 'sum', reserve: 2 }, reply.state)
  assert.match(strict.result.summary, /rezerwa jest za mała/)
})

test('a reset does not inherit obligations, deadlines or a hypothetical assumption', () => {
  const saved = resolveTimePlan(proposal).state
  const clean = resolveTimePlan({ new_plan: 1, name1: 'Pranie', minutes1: 40, budget: 40 }, saved)
  assert.deepEqual(clean.state, {
    reserve: 0, hypothetical: 0, name1: 'pranie', minutes1: 40, budget: 40, required1: 0, priority1: 1,
  })
  for (const [args, previous] of [
    [{}, undefined], [{ budget: 30 }, undefined], [{ minutes1: 5 }, undefined],
    [{ new_plan: 1, name1: 'Pranie' }, saved],
    [{ name1: 'Kawa', minutes1: 1, name3: 'Przerwa', minutes3: 3 }, undefined],
    [{ ...clean.state, priority2: 1 }, undefined],
  ]) {
    const missing = resolveTimePlan(args, previous)
    assert.equal(missing.state, undefined)
    assert.equal(missing.result.status, 'need_data')
    assert.match(missing.result.summary, /\?$/)
  }
})

test('all permutations preserve canonical names, times and obligations on every later budget update', () => {
  const first = resolveTimePlan({ ...tasks, mode: 'sum', budget: 23, hypothetical: 1 })
  const orders = [[1, 2, 3], [1, 3, 2], [2, 1, 3], [2, 3, 1], [3, 1, 2], [3, 2, 1]]
  for (const order of orders) {
    const args = { reserve: 4 }
    for (const [slot, original] of order.entries()) {
      args['name' + (slot + 1)] = tasks['name' + original].toUpperCase()
      args['required' + (slot + 1)] = original === 1 ? 1 : 0
      args['priority' + (slot + 1)] = original
    }
    const plan = resolveTimePlan(args, first.state)
    assert.deepEqual(plan.result.order, ['śniadanie', 'spacer'])
    assert.equal(plan.result.used_minutes, 17)
    assert.equal(plan.state.name1, 'śniadanie')
    assert.equal(plan.state.required1, 1)
    assert.equal(plan.state.minutes3, 4)
    const shorter = resolveTimePlan({ budget: 13 }, plan.state)
    assert.deepEqual(shorter.result.order, ['śniadanie', 'herbata'])
    assert.equal(shorter.result.left_minutes, 4)
    assert.equal(shorter.result.hypothetical, true)
    const onlyMandatory = resolveTimePlan({ budget: 9 }, shorter.state)
    assert.deepEqual(onlyMandatory.result.order, ['śniadanie'])
  }
})

test('a labeled partial move changes only the named task and later positions need disambiguation', () => {
  const prior = resolveTimePlan(proposal).state
  const moved = resolveTimePlan({ name1: 'herbata', minutes1: 6, required1: 1, priority1: 1 }, prior)
  assert.deepEqual(moved.state, { ...prior, minutes3: 6, required3: 1, priority3: 1, labelsRequired: 1 })
  assert.deepEqual(moved.result.order, ['śniadanie', 'herbata'])
  for (const args of [{ minutes1: 3 }, { required3: 0 }, { priority2: 1, budget: 1 }]) {
    const question = resolveTimePlan(args, moved.state)
    assert.equal(question.result.status, 'need_data')
    assert.deepEqual(question.state, moved.state)
    assert.equal(Object.isFrozen(question.state), true)
  }
  const clarified = resolveTimePlan({ name2: 'Herbata', minutes2: 2, required2: 0 }, moved.state)
  assert.equal(clarified.state.minutes3, 2)
  assert.equal(clarified.state.required3, 0)
  assert.equal(clarified.state.minutes2, 12)
  assert.equal(clarified.state.required1, 1)
  const changedTime = resolveTimePlan({ budget: 10, reserve: 3 }, clarified.state)
  assert.deepEqual(changedTime.result.order, ['śniadanie', 'herbata'])
  assert.equal(changedTime.result.left_minutes, 3)
})

test('unknown, repeated or partly unlabeled changes never apply a fragment or discard the heard plan', () => {
  const saved = resolveTimePlan(proposal).state
  for (const args of [
    { name1: 'Pranie' }, { name2: 'Herbata', name1: 'HERBATA' },
    { name1: 'Herbata', minutes3: 3 }, { name2: 'Śniadanie', priority1: 2 },
    { name3: 'Spacer', required2: 0, reserve: 0, hypothetical: 0 },
  ]) {
    const question = resolveTimePlan(args, saved)
    assert.equal(question.result.status, 'need_data')
    assert.deepEqual(question.state, saved)
    const continuation = resolveTimePlan({ budget: 13 }, question.state)
    assert.deepEqual(continuation.result.order, ['śniadanie', 'herbata'])
    assert.equal(continuation.result.left_minutes, 4)
  }
  const moved = resolveTimePlan({ name1: 'herbata', minutes1: 2 }, saved)
  const reset = resolveTimePlan({ new_plan: 1, name1: 'Obiad', minutes1: 1, budget: 6 }, moved.state)
  assert.equal(reset.state.labelsRequired, undefined)
  assert.equal(resolveTimePlan({ minutes1: 3 }, reset.state).result.left_minutes, 3)
  const repeat = resolveTimePlan({ name2: 'Spacer', minutes2: 5, name3: 'spacer', minutes3: 2 }, reset.state)
  assert.equal(repeat.result.status, 'need_data')
  assert.deepEqual(repeat.state, reset.state)
  assert.throws(() => resolveTimePlan({ labelsRequired: 0 }, moved.state))
})

test('resetting identical labels cannot silently discard a constraint or make a hypothesis real', () => {
  const prior = resolveTimePlan(proposal).state
  for (const omitted of ['reserve', 'required1', 'hypothetical', 'budget', 'minutes2']) {
    const reset = { ...proposal, new_plan: 1, name1: 'ŚNIADANIE', budget: 17 }
    delete reset[omitted]
    const question = resolveTimePlan(reset, prior)
    assert.equal(question.result.status, 'need_data', omitted)
    assert.match(question.result.summary, /warunki.*\?$/)
    assert.equal(Object.isFrozen(question.state), true)
    assert.deepEqual(question.state, prior)
    const revised = resolveTimePlan({ budget: 17 }, question.state)
    assert.deepEqual(revised.result.order, ['śniadanie', 'herbata'])
    assert.equal(revised.result.hypothetical, true)
    assert.equal(revised.result.reserve_minutes, 4)
  }
})

test('reordered labels match obligations by name and an explicit reset can turn off each constraint', () => {
  const prior = resolveTimePlan(proposal).state
  const swapped = {
    new_plan: 1, budget: 17, reserve: 0, hypothetical: 0,
    name1: 'SpacER', minutes1: 12, required1: 0,
    name2: 'Śniadanie', minutes2: 5, name3: 'Herbata', minutes3: 4,
  }
  const question = resolveTimePlan(swapped, prior)
  assert.equal(question.result.status, 'need_data')
  assert.deepEqual(question.state, prior)
  const confirmed = resolveTimePlan({ ...swapped, required2: 0 }, question.state)
  assert.equal(confirmed.result.status, 'ok')
  assert.deepEqual(confirmed.result.order, ['spacer', 'śniadanie'])
  assert.equal(confirmed.result.left_minutes, 0)
  assert.equal(confirmed.result.hypothetical, false)
  assert.equal(confirmed.state.required2, 0)
  assert.equal(confirmed.state.reserve, 0)
})

test('soft preferences alone do not prevent an explicit new plan with the same labels', () => {
  const previous = resolveTimePlan({ ...tasks, budget: 18, priority1: 3, priority2: 1 }).state
  const current = resolveTimePlan({ ...tasks, budget: 19, new_plan: 1 }, previous)
  assert.equal(current.result.status, 'ok')
  assert.equal(current.state.priority1, 1)
  assert.equal(current.state.priority2, 2)
})

test('immutable state does not share mutable references with inputs, other turns or the result', () => {
  const args = { ...proposal }
  const { state, result } = resolveTimePlan(args)
  const snapshot = structuredClone(state)
  assert.ok(Object.isFrozen(state))
  args.name1 = 'Zmiana'
  result.order[0] = 'Zmiana'
  const changed = resolveTimePlan(Object.freeze({ budget: 5 }), state)
  assert.notEqual(changed.state, state)
  assert.equal(changed.result.status, 'impossible')
  assert.deepEqual(state, snapshot)
  assert.equal(resolveTimePlan({ budget: 13 }).result.status, 'need_data')
  assert.deepEqual(resolveTimePlan({}, state).result.order, ['śniadanie', 'spacer'])
})

test('only short Polish labels and bounded integer fields may enter the state', () => {
  for (const name1 of [
    'a', 'a'.repeat(25), 'włącz sieć', 'test-tekst', 'test–tekst', 'Test1', 'A.B', 'a/b', '\nPlan',
    'Plan\n', 'P\u202ELAN', 'z\u200brew', 'STOP', 'aа', 'wyślij', 'x@y', '{}', 0, null,
  ]) assert.throws(() => resolveTimePlan({ ...proposal, name1 }))
  for (const patch of [
    { name2: 'ŚNIADANIE' }, { name4: 'Test' }, { minutes1: 0 }, { minutes3: 1441 },
    { minutes1: 1.5 }, { budget: -1 }, { budget: '30' }, { budget: Infinity }, { reserve: 1441 },
    { required1: true }, { required2: -1 }, { priority3: 4 }, { priority2: 0 },
    { hypothetical: '1' }, { new_plan: 2 }, { mode: 'delete' }, { constructor: 'Test' },
    JSON.parse('{"__proto__":{}}'),
  ]) assert.throws(() => resolveTimePlan({ ...proposal, ...patch }))
  for (const bad of [null, [], 0, 'plan', Object.create({ budget: 1 })]) assert.throws(() => resolveTimePlan(bad))
  assert.throws(() => resolveTimePlan({ budget: 10 }, { ...proposal, name1: 'Błąd!' }))
})

test('priority wins over task count, count resolves equal ranks, then input order breaks ties', () => {
  const preference = { ...tasks, minutes1: 9, minutes2: 5, minutes3: 3, budget: 9 }
  assert.deepEqual(resolveTimePlan(preference).result.order, ['śniadanie'])
  const tied = { ...preference, priority1: 2, priority2: 2, priority3: 2 }
  assert.deepEqual(resolveTimePlan(tied).result.order, ['spacer', 'herbata'])
  assert.deepEqual(resolveTimePlan({ ...tied, minutes1: 5 }).result.order, ['śniadanie', 'herbata'])
})

test('all required sets, priority permutations and time boundaries agree with a separate ranked walk', () => {
  const orders = [[1, 2, 3], [1, 3, 2], [2, 1, 3], [2, 3, 1], [3, 1, 2], [3, 2, 1]]
  for (const ranking of orders) for (let mask = 0; mask < 8; mask++) {
    const config = { ...tasks, reserve: 2 }
    for (const i of ranking) {
      config['priority' + i] = ranking.indexOf(i) + 1
      config['required' + i] = (mask >> (i - 1)) & 1
    }
    for (let budget = 0; budget <= 24; budget++) {
      const { result } = resolveTimePlan({ ...config, budget })
      const chosen = ranking.filter(i => config['required' + i])
      let free = budget - config.reserve
      for (const i of chosen) free -= config['minutes' + i]
      for (const i of ranking) {
        if (chosen.includes(i) || config['minutes' + i] > free) continue
        chosen.push(i)
        free -= config['minutes' + i]
      }
      if (!chosen.length || free < 0) {
        assert.equal(result.status, 'impossible')
      } else {
        assert.equal(result.status, 'ok')
        assert.equal(result.left_minutes, free + config.reserve)
        assert.deepEqual(result.order, chosen.map(i => config['name' + i].toLowerCase()))
      }
    }
  }
})

test('spoken durations include Polish teen and compound endings over the full permitted range', () => {
  for (const [n, phrase] of [
    [0, 'zero minut'], [1, 'jedna minuta'], [2, 'dwie minuty'], [14, 'czternaście minut'],
    [21, 'dwadzieścia jeden minut'], [22, 'dwadzieścia dwie minuty'], [103, 'sto trzy minuty'],
    [1112, 'tysiąc sto dwanaście minut'], [2004, 'dwa tysiące cztery minuty'],
    [5760, 'pięć tysięcy siedemset sześćdziesiąt minut'],
  ]) assert.equal(spokenMinutes(n), phrase)
  for (const n of [-1, 0.5, 5761, null, false, '3']) assert.throws(() => spokenMinutes(n))
  const max = resolveTimePlan({ ...tasks, minutes1: 1440, minutes2: 1440, minutes3: 1440,
    required1: 1, required2: 1, required3: 1, budget: 1440, reserve: 1440 })
  assert.equal(max.result.total_minutes, 4320)
  assert.equal(max.result.shortfall_minutes, 4320)
  assert.ok(max.result.summary.includes(spokenMinutes(5760)))
})
