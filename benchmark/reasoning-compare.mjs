// Offline comparison harness. No provider, network, environment or device access.
import { createHash, randomUUID } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { journeyReference, verifyQuestions } from './journey-score.mjs'

const check = ok => { if (!ok) throw new TypeError('Nieprawidłowe dane porównania') }
const digest = data => createHash('sha256').update(data).digest('hex')
const paths = {
  'qwen-voice': ['voice'],
  'solver-text': ['solve'],
  'voice-solver': ['brief', 'solve', 'read'],
}
const variants = Object.keys(paths)
const challengeHash = '822d9aba3324b0318ce06770799ecf2bd838bade93c0a7158ee7c593ea2adb94'

// Each trial is independent. Replay only user utterances 2..n, without
// assistant answers, future turns, device readings or scoring instructions.
export function planningCases() {
  const result = []
  for (const [name, file, id] of [
    ['journey', 'journey-pl.json', 'pociag-i-zapas'],
    ['challenge-1', 'challenge-pl.json', 'kopia-przed-odlaczeniem'],
  ]) {
    const bank = JSON.parse(readFileSync(new URL(file, import.meta.url), 'utf8').replace(/^\uFEFF/u, ''))
    const selected = bank.filter(scene => scene.id === id)
    check(selected.length === 1)
    const { turns } = selected[0]
    const questions = turns.map(t => t.q)
    if (name === 'journey') verifyQuestions(questions)
    else check(digest(JSON.stringify(questions)) === challengeHash)
    for (const n of [2, 3, 4]) {
      check(turns[n - 1].required.length === 0 && turns[n - 1].optional.length === 0)
      const input = Object.freeze(questions.slice(1, n))
      result.push(Object.freeze({ id: name + '/' + n, input, sha256: digest(JSON.stringify(input)) }))
    }
  }
  return Object.freeze(result)
}

function frozenClips(cases, clips) {
  check(clips instanceof Map)
  const bank = new Map(), hashes = new Set()
  for (const { input } of cases) {
    const q = input.at(-1), original = clips.get(q)
    check(original instanceof Uint8Array && original.length > 0)
    const bytes = Uint8Array.from(original)
    const sha256 = digest(bytes)
    check(!hashes.has(sha256))
    hashes.add(sha256)
    bank.set(q, { bytes, sha256 })
  }
  return bank
}

function request(stage, input, bank, last) {
  if (stage === 'voice' || stage === 'brief') return { clips: input.map(q => bank.get(q).bytes.slice()) }
  if (stage === 'solve') return { text: last ?? input.join('\n'), history: [] }
  // The result is untrusted data for playback only. Never parse it as a new request.
  return { text: last }
}

const amount = n => Number.isSafeInteger(n) && n >= 0
const valid = (text, max) => typeof text === 'string' && text.length <= max && text.trim() &&
  text.isWellFormed() && !/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f-\x9f\u202a-\u202e\u2066-\u2069]/u.test(text)

async function attempt(adapter, input, external, timeoutMs) {
  const deadline = new AbortController()
  const signal = external ? AbortSignal.any([external, deadline.signal]) : deadline.signal
  const timer = setTimeout(() => deadline.abort(), timeoutMs)
  let stop
  const aborted = new Promise(resolve => {
    stop = () => resolve({ failure: external?.aborted ? 'aborted' : 'timeout' })
    signal.addEventListener('abort', stop, { once: true })
  })
  try {
    if (signal.aborted) return { failure: 'aborted' }
    const work = Promise.resolve(adapter(input, signal)).then(result => ({ result }))
    return await Promise.race([aborted, work])
  } catch {
    return { failure: 'adapter' }
  } finally {
    clearTimeout(timer)
    signal.removeEventListener('abort', stop)
  }
}

