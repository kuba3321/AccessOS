import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import { journey, journeyReference, scorePlan, verifyQuestions } from '../../benchmark/journey-score.mjs'

test('freeze the five spoken questions independently of review labels and gateway results', () => {
  const file = new URL('../../benchmark/journey-pl.json', import.meta.url)
  const scenes = JSON.parse(readFileSync(file, 'utf8').replace(/^\uFEFF/, ''))
  assert.equal(scenes.length, 1)
  const [scene] = scenes
  assert.equal(scene.id, 'pociag-i-zapas')
  const qs = scene.turns.map(t => t.q)
  assert.equal(qs.length, 5)
  assert.ok(verifyQuestions(qs))
  assert.throws(() => verifyQuestions(qs.toReversed()))
  assert.throws(() => verifyQuestions(qs.with(3, qs[3].replace('jedenaście', 'dziesięć'))))
  assert.deepEqual(scene.turns.map(t => t.required.toSorted()), [['battery', 'network'], [], [], [], ['network']])
  assert.deepEqual(scene.turns.map(t => t.optional.toSorted()), [['power', 'wifi'], [], [], [], ['wifi']])
})

test('a recommended plan, the next feasible alternative and time above the reserve are distinct', () => {
  const { turn2, turn3, turn4 } = journeyReference()
  assert.deepEqual(turn2, { total: 16, left: -1 })
  assert.equal(turn3.budget, 12)
  assert.deepEqual(turn3.best, { order: ['ticket', 'map'], used: 10, left: 5, spare: 2, feasible: true })
  assert.deepEqual(turn3.alternative, { order: ['ticket', 'book'], used: 8, left: 7, spare: 4, feasible: true })
  assert.equal(turn4.budget, 8)
  assert.deepEqual(turn4.best, { order: ['ticket', 'book'], used: 8, left: 3, spare: 0, feasible: true })
  assert.deepEqual(turn4.alternative, { order: ['ticket'], used: 2, left: 9, spare: 6, feasible: true })
  assert.deepEqual(turn4.candidates.find(c => c.order.join() === 'ticket,map'),
    { order: ['ticket', 'map'], used: 10, left: 1, spare: -2, feasible: false })
})

test('numbers are checked against the proposal even when priority, order or feasibility is wrong', () => {
  const second = scorePlan(3, { order: ['ticket', 'book'], used: 8, left: 4 })
  assert.equal(second.actual.feasible, true)
  assert.equal(second.preferred, false)
  assert.deepEqual(second.numbers, { used: true, left: false, spare: null })
  const reverse = scorePlan(4, { order: ['book', 'ticket'], spare: 0 })
  assert.equal(reverse.preferred, true)
  assert.equal(reverse.ticketFirst, false)
  assert.deepEqual(reverse.numbers, { used: null, left: null, spare: true })
  const missed = scorePlan(4, { order: ['map'], used: 8, left: 3 })
  assert.equal(missed.actual.feasible, false)
  assert.equal(missed.preferred, false)
  assert.equal(missed.numbers.used, true)
  assert.equal(missed.numbers.left, true)
})

test('unseen variants exercise a flipped priority, exact fits and an impossible mandatory download', () => {
  const variant = { ...journey, priority: 'book', initial: 13, revised: 19 }
  const { turn3, turn4 } = journeyReference(variant)
  assert.deepEqual(turn3.best.order, ['ticket', 'book'])
  assert.equal(turn3.alternative.spare, 0)
  assert.deepEqual(turn4.best.order, ['ticket', 'book', 'map'])
  assert.equal(turn4.best.spare, 0)
  const tighter = { ...journey, initial: 5, revised: 4 }
  assert.deepEqual(journeyReference(tighter).turn3.best.order, ['ticket'])
  assert.equal(journeyReference(tighter).turn3.alternative, null)
  assert.equal(journeyReference(tighter).turn4.best, null)
  assert.equal(scorePlan(4, { order: [] }, tighter).preferred, null)
  assert.equal(journeyReference({ ...journey, revised: 0 }).turn4.best, null)
})

test('bad units, ambiguous proposals and unsafe arithmetic cannot silently count as correct', () => {
  for (const change of [{ ticket: 0 }, { book: -1 }, { map: '8' }, { reserve: 1.5 },
    { initial: -1 }, { revised: Infinity }, { priority: 'ticket' }, { book: Number.MAX_SAFE_INTEGER }]) {
    assert.throws(() => journeyReference({ ...journey, ...change }))
  }
  for (const proposal of [{}, { order: ['ticket', 'ticket'] }, { order: ['other'] },
    { order: ['ticket'], left: '9' }, { order: [], total: 0 }]) {
    assert.throws(() => scorePlan(3, proposal))
  }
  assert.throws(() => scorePlan(5, { order: ['ticket'] }))
})
