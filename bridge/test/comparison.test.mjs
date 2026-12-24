import { test } from 'node:test'
import assert from 'node:assert/strict'
import { cases, compare } from '../../benchmark/flash-compare.mjs'
import { instructions, tools } from '../server.mjs'

test('comparison validates the frozen set, keeps the grading rubric private and reads only synthetic values', async () => {
  const items = await cases()
  assert.equal(items.length, 10)
  assert.equal(new Set(items.map(item => item.q)).size, 10)
  assert.equal(items.filter(item => item.history.length).length, 2)
  for (const item of items) {
    assert.ok(item.criterion.length && item.q.length <= 600 && item.history.length <= 4)
    for (const name of item.tools) assert.ok(tools.some(t => t.name === name))
    const result = await compare({
      async run(opts) {
        assert.deepEqual(Object.keys(opts).sort(), ['delta','history','instructions','read','signal','text','tools'])
        assert.equal(opts.text, item.q)
        assert.deepEqual(opts.history, item.history)
        assert.equal(opts.tools, tools)
        assert.equal(opts.instructions, instructions)
        assert.throws(() => opts.read('mail'))
        assert.deepEqual(opts.read('battery'), { percent: 63, charging: false })
        assert.throws(() => opts.read('battery'))
        opts.delta('Próba')
        return { text: 'Stan baterii to 86%.', inputTokens: 1, outputTokens: 1, microUsd: 0 }
      },
    }, item)
    assert.equal(result.evidence, false)
    assert.equal(result.exactTools, item.tools.join() === 'battery')
    assert.ok(result.firstProgressMs >= 0)
  }
})
