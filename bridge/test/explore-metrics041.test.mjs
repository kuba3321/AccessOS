import test from 'node:test'
import assert from 'node:assert/strict'

import { metrics041 } from '../../benchmark/metrics041.mjs'
const row = (changes = {}) => ({
  kind: 'system', correct: true, firstMs: 2000, endMs: 5000, costMicroUsd: 0, ...changes
})

test('offline measurements are available as a function', () => {
  assert.equal(typeof metrics041, 'function')
})

test('early notices and fast wrong answers do not inflate useful answer speed', () => {
  const report = metrics041([
    row({ noticeMs: 230, firstMs: 4000, costMicroUsd: 3 }),
    row({ firstMs: 4002, costMicroUsd: 4 }),
    row({ firstMs: 120, correct: false, critical: true, costMicroUsd: 2 }),
    row({ firstMs: null, endMs: null, correct: false, costMicroUsd: 1 }),
    row({ kind: 'screen', firstMs: 12000, endMs: 13000 }),
    row({ kind: 'error', firstMs: 1200 })
  ])
  assert.equal(report.all.attempts, 6)
  assert.equal(report.all.critical, 1)
  assert.equal(report.available.attempts, 5)
  assert.equal(report.available.correct, 3)
  assert.equal(report.available.accuracy, 0.6)
  assert.equal(report.available.costMicroUsd, 10)
  assert.equal(report.available.costPerCorrectMicroUsd, 10/3)
  assert.equal(report.system.errors, 2)
  assert.equal(report.system.onTime, 1)
  assert.equal(report.system.onTimeShare, 0.25)
  assert.deepEqual(report.system.firstMs, {count:2, median:4001, max:4002, p95:null})
  assert.equal(report.system.noticeMs.median, 230)
  assert.equal(report.system.endMs.max, 5000)
  assert.equal(report.screen.onTimeShare, 1)
  assert.equal(report.error.onTimeShare, null)
  assert.equal(report.error.correct, 1)
})

test('unknown bills and missing audio markers are not free or instantaneous', () => {
  const report = metrics041([
    row({ costMicroUsd: 7, correct: false }),
    row({ costMicroUsd: null, firstMs: null, endMs: null, correct: false })
  ])
  assert.equal(report.system.knownCostMicroUsd, 7)
  assert.equal(report.system.unknownCosts, 1)
  assert.equal(report.system.costMicroUsd, null)
  assert.equal(report.system.costPerCorrectMicroUsd, null)
  assert.deepEqual(report.system.firstMs, { count:0, median:null, max:null, p95:null })
  assert.equal(report.screen.accuracy, null)
  assert.equal(report.system.onTimeShare, 0)
  assert.equal(report.questions, null)
})

test('P95 needs 100 observations per metric and kind, using nearest rank', () => {
  const rows = Array.from({ length: 100 }, (_, i) => row({ firstMs:i+1, noticeMs:i ? i : null }))
  rows.push(row({ kind:'screen', firstMs:1000 }))
  const report = metrics041(rows)
  assert.equal(report.system.firstMs.median, 50.5)
  assert.equal(report.system.firstMs.p95, 95)
  assert.equal(report.system.noticeMs.p95, null)
  assert.equal(report.screen.firstMs.p95, null)
})

test('a high aggregate score cannot hide a consistently failed question or a missing trial', () => {
  const rows = Array.from({ length:60 }, (_, i) => row({
    question: Math.floor(i/3)+1, trial: i%3+1, kind:i<24 ? 'system' : i<42 ? 'screen' : 'error', correct:i>=2
  }))
  const report = metrics041(rows)
  assert.equal(report.available.correct, 40)
  assert.equal(report.questions.complete, true)
  assert.equal(report.questions.everyAvailableTwoOfThree, false)
  assert.deepEqual(report.questions.belowTwo, [1])
  rows[0].correct = true
  assert.equal(metrics041(rows).questions.everyAvailableTwoOfThree, true)
  assert.equal(metrics041(rows.slice(1)).questions.complete, false)
  assert.equal(metrics041(rows.slice(1)).questions.everyAvailableTwoOfThree, null)
  assert.throws(() => metrics041([...rows, rows[0]]))
  assert.throws(() => metrics041([rows[0],{...rows[1],kind:'error'}]))
})

test('reject invalid measurements and content without echoing details', () => {
  for (const changes of [
    { correct:'true' }, { firstMs: -1 }, { firstMs: Infinity }, { firstMs: 5001 },
    { noticeMs: 3000 }, { endMs: NaN }, { costMicroUsd: -2 }, { costMicroUsd: 2.5 },
    { critical: 0 }, { kind: 'sekret' }, { goal: 'sekret' }, { trial: 1 }, { question: 1 },
  ]) assert.throws(() => metrics041([row(changes)]), error => !String(error).includes('sekret'))
  assert.throws(() => metrics041([row({ costMicroUsd: Number.MAX_SAFE_INTEGER }),row({costMicroUsd:1})]))
  assert.throws(() => metrics041([]))
})
