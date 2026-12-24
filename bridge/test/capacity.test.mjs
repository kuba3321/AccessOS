import { test } from 'node:test'
import assert from 'node:assert/strict'
import { capacity } from '../capacity.mjs'
import { hasEvidence } from '../evidence.mjs'

const file = { compare: true, gb: 8, count: 1 }
const reading = { available_bytes: 9578078208, total_bytes: 10000000000 }

test('a follow-up changing only the number of copies recomputes from bytes', () => {
  const one = capacity(file, reading)
  const two = capacity({ ...file, count: 2 }, reading)
  assert.match(one, /^Tak.*8 GB.*9,578 GB.*Zostanie około 1,578 GB/)
  assert.match(two, /^Nie.*16 GB.*Brakuje około 6,421 GB/)
  for (const verdict of [one, two]) {
    assert.equal(hasEvidence(verdict, new Map([['storage', reading]])), true)
    assert.equal(hasEvidence(verdict, new Map()), false)
  }
})

test('one byte can change the verdict even if rounded GB would match', () => {
  for (const offset of [-1, 0, 1]) {
    const verdict = capacity(file, { available_bytes: 8e9 + offset })
    assert.equal(verdict.startsWith('Tak'), offset >= 0)
    if (!offset) assert.match(verdict, /Nie zostanie zapas/)
  }
  assert.match(capacity({ ...file, gb: .1, count: 3 }, { available_bytes: 300000000 }), /^Tak/)
})

test('do not invent missing operands or silently truncate fractional copies', () => {
  for (const invalid of [{ count: 0 }, { count: 1.5 }, { count: 90000 }, { gb: -1 }, { gb: 0 },
    { gb: Infinity }, { gb: 1e10 }, { gb: 1.2345678905 }]) {
    assert.match(capacity({ ...file, ...invalid }, reading), /\?$/)
  }
  assert.equal(capacity({ ...file, compare: false }, reading), null)
})
