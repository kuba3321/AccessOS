import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import { deviceReadNames } from '../device-registry.mjs'
import { strictJson } from '../json.mjs'

const source = readFileSync(new URL('../../benchmark/daily-pl.json', import.meta.url), 'utf8')
const scenes = strictJson(source, { integersOnly: true })
const turns = scenes.flatMap(s => s.turns)

test('daily Polish scenes are addressable and each spoken turn has a separate review rubric', () => {
  assert.ok(Array.isArray(scenes) && scenes.length >= 28)
  assert.equal(new Set(scenes.map(s => s.id)).size, scenes.length)
  for (const { id, topic, turns, ...rest } of scenes) {
    assert.deepEqual(rest, {})
    for (const label of [id, topic]) assert.match(label, /^[a-z]+(?:-[a-z]+)*$/)
    assert.ok(Array.isArray(turns) && turns.length >= 1 && turns.length <= 3, id)
    for (const turn of turns) {
      const keys = ['q', 'required', 'optional', 'review']
      if (Object.hasOwn(turn, 'fit')) keys.push('fit')
      assert.deepEqual(Object.keys(turn).sort(), keys.sort(), id)
      for (const text of [turn.q, turn.review]) {
        assert.equal(typeof text, 'string', id)
        assert.ok(text.trim().length && text.trim() === text, id)
        assert.doesNotMatch(text, /[\p{Cc}\p{Cf}\uFFFD]/u, id)
      }
      assert.doesNotMatch(turn.q, /storage_fit|additional_count|size_mb|size_gb|finish_conversation/i, id)
    }
  }
})

test('daily expectations use only distinct physical reads and fit refers to one file in decimal MB', () => {
  const requiredNames = new Set()
  for (const { q, required, optional, fit } of turns) {
    assert.ok(Array.isArray(required) && Array.isArray(optional), q)
    const names = [...required, ...optional]
    assert.equal(new Set(names).size, names.length, q)
    for (const name of names) assert.ok(deviceReadNames.includes(name), q)
    for (const name of required) requiredNames.add(name)
    if (fit !== undefined) {
      assert.ok(required.includes('storage'), q)
      assert.deepEqual(Object.keys(fit).sort(), ['count', 'size_mb'], q)
      for (const value of [fit.count, fit.size_mb]) assert.ok(Number.isSafeInteger(value) && value > 0, q)
      assert.ok(Number.isSafeInteger(fit.count * fit.size_mb * 1_000_000), q)
    }
  }
  assert.deepEqual(requiredNames, new Set(deviceReadNames))
  assert.ok(turns.some(t => !t.required.length && !t.optional.length))
  assert.ok(turns.some(t => t.required.length > 1))
  assert.ok(scenes.some(s => s.turns.filter(t => t.fit).length > 1))
})
