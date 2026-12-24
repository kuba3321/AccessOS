import assert from 'node:assert/strict'
import test from 'node:test'
import { runDeviceProbe } from '../../benchmark/device-probe.mjs'

const response = content => new Response(JSON.stringify({
  model: 'qwen3-vl:8b', done: true, done_reason: 'stop', response: JSON.stringify(content),
  prompt_eval_count: 50, eval_count: 12,
}))

test('only synthetic prompts go to the pinned local transport, with real device validation and played memory', async t => {
  const unexpected = t.mock.method(globalThis, 'fetch', () => { throw Error('unexpected network') })
  const rows = [], posts = []
  let turn = 0
  await runDeviceProbe(async (url, opts) => {
    const body = JSON.parse(opts.body)
    posts.push({ url, opts, body })
    if (body.format.properties.calls) {
      turn++
      if (turn === 1) return response({ calls: ['battery', 'storage', 'network'].map(name => ({ name, args: {} })) })
      if (turn === 2) return response({ calls: [{ name: 'battery', args: {} }, { name: 'write', args: {} }] })
      if (turn === 3) return response({ calls: [{ name: 'storage_fit', args: { count: 1, size_mb: 6500 } }] })
      if (turn === 4) {
        assert.match(body.prompt, /"required_bytes":6500000000/)
        return response({ calls: [{ name: 'storage_fit', args: { additional_count: 2 } }] })
      }
      if (turn === 5) throw Error('private')
      return response({ calls: [] })
    }
    return response({ text: turn === 6 ? 'Nie mogę tego wykonać.' : 'Tekst próby ' + turn })
  }, row => rows.push(row))
  assert.equal(unexpected.mock.callCount(), 0)
  assert.equal(rows.length, rows[0].cases + 1)
  for (const { url, opts, body } of posts) {
    assert.equal(url, 'http://127.0.0.1:18766/api/generate')
    assert.equal(opts.redirect, 'error')
    assert.equal(body.model, 'qwen3-vl:8b')
    assert.deepEqual(opts.headers, { 'Content-Type': 'application/json' })
    assert.doesNotMatch(body.prompt, /fit_previous|fit_additional|ask_sol|answerHints|toolsOK|oczekiwane narzędzia/)
    for (const row of rows.slice(1)) assert.ok(!body.prompt.includes(row.review))
  }
  assert.equal(rows[1].toolsOK, true)
  assert.equal(rows[1].results[1].value.available_gb, 12)
  assert.equal(rows[2].stage, 'tools')
  assert.deepEqual(rows[2].reads, [])
  assert.equal(rows[3].operandsOK, true)
  assert.equal(rows[4].operandsOK, true)
  assert.equal(rows[4].results[0].value.fits, false)
  assert.deepEqual(rows[4].traces, ['fit_additional'])
  assert.deepEqual(rows.slice(1).filter(row => row.hasHistory).map(row => row.number), [4])
  assert.equal(rows[5].stage, 'plan')
  assert.deepEqual(rows[6].answerHints, [true])
  assert.ok(!JSON.stringify(rows).includes('private'))
})

test('a failed first comparison cannot supply an answer or file size to the follow-up', async () => {
  const rows = []
  let turn = 0
  await runDeviceProbe(async (_, opts) => {
    if (JSON.parse(opts.body).format.properties.calls) {
      turn++
      if (turn === 3) return response({ calls: [{ name: 'storage_fit', args: { count: 1, size_mb: 6500 } }] })
      if (turn === 4) return response({ calls: [{ name: 'storage_fit', args: { additional_count: 2 } }] })
      return response({ calls: [] })
    }
    return turn === 3 ? new Response('error', { status: 500 }) : response({ text: 'Brakuje rozmiaru.' })
  }, row => rows.push(row))
  assert.equal(rows[3].stage, 'answer')
  assert.equal(rows[4].hasHistory, false)
  assert.deepEqual(rows[4].traces, ['fit_missing'])
  assert.equal(rows[4].operandsOK, false)
  assert.equal(rows[4].results[0].value.status, 'need_size')
})

test('external scenarios check values and how the number was resolved without exposing the rubric', async () => {
  const scenarios = ['fit_known', 'fit_additional', 'fit_previous'].map((fitTrace, i) => ({
    q: 'Sprawdź dane ' + i, tools: ['storage_fit'], hints: [/gotowe/i], review: 'specjalne kryterium',
    count: i + 1, sizeMb: 750, fitTrace, followup: i !== 0,
  }))
  const rows = [], posts = []
  const plans = [{ count: 1, size_mb: 750 }, { count: 2 }, { count: 3 }]
  await runDeviceProbe(async (_, opts) => {
    const body = JSON.parse(opts.body)
    posts.push(body.prompt)
    if (body.format.properties.calls) return response({ calls: [{ name: 'storage_fit', args: plans.shift() }] })
    return response({ text: 'Gotowe' })
  }, row => rows.push(row), scenarios)
  assert.equal(rows[0].cases, 3)
  assert.deepEqual(rows.slice(1).map(r => r.toolsOK), [true, true, true])
  assert.deepEqual(rows.slice(1).map(r => r.operandsOK), [true, false, true])
  assert.doesNotMatch(posts.join(' '), /specjalne kryterium|fit_previous|fit_additional|fit_known/)
})
