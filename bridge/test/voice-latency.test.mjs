import test from 'node:test'
import assert from 'node:assert/strict'
import { compareLatency, summarizeLatency } from '../../benchmark/voice-latency.mjs'

// All timings and costs here are synthetic. No AVD, saved sessions or service.
function sample(count = 1) {
  const turns = Array.from({ length: count }, (_, i) => ({
    q: 'Pytanie testowe ' + i,
    review: 'Tylko dane testowe',
    metric: { turn: i + 1, outcome: 'played', firstMs: 400, forwardMs: 1300,
      audioMs: 4800, responses: 2, reads: [{ ms: 3 }, { ms: 4 }], microUsd: 55 },
    evidence: { turn: i + 1, verdict: { conflict: false, fitOK: null, matched: ['clock.time'],
      warnings: [], missing: [], extra: [], unavailable: [] } },
    avdFirstMs: 1500,
  }))
  return { mode: 'online', transportCompleted: true, turns,
    meter: { responses: 2 * count, qwenMicroUsd: 55 * count, solMicroUsd: 0 } }
}

test('latency stages telescope per turn and sensor times stay inside the first stage', () => {
  const report = sample(2)
  report.turns[1].avdFirstMs = 1511
  const r = summarizeLatency(report)
  assert.deepEqual(r.played.avdFirstMs, { n: 2, min: 1500, median: 1505.5, max: 1511 })
  assert.deepEqual([r.turns[0].firstPcmMs, r.turns[0].firstToForwardMs, r.turns[0].avdResidualMs,
    r.turns[0].readSumMs], [400, 900, 200, 7])
  for (const t of r.turns) assert.equal(t.firstPcmMs + t.firstToForwardMs + t.avdResidualMs, t.avdFirstMs)
  assert.equal(r.coverage.covered, 2)
})

test('a veto is priced but never becomes first sound, even with a capture or stray AVD time', () => {
  const report = sample(3)
  report.transportCompleted = false
  report.meter.qwenMicroUsd = 128
  report.turns[1].metric.outcome = 'evidence'
  delete report.turns[1].metric.forwardMs
  report.turns[1].evidence.verdict.conflict = true
  report.turns[1].capture = { seconds: 4, peakDbfs: -80 }
  report.turns[2].metric = null
  report.turns[2].evidence = null
  const r = summarizeLatency(report)
  assert.equal(r.transportCompleted, false)
  assert.deepEqual([r.coverage.planned, r.coverage.measured, r.coverage.played, r.coverage.blocked], [3, 2, 1, 1])
  assert.deepEqual([r.coverage.avdTimed, r.coverage.conflicts, r.coverage.judged], [1, 1, 2])
  assert.equal(r.turns[1].avdFirstMs, null)
  assert.equal(r.played.firstPcmMs.n, 1)
  assert.deepEqual([r.usage.qwenMicroUsd, r.usage.recordedMicroUsd, r.usage.unassignedMicroUsd,
    r.usage.blockedMicroUsd], [128, 110, 18, 55])
  delete report.turns[1].metric.microUsd
  assert.equal(summarizeLatency(report).usage.blockedMicroUsd, null)
})

test('missing or inconsistent timestamps never become instant answers or comparable samples', () => {
  const report = sample(5)
  delete report.turns[0].avdFirstMs
  report.turns[1].metric.forwardMs = 350
  report.turns[2].avdFirstMs = 1200
  report.turns[3].metric.turn = 8
  report.turns[4].evidence.turn = 9
  report.meter = null
  const r = summarizeLatency(report)
  assert.equal(r.turns[0].avdResidualMs, null)
  assert.equal(r.turns[1].firstToForwardMs, null)
  assert.equal(r.turns[2].avdResidualMs, -100)
  assert.equal(r.turns[3].measured, false)
  assert.equal(r.turns[4].judged, false)
  assert.deepEqual(r.covered.avdFirstMs, { n: 0, min: null, median: null, max: null })
  assert.equal(r.usage.qwenMicroUsd, null)
})

test('faster answers with missing, extra, unavailable, conflicting or unassessed required data are separated', () => {
  for (const patch of [{ missing: ['storage'] }, { extra: ['wifi'] }, { unavailable: ['clock'] },
    { conflict: true }, { fitOK: false }, { warnings: ['fit_unassessed'] }]) {
    const a = sample(2), b = sample(2)
    Object.assign(b.turns[0].evidence.verdict, patch)
    b.turns[0].avdFirstMs = 1400
    const { comparison: c } = compareLatency(a, b)
    assert.equal(c.pairs[0].avdFirstMs, -100)
    assert.equal(c.pairs[0].covered, false)
    assert.equal(c.pairs[1].priorCovered, false)
    assert.equal(c.coveredPairs, 1)
    assert.equal(c.sharedMatchWithPriorCoverage, 0)
    assert.equal(c.coveredDelta.avdFirstMs.median, 0)
  }
})

test('paired deltas are computed before taking medians and stop at diverging histories', () => {
  const a = sample(5), b = sample(5)
  a.turns[1].avdFirstMs = 2000
  a.turns[2].avdFirstMs = 3000
  b.turns[0].avdFirstMs = 2900
  b.turns[1].avdFirstMs = 1950
  b.turns[2].avdFirstMs = 2900
  b.turns[2].evidence.verdict.matched = []
  b.turns[3].q = 'Inna rozmowa'
  const { comparison: c } = compareLatency(a, b)
  assert.equal(c.commonPrefix, 3)
  assert.deepEqual(c.pairs.map(t => t.avdFirstMs), [1400, -50, -100])
  assert.equal(c.coveredDelta.avdFirstMs.median, -50)
  assert.equal(c.sharedMatchWithPriorCoverage, 2)
  assert.equal(c.checkedDelta.avdFirstMs.median, 675)
  b.mode = 'offline'
  const mixed = compareLatency(a, b)
  assert.equal(mixed.comparison.commonPrefix, 0)
  assert.equal(mixed.after.usage.qwenMicroUsd, null)
})

test('no text, names, arbitrary fields, raw states or sensed values are copied into comparisons', () => {
  const marker = 'DANE_WYLACZNIE_TESTOWE'
  const report = sample()
  const t = report.turns[0]
  t.q = t.review = t.metric.reads[0].name = t.metric.unexpected = marker
  t.evidence.verdict.matched = [marker]
  t.evidence.facts = { [marker]: 123456789 }
  const before = structuredClone(report)
  assert.doesNotMatch(JSON.stringify(compareLatency(report, report)), /DANE_WYLACZNIE_TESTOWE|123456789/)
  assert.deepEqual(report, before)
  assert.throws(() => summarizeLatency({ mode: marker, turns: [] }), /^Error: report$/u)
})
