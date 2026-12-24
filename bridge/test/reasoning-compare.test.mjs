import { test } from 'node:test'
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import { compareReasoning, gradeReasoning, planningCases } from '../../benchmark/reasoning-compare.mjs'
import { createSolJobs } from '../sol-job.mjs'

// Inert test identifiers, not microphone data or generated audio.
const fixtures = () => new Map(planningCases().map(({ input }, i) => [input.at(-1), Uint8Array.of(i + 1)]))
const reply = (text, microUsd = 0) => ({ text, microUsd })
const defaults = () => ({
  voice: () => reply('Odpowiedź głosowa'),
  brief: () => reply('Opis zadania'),
  solve: () => reply('Rozwiązanie'),
  read: ({ text }) => reply(text),
})

test('CLI is a local plan only, never a provider launcher', () => {
  const file = fileURLToPath(new URL('../../benchmark/reasoning-compare.mjs', import.meta.url))
  const launch = option => spawnSync(process.execPath, [file, option], { encoding: 'utf8', env: {} })
  const summary = launch('plan')
  assert.equal(summary.status, 0)
  const plan = JSON.parse(summary.stdout)
  assert.equal(plan.requests, 0)
  assert.equal(plan.trials, 18)
  assert.deepEqual(plan.cases.map(item => item.id),
    ['journey/2', 'journey/3', 'journey/4', 'challenge-1/2', 'challenge-1/3', 'challenge-1/4'])
  assert.equal(launch('live').status, 1)
})

test('frozen planning-only prefixes start at turn two with no future facts or review data', () => {
  const cases = planningCases()
  assert.ok(Object.isFrozen(cases))
  for (const [i, row] of cases.entries()) {
    assert.ok(Object.isFrozen(row) && Object.isFrozen(row.input))
    assert.deepEqual(Object.keys(row).sort(), ['id', 'input', 'sha256'])
    assert.equal(row.input.length, 1 + i % 3)
    if (i % 3) assert.deepEqual(row.input.slice(0, -1), cases[i - 1].input)
    assert.match(row.input[0], /^Załóżmy,/u)
    assert.ok(row.input.join('\n').length <= 600)
    assert.equal(row.input.some(t => t.includes('jedenaście')), i % 3 === 2)
    assert.equal(row.input.some(t => t.includes('Sprawdź')), false)
  }
  assert.equal(cases[2].sha256, 'cbdbbfdee8270f49e093661fff39a6d93efe8d3978f011cd23608542777d3cfa')
  assert.equal(cases[5].sha256, '72e8e0c8720020a40eed8532162233712a7ce3e39915ce9191a136d2b4af4b57')
})

test('the two voice paths get independent copies of identical bytes, clean solver gets only text', async () => {
  const voice = [], briefs = [], solves = [], spoken = []
  const capture = log => args => {
    log.push({ keys: Object.keys(args), ids: args.clips.map(bytes => bytes[0]) })
    args.clips[0].fill(0)
    return reply(log === voice ? 'Głos bez delegowania' : 'Skrócony opis', 2)
  }
  const clips = fixtures()
  const result = await compareReasoning({ clips, adapters: {
    voice: capture(voice), brief: capture(briefs),
    solve(args) { solves.push(args); return reply('Wynik do odczytu', 3) },
    read(args) { spoken.push(args); return { ...reply('Odczyt', 1), played: true, firstSoundMs: 551 } },
  } })
  assert.equal(result.stopped, null)
  assert.equal(result.microUsd, 6 * (2 + 3 + 2 + 3 + 1))
  assert.equal(result.samples.size, 30)
  assert.equal(result.trials.length, 18)
  assert.deepEqual(voice, briefs)
  assert.deepEqual(voice, [[1], [1, 2], [1, 2, 3], [4], [4, 5], [4, 5, 6]].map(ids => ({ keys: ['clips'], ids })))
  assert.equal(clips.values().next().value[0], 1)
  assert.deepEqual(spoken, Array.from({ length: 6 }, () => ({ text: 'Wynik do odczytu' })))
  assert.deepEqual(solves.filter(x => x.text === 'Skrócony opis'),
    Array.from({ length: 6 }, () => ({ text: 'Skrócony opis', history: [] })))
  assert.deepEqual(solves.filter(x => x.text !== 'Skrócony opis'),
    planningCases().map(row => ({ text: row.input.join('\n'), history: [] })))
  assert.doesNotMatch(JSON.stringify(result), /Odczyt|Skrócony opis|Wynik do odczytu|Załóżmy/u)
  for (const item of planningCases()) {
    const group = result.trials.filter(trial => trial.id === item.id)
    const [a, b, c] = ['qwen-voice', 'solver-text', 'voice-solver'].map(v => group.find(t => t.variant === v))
    assert.deepEqual(a.audioSha256, c.audioSha256)
    assert.deepEqual(b.audioSha256, [])
    assert.ok(group.every(t => t.sha256 === item.sha256))
    assert.equal(a.steps[0].played, null)
    assert.equal(a.steps[0].firstSoundMs, null)
    assert.ok(!Object.hasOwn(b.steps[0], 'played'))
    assert.equal(c.steps.at(-1).firstSoundMs, 551)
    assert.equal(result.samples.get(c.steps[0].sample), 'Skrócony opis')
  }
  assert.deepEqual([0, 3, 6].map(i => result.trials[i].variant), ['qwen-voice', 'solver-text', 'voice-solver'])
})