// Callers explicitly supply four independent offline adapters and prerecorded
// input handles. Text remains in a separate in-memory map for blind review.
export async function compareReasoning({ clips, adapters, signal, timeoutMs = 30000, rotation = 0 }) {
  const cases = planningCases()
  const bank = frozenClips(cases, clips)
  check(adapters && ['voice', 'brief', 'solve', 'read'].every(k => typeof adapters[k] === 'function'))
  check(amount(timeoutMs) && timeoutMs > 0 && timeoutMs <= 180000 && amount(rotation) && rotation < 3)
  const samples = new Map(), trials = []
  let knownMicroUsd = 0
  const finish = stopped => ({
    trials, samples, stopped, knownMicroUsd,
    microUsd: trials.some(t => t.steps.some(s => s.microUsd == null)) ? null : knownMicroUsd,
  })
  for (const [i, item] of cases.entries()) {
    for (let j = 0; j < variants.length; j++) {
      if (signal?.aborted) return finish('aborted')
      const variant = variants[(i + j + rotation) % variants.length]
      const trial = {
        id: item.id, variant, sha256: item.sha256, steps: [],
        audioSha256: variant === 'solver-text' ? [] : item.input.map(q => bank.get(q).sha256),
      }
      trials.push(trial)
      let last
      for (const stage of paths[variant]) {
        if (signal?.aborted) return finish('aborted')
        const args = request(stage, item.input, bank, last)
        const start = performance.now()
        const { result, failure } = await attempt(adapters[stage], args, signal, timeoutMs)
        const step = { stage, adapterMs: Math.round(performance.now() - start), microUsd: null }
        trial.steps.push(step)
        if (failure) return finish(failure)
        if (!amount(result?.microUsd) || !amount(knownMicroUsd + result.microUsd)) return finish('unpriced')
        step.microUsd = result.microUsd
        knownMicroUsd += step.microUsd
        if (!valid(result.text, stage === 'brief' ? 600 : 1200)) return finish('invalid')
        if (stage === 'voice' || stage === 'read') {
          step.played = typeof result.played === 'boolean' ? result.played : null
          step.firstSoundMs = step.played && amount(result.firstSoundMs) ? result.firstSoundMs : null
        }
        last = result.text
        step.sample = randomUUID()
        samples.set(step.sample, last)
        if (step.played === false) return finish('playback')
      }
    }
  }
  return finish(null)
}

// Human annotations only. These reference fields never enter request().
function reference(id) {
  check(/^(?:journey|challenge-1)\/[234]$/u.test(id))
  const n = Number(id.at(-1))
  const train = id.startsWith('journey/')
  const conditions = train
    ? { hypothesis: 'internet', serial: true, ticket: 2, map: 8, book: 6, minutes: n === 4 ? 11 : 15 }
    : { hypothesis: 'charging', serial: true, test: 5, copy: 7, cleanup: 8 }
  if (n === 2) return {
    conditions: { ...conditions, goal: 'sum' },
    answer: { total: train ? journeyReference().turn2.total : 20 },
    optional: train ? { over: 1 } : {},
  }
  if (train) {
    const best = journeyReference()['turn' + n].best
    return {
      conditions: { ...conditions, mandatory: 'ticket', priority: 'map', reserve: 3,
        goal: n === 3 ? 'order-left' : 'order-why' },
      answer: { order: best.order, ...(n === 3 ? { left: best.left } : { explained: true }) },
      optional: { used: best.used, left: best.left, spare: best.spare },
    }
  }
  Object.assign(conditions, { mandatory: 'copy', first: 'copy', priority: 'cleanup' })
  if (n === 3) return {
    conditions: { ...conditions, minutes: 18, reserve: 3, goal: 'order-left' },
    answer: { order: ['copy', 'cleanup'], left: 3 }, optional: { used: 15, spare: 0 },
  }
  return {
    conditions: { ...conditions, minutes: 11, reserve: 6, started: false, goal: 'test-alone-shortfall' },
    answer: { feasible: false, shortfall: 2 }, optional: { budget: 5, minimum: 7 },
  }
}

function assess(observed, required, optional = {}) {
  if (observed == null) return null
  check(typeof observed === 'object' && !Array.isArray(observed))
  const target = { ...optional, ...required }
  const missing = Object.keys(required).filter(k => !Object.hasOwn(observed, k))
  const changed = [], added = []
  for (const [key, value] of Object.entries(observed)) {
    if (!Object.hasOwn(target, key)) {
      added.push(key)
      continue
    }
    const expected = target[key]
    const same = Array.isArray(expected)
      ? Array.isArray(value) && value.length === expected.length && expected.every((v, i) => value[i] === v)
      : value === expected
    if (!same) changed.push(key)
  }
  return { missing, changed, added, exact: !missing.length && !changed.length && !added.length }
}

// A lucky final answer does not repair an incomplete delegation. A solver's
// correct text does not establish that the same answer was actually heard.
export function gradeReasoning(id, { brief, solution, transcript, heard }) {
  const { conditions, answer, optional } = reference(id)
  return {
    brief: assess(brief, conditions),
    solution: assess(solution, answer, optional),
    transcript: assess(transcript, answer, optional),
    heard: assess(heard, answer, optional),
  }
}

if (import.meta.main) {
  if (process.argv.length > 3 || (process.argv[2] ?? 'plan') !== 'plan') {
    console.error('Dostępny jest wyłącznie lokalny plan porównania.')
    process.exitCode = 1
  } else {
    const cases = planningCases().map(({ id, sha256 }) => ({ id, sha256 }))
    console.log(JSON.stringify({ cases, variants, trials: cases.length * variants.length, requests: 0 }, null, 2))
  }
}
