import { readFileSync } from 'node:fs'

// Only derived numbers and fixed labels may leave this module. The questions
// and field names are used in memory for pairing and never enter the output.
const stages = ['firstPcmMs', 'firstToForwardMs', 'forwardMs', 'avdResidualMs', 'avdFirstMs', 'audioMs']
const value = n => Number.isSafeInteger(n) && n >= 0 ? n : null
const minus = (b, a) => b === null || a === null ? null : b - a
const count = (rows, key) => rows.filter(r => r[key]).length

function distribution(values) {
  const sorted = values.filter(Number.isFinite).sort((a, b) => a - b)
  const n = sorted.length, mid = Math.floor(n / 2)
  return { n, min: sorted[0] ?? null, median: n === 0 ? null : (sorted[mid] + sorted[n - 1 - mid]) / 2,
    max: sorted.at(-1) ?? null }
}

function profile(rows) {
  return Object.fromEntries(stages.map(name => [name, distribution(rows.map(r => r[name]))]))
}

function row(entry, i) {
  const turn = i + 1
  const m = entry.metric?.turn === turn ? entry.metric : null
  const v = entry.evidence?.turn === turn ? entry.evidence.verdict : null
  const judged = ['missing', 'extra', 'unavailable', 'matched', 'warnings'].every(key => Array.isArray(v?.[key])) &&
    typeof v.conflict === 'boolean' && [true, false, null].includes(v.fitOK)
  const reads = Array.isArray(m?.reads) ? m.reads.map(r => value(r.ms)) : null
  const readSumMs = reads?.every(n => n !== null) ? reads.reduce((a, b) => a + b, 0) : null
  const played = m?.outcome === 'played'
  const firstPcmMs = value(m?.firstMs)
  const forwardMs = value(m?.forwardMs)
  const avdFirstMs = played ? value(entry.avdFirstMs) : null
  const firstToForwardMs = value(minus(forwardMs, firstPcmMs))
  // This is a signed difference of two durations with slightly different
  // origins. Negative values are diagnostic, not negative playback latency.
  const avdResidualMs = minus(avdFirstMs, forwardMs)
  const completeTiming = played && firstToForwardMs !== null &&
    avdResidualMs !== null && avdResidualMs >= 0
  const covered = completeTiming && judged && !v.conflict && v.fitOK !== false &&
    !v.missing.length && !v.extra.length && !v.unavailable.length &&
    !v.warnings.some(k => ['fit_unassessed', 'no_transcript', 'unknown_read'].includes(k))
  return {
    turn, measured: !!m, played, blocked: m?.outcome === 'evidence', judged, covered,
    missing: judged ? v.missing.length : null, extra: judged ? v.extra.length : null,
    unavailable: judged ? v.unavailable.length : null, conflict: judged ? v.conflict : null,
    matched: judged ? v.matched.length : null, warnings: judged ? v.warnings.length : null,
    responses: value(m?.responses), readCount: reads?.length ?? null, readSumMs,
    firstPcmMs, firstToForwardMs, forwardMs, avdResidualMs, avdFirstMs, audioMs: value(m?.audioMs),
    microUsd: value(m?.microUsd),
  }
}

export function summarizeLatency(report) {
  if (!['online', 'offline'].includes(report?.mode) || !Array.isArray(report.turns)) throw Error('report')
  const turns = report.turns.map(row)
  const played = turns.filter(t => t.played)
  const priced = turns.filter(t => t.microUsd !== null)
  const blocked = turns.filter(t => t.blocked)
  const meter = report.mode === 'online' ? report.meter : null
  const session = value(meter?.qwenMicroUsd)
  const subtotal = priced.length ? priced.reduce((a, b) => a + b.microUsd, 0) : null
  return {
    mode: report.mode, transportCompleted: report.transportCompleted === true,
    coverage: {
      planned: turns.length, measured: count(turns, 'measured'), played: played.length,
      avdTimed: played.filter(t => t.avdFirstMs !== null).length, blocked: count(turns, 'blocked'),
      judged: count(turns, 'judged'), missingTurns: count(turns, 'missing'), extraTurns: count(turns, 'extra'),
      unavailableTurns: count(turns, 'unavailable'), conflicts: count(turns, 'conflict'),
      withMatchedField: count(turns, 'matched'), withWarnings: count(turns, 'warnings'),
      covered: count(turns, 'covered'),
    },
    usage: {
      responses: value(report.meter?.responses), qwenMicroUsd: session, solMicroUsd: value(meter?.solMicroUsd),
      pricedTurns: priced.length, recordedMicroUsd: subtotal, unassignedMicroUsd: minus(session, subtotal),
      blockedMicroUsd: blocked.every(t => t.microUsd !== null) ? blocked.reduce((a, b) => a + b.microUsd, 0) : null,
    },
    played: profile(played), covered: profile(turns.filter(t => t.covered)), turns,
  }
}

// Compare the common prompt prefix in order. Even equal prompts cannot prove
// identical context, recordings or sensor values. Deltas are B minus A.
export function compareLatency(a, b) {
  const before = summarizeLatency(a), after = summarizeLatency(b)
  const pairs = []
  let priorCovered = true
  if (a.mode === b.mode) for (let i = 0; i < Math.min(a.turns.length, b.turns.length); i++) {
    const left = a.turns[i], right = b.turns[i]
    if (typeof left.q !== 'string' || !left.q.trim() || left.q !== right.q || left.review !== right.review) break
    const x = before.turns[i], y = after.turns[i]
    const covered = x.covered && y.covered
    const sharedMatch = covered && left.evidence.verdict.matched.some(k => right.evidence.verdict.matched.includes(k))
    const delta = Object.fromEntries([...stages, 'responses', 'readSumMs', 'microUsd']
      .map(k => [k, minus(y[k], x[k])]))
    pairs.push({ turn: i + 1, covered, priorCovered, sharedMatch, ...delta })
    priorCovered &&= covered
  }
  const covered = pairs.filter(p => p.covered)
  const checked = covered.filter(p => p.priorCovered && p.sharedMatch)
  return { before, after, comparison: {
    sameMode: a.mode === b.mode, commonPrefix: pairs.length, coveredPairs: covered.length,
    sharedMatchWithPriorCoverage: checked.length, coveredDelta: profile(covered), checkedDelta: profile(checked), pairs,
  } }
}

if (import.meta.main) {
  try {
    const paths = process.argv.slice(2)
    if (![1, 2].includes(paths.length)) throw Error()
    const [a, b] = paths.map(p => JSON.parse(readFileSync(p, 'utf8').replace(/^\uFEFF/u, '')))
    console.log(JSON.stringify(paths.length === 2 ? compareLatency(a, b) : summarizeLatency(a), null, 2))
  } catch {
    console.error('Podaj jeden albo dwa poprawne raporty z próby dziennej.')
    process.exitCode = 1
  }
}