test('solver requests fit the existing Sol job interface with a local stand-in and no tools', async () => {
  const calls = []
  const adapters = defaults()
  adapters.solve = request => new Promise(resolve => {
    const jobs = createSolJobs({
      provider: { mode: 'openai', run(input) {
        calls.push(input)
        return { ...reply('Odpowiedź atrapy', 1), inputTokens: 10, outputTokens: 2 }
      } },
      emit(event) { jobs.close(); resolve(event) },
    })
    assert.ok(jobs.start(request))
  })
  const result = await compareReasoning({ clips: fixtures(), adapters })
  assert.equal(result.stopped, null)
  assert.equal(calls.length, 12)
  assert.ok(calls.every(c => c.history.length === 0 && c.tools.length === 0))
})

test('grading distinguishes omitted constraints, stale updates, solver error and inaccurate readback', () => {
  const brief = { hypothesis: 'charging', serial: true, test: 5, copy: 7, cleanup: 8, minutes: 11,
    reserve: 6, mandatory: 'copy', first: 'copy', priority: 'cleanup', started: false, goal: 'test-alone-shortfall' }
  const good = { feasible: false, shortfall: 2, minimum: 7, budget: 5 }
  const complete = gradeReasoning('challenge-1/4', { brief, solution: good, transcript: good })
  assert.equal(complete.brief.exact, true)
  assert.equal(complete.solution.exact, true)
  assert.equal(complete.transcript.exact, true)
  assert.equal(complete.heard, null)
  const { mandatory, ...rest } = brief
  const mixed = gradeReasoning('challenge-1/4', {
    brief: { ...rest, minutes: 18, reserve: 3, bonus: 2 },
    solution: good, transcript: good, heard: { ...good, feasible: true },
  })
  assert.deepEqual(mixed.brief.missing, ['mandatory'])
  assert.deepEqual(mixed.brief.changed.sort(), ['minutes', 'reserve'])
  assert.deepEqual(mixed.brief.added, ['bonus'])
  assert.equal(mixed.solution.exact, true)
  assert.deepEqual(mixed.heard.changed, ['feasible'])
  const inaccurate = gradeReasoning('challenge-1/4', { brief, solution: {}, heard: good })
  assert.equal(inaccurate.brief.exact, true)
  assert.deepEqual(inaccurate.solution.missing, ['feasible', 'shortfall'])
  assert.equal(inaccurate.heard.exact, true)
})

test('all six references stay independent of delivery and unreported optional quantities', () => {
  for (const [id, solution] of [
    ['journey/2', { total: 16 }], ['journey/3', { order: ['ticket', 'map'], left: 5 }],
    ['journey/4', { order: ['ticket', 'book'], explained: true }],
    ['challenge-1/2', { total: 20 }], ['challenge-1/3', { order: ['copy', 'cleanup'], left: 3 }],
    ['challenge-1/4', { feasible: false, shortfall: 2 }],
  ]) {
    const marks = gradeReasoning(id, { solution })
    assert.equal(marks.solution.exact, true, id)
    assert.equal(marks.brief, null)
    assert.equal(marks.heard, null)
  }
  const altered = gradeReasoning('journey/4', { solution: { order: ['ticket', 'map'], explained: true, left: 1 } })
  assert.deepEqual(altered.solution.changed, ['order', 'left'])
  assert.throws(() => gradeReasoning('journey/5', {}))
})

test('preflight rejects incomplete input and duplicated clips before invoking any adapter', async () => {
  let count = 0
  const adapters = { ...defaults(), voice() { count++ } }
  const missing = fixtures(), duplicated = fixtures()
  const keys = [...missing.keys()]
  missing.delete(keys.at(-1))
  duplicated.set(keys.at(-1), duplicated.get(keys[0]))
  for (const clips of [missing, duplicated]) await assert.rejects(compareReasoning({ clips, adapters }))
  await assert.rejects(compareReasoning({ clips: fixtures(), adapters: { ...adapters, read: null } }))
  assert.equal(count, 0)
})

test('failure, interruption, unknown accounting and late returns stop the sequence without a retry', async () => {
  for (const [expected, brief] of [
    ['adapter', () => { throw Error('synthetic private detail') }],
    ['unpriced', () => ({ text: 'Opis bez rozliczenia' })],
    ['invalid', () => reply('x'.repeat(601), 4)],
    ['timeout', () => new Promise(() => {})],
  ]) {
    let solved = 0
    const result = await compareReasoning({ clips: fixtures(), rotation: 2, timeoutMs: 15,
      adapters: { ...defaults(), brief, solve() { solved++ } } })
    assert.equal(result.stopped, expected)
    assert.equal(result.trials.length, 1)
    assert.equal(result.microUsd, expected === 'invalid' ? 4 : null)
    assert.equal(solved, 0)
    assert.doesNotMatch(JSON.stringify(result), /synthetic private detail/)
  }
  const controller = new AbortController()
  let resume
  const pending = compareReasoning({ clips: fixtures(), signal: controller.signal, rotation: 2,
    adapters: { ...defaults(), brief: () => new Promise(resolve => { resume = resolve }) } })
  controller.abort()
  const stopped = await pending
  resume(reply('Za późno'))
  await Promise.resolve()
  assert.equal(stopped.stopped, 'aborted')
  assert.equal(stopped.samples.size, 0)
  const failed = await compareReasoning({ clips: fixtures(), adapters: {
    ...defaults(), voice: () => ({ ...reply('Brak odtworzenia', 7), played: false, firstSoundMs: 10 }),
  } })
  assert.equal(failed.stopped, 'playback')
  assert.equal(failed.microUsd, 7)
  assert.equal(failed.trials[0].steps[0].firstSoundMs, null)
})
