// One input file per configuration, input modality and start condition.
// node benchmark/metrics041.mjs trials.json
// Each array item is one attempt. Milliseconds start at end of PCM or receipt of text.
// firstMs means first audible word of the answer, noticeMs is the separate announcement.
// correct comes from independent verification of audio, field, value and source.
// null means unmeasured. Use costMicroUsd = 0 for local inference.
import { readFileSync } from 'node:fs'
import { strictJson } from '../bridge/json.mjs'

const kinds = ['system','screen','error']
const fields = ['kind','correct','firstMs','endMs','costMicroUsd','noticeMs','critical','question','trial']

function check(ok) { if (!ok) throw Error('Invalid measurement') }
function time(ms) { return ms === null || (Number.isFinite(ms) && ms >= 0 && ms <= Number.MAX_SAFE_INTEGER) }

function validate(rows) {
  check(Array.isArray(rows) && rows.length > 0 && rows.length <= 100000)
  const indexed = rows.some(row => row?.question !== undefined || row?.trial !== undefined)
  const questions = new Map()
  for (const row of rows) {
    check(row && typeof row === 'object' && Object.keys(row).every(key => fields.includes(key)))
    const { kind, correct, firstMs, endMs, noticeMs = null, critical, costMicroUsd, question, trial } = row
    check(kinds.includes(kind) && typeof correct === 'boolean' &&
      (critical === undefined || typeof critical === 'boolean') &&
      (costMicroUsd === null || Number.isSafeInteger(costMicroUsd) && costMicroUsd >= 0))
    check(time(firstMs) && time(endMs) && time(noticeMs))
    if (firstMs !== null && endMs !== null) check(firstMs <= endMs)
    if (noticeMs !== null) check(noticeMs <= (firstMs ?? endMs ?? Infinity))
    if (!indexed) continue
    check(Number.isInteger(question) && question >= 1 && question <= 20 && [1,2,3].includes(trial))
    const entry = questions.get(question) ?? { kind, attempts: new Set(), correct: 0 }
    check(entry.kind === kind && !entry.attempts.has(trial))
    entry.attempts.add(trial)
    if (correct) entry.correct++
    questions.set(question, entry)
  }
  if (!indexed) return null
  const complete = questions.size === 20 && rows.length === 60 &&
    rows.filter(r => r.kind === 'system').length === 24 && rows.filter(r => r.kind === 'screen').length === 18
  const belowTwo = [...questions].filter(([, q]) =>
    q.kind !== 'error' && q.attempts.size === 3 && q.correct < 2).map(([id]) => id).sort((a,b) => a-b)
  return { complete, belowTwo, everyAvailableTwoOfThree: complete ? !belowTwo.length : null }
}

function times(rows, field) {
  const values = rows.map(r => r[field]).filter(Number.isFinite).sort((a,b) => a-b)
  const count = values.length
  const low = values[Math.floor((count - 1) / 2)]
  const high = values[Math.floor(count / 2)]
  return { count, median: count ? low + (high - low) / 2 : null, max: values.at(-1) ?? null,
    p95: count >= 100 ? values[Math.ceil(95 * count / 100) - 1] : null }
}

function outcome(rows) {
  const attempts = rows.length
  const correct = rows.filter(r => r.correct).length
  const knownCostMicroUsd = rows.reduce((sum, r) => sum + (r.costMicroUsd ?? 0), 0)
  check(Number.isSafeInteger(knownCostMicroUsd))
  const unknownCosts = rows.filter(r => r.costMicroUsd === null).length
  const costMicroUsd = unknownCosts || !attempts ? null : knownCostMicroUsd
  return { attempts, correct, errors: attempts - correct, accuracy: attempts ? correct / attempts : null,
    critical: rows.filter(r => r.critical).length, uncheckedCritical: rows.filter(r => r.critical === undefined).length,
    knownCostMicroUsd, unknownCosts, costMicroUsd,
    costPerCorrectMicroUsd: correct && costMicroUsd !== null ? costMicroUsd / correct : null }
}

function performanceByKind(rows, limitMs) {
  const successes = rows.filter(r => r.correct)
  const onTime = limitMs === null ? null : successes.filter(r => r.firstMs !== null && r.firstMs <= limitMs).length
  return { ...outcome(rows), limitMs, onTime, onTimeShare: rows.length && onTime !== null ? onTime / rows.length : null,
    firstMs: times(successes, 'firstMs'), noticeMs: times(rows, 'noticeMs'), endMs: times(rows, 'endMs') }
}

export function metrics041(rows) {
  const questions = validate(rows)
  return {
    all: outcome(rows),
    available: outcome(rows.filter(r => r.kind !== 'error')),
    system: performanceByKind(rows.filter(r => r.kind === 'system'), 4000),
    screen: performanceByKind(rows.filter(r => r.kind === 'screen'), 12000),
    error: performanceByKind(rows.filter(r => r.kind === 'error'), null),
    questions
  }
}

if (import.meta.main) {
  try {
    check(process.argv.length === 3)
    const input = readFileSync(process.argv[2])
    const rows = strictJson(new TextDecoder('utf-8', { fatal: true }).decode(input))
    console.log(JSON.stringify(metrics041(rows), null, 2))
  } catch {
    console.error('Nie można odczytać pomiarów. Podaj plik JSON z próbami jednej konfiguracji.')
    process.exitCode = 1
  }
}
