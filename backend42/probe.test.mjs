import { test } from 'node:test'
import assert from 'node:assert/strict'
import { run } from './probe.mjs'

const options = () => ({
  env: { QWEN_SCOPE: 'international', QWEN_API_KEY: 'fixture' },
  mark: () => { throw Error('Must not mark without approval') },
  generate: () => { throw Error('Must not generate without approval') },
  emit: () => {}
})

test('plan is offline, rejects unknown flags, missing configuration or a previous attempt', async () => {
  const d = options()
  const plan = []
  assert.equal(await run([], { ...d, env: {}, emit: x => plan.push(x) }), true)
  assert.equal(plan.length, 10)
  assert.equal(new Set(plan.map(s => s.text)).size, 10)
  for (const flags of [['--approved','--approved'], ['--approve'], ['--approved']]) {
    assert.equal(await run(flags, d), false)
  }
  let marked = false
  assert.equal(await run(['--approved'], { ...d, env: {}, mark: () => { marked = true } }), false)
  assert.equal(marked, false)
})

test('mark first, never retry, stop on service error, mismatch, missing usage or cost threshold', async () => {
  for (const scenario of ['error','missing','budget','mismatch']) {
    let calls = 0, marks = 0
    const reports = []
    const ok = await run(['--approved'], {
      ...options(), emit: x => reports.push(x), mark: () => { marks++ },
      generate: async function* ({ onUsage }) {
        calls++
        if (scenario === 'error') throw Error('private')
        if (scenario !== 'missing') onUsage({ input: 20, output: 4, usd: scenario === 'budget' ? 0.01 : 0.00001 })
        yield { type: 'read', field: scenario === 'mismatch' ? 'model' : 'battery' }
      }
    })
    assert.equal(ok, false)
    assert.equal(calls, 1)
    assert.equal(marks, 1)
    assert.equal(reports.at(-1).status, scenario)
    assert.doesNotMatch(JSON.stringify(reports), /fixture|private/)
  }
})

async function evaluateLast(...answers) {
  const script = [
    ...['battery', 'charging', 'storage', 'date', 'time', 'model', 'android'].map(field => [{ type:'read', field }]),
    [{ type:'voice', id:'ola' }], [{ type:'refuse' }], answers.map(text => ({ type:'say', text }))
  ]
  const rows = []
  let marks = 0, calls = 0
  const ok = await run(['--approved'], {
    ...options(), mark: () => { marks++ }, emit: row => rows.push(row),
    generate: async function* ({ onUsage }) {
      onUsage({ input: 20, output: 4, usd: 0.00001 })
      yield* script[calls++]
    }
  })
  assert.equal(marks, 1)
  assert.equal(calls, 10)
  assert.equal(rows.length, 10)
  assert.equal(rows[9].n, 10)
  return { ok, last: rows[9] }
}

test('last score accepts an exact Polish or numeric result with optional final punctuation', async () => {
  for (const text of ['12', 'dwanaście', 'Dwanaście', '12.', '12!', 'Dwanaście.', 'dwanaście!', 'dwanaście'.normalize('NFD')]) {
    const { ok, last } = await evaluateLast(text)
    assert.equal(last.actual, 'say/12', text)
    assert.equal(last.status, 'ok')
    assert.equal(ok, true)
  }
})

test('last score rejects wrong values, extra content, multiple sentences and non-string values', async () => {
  for (const answers of [['112'], ['12?'], ['12!!'], ['12.0'], ['Dwanaście razy.'], ['To 12.'],
    ['12. private'], ['12.', '12.'], ['12.', 'private.'], [12], ['']]) {
    const { ok, last } = await evaluateLast(...answers)
    assert.equal(last.actual, answers.length === 1 ? 'say/other' : 'other', JSON.stringify(answers))
    assert.equal(last.status, 'mismatch')
    assert.equal(ok, false)
    assert.doesNotMatch(JSON.stringify(last), /private/)
  }
})
