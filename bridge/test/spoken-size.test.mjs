import assert from 'node:assert/strict'
import test from 'node:test'
import { spokenSize } from '../spoken-size.mjs'

const MB = 1_000_000, GB = 1000 * MB

test('zero, less than one MB and exact decimal sizes are distinct', () => {
  for (const precise of [false, true]) {
    assert.equal(spokenSize(0, precise), 'zero megabajtów')
    for (const n of [1, MB - 1]) assert.equal(spokenSize(n, precise), 'mniej niż jeden megabajt')
    assert.equal(spokenSize(MB, precise), 'jeden megabajt')
    assert.equal(spokenSize(500 * MB, precise), 'pięćset megabajtów')
    assert.equal(spokenSize(GB, precise), 'jeden gigabajt')
    assert.equal(spokenSize(1500 * MB, precise), 'półtora gigabajta')
    assert.equal(spokenSize(2500 * MB, precise), 'dwa i pół gigabajta')
    assert.equal(spokenSize(1300 * MB, precise), 'jeden gigabajt i trzysta megabajtów')
    assert.equal(spokenSize(2800 * MB, precise), 'dwa gigabajty i osiemset megabajtów')
  }
})

test('Polish unit forms include teens, compound numerals, thousands and millions', () => {
  for (const [n, letters, ending] of [
    [2, 'dwa', 'y'], [4, 'cztery', 'y'], [5, 'pięć', 'ów'], [12, 'dwanaście', 'ów'],
    [14, 'czternaście', 'ów'], [21, 'dwadzieścia jeden', 'ów'], [23, 'dwadzieścia trzy', 'y'],
    [113, 'sto trzynaście', 'ów'], [224, 'dwieście dwadzieścia cztery', 'y'],
    [710, 'siedemset dziesięć', 'ów'], [999, 'dziewięćset dziewięćdziesiąt dziewięć', 'ów'],
  ]) {
    assert.equal(spokenSize(n * MB), letters + ' megabajt' + ending)
    assert.equal(spokenSize(n * GB), letters + ' gigabajt' + ending)
  }
  assert.equal(spokenSize(1024 * GB), 'tysiąc dwadzieścia cztery gigabajty')
  assert.equal(spokenSize(2_013_000 * GB), 'dwa miliony trzynaście tysięcy gigabajtów')
  assert.equal(spokenSize(Number.MAX_SAFE_INTEGER, true),
    'ponad dziewięć milionów siedem tysięcy sto dziewięćdziesiąt dziewięć gigabajtów i dwieście pięćdziesiąt cztery megabajty')
})

test('the short reading marks an approximation and rounds to the nearest hundred MB from one GB', () => {
  assert.equal(spokenSize(7710 * MB), 'w przybliżeniu siedem gigabajtów i siedemset megabajtów')
  assert.equal(spokenSize(7750 * MB - 1), 'w przybliżeniu siedem gigabajtów i siedemset megabajtów')
  assert.equal(spokenSize(7750 * MB), 'w przybliżeniu siedem gigabajtów i osiemset megabajtów')
  assert.equal(spokenSize(2 * GB - 1), 'w przybliżeniu dwa gigabajty')
  assert.equal(spokenSize(2 * GB + 1), 'w przybliżeniu dwa gigabajty')
})

test('file mode never carries a partial MB into the next whole unit', () => {
  assert.equal(spokenSize(GB + MB, true), 'jeden gigabajt i jeden megabajt')
  assert.equal(spokenSize(7710 * MB, true), 'siedem gigabajtów i siedemset dziesięć megabajtów')
  assert.equal(spokenSize(2 * GB - 1, true),
    'ponad jeden gigabajt i dziewięćset dziewięćdziesiąt dziewięć megabajtów')
  assert.equal(spokenSize(2 * GB + 1, true), 'ponad dwa gigabajty')
  for (let mb = 1; mb <= 3000; ++mb) {
    const exact = spokenSize(mb * MB, true)
    assert.match(exact, /^\p{Ll}+(?: \p{Ll}+)*$/u)
    assert.equal(spokenSize((mb + 1) * MB - 1, true), 'ponad ' + exact)
  }
})

test('invalid input cannot turn into a plausible quantity', () => {
  for (const bytes of [null, undefined, '5', 0.1, -1, false, NaN, Infinity, Number.MAX_SAFE_INTEGER + 1]) {
    assert.throws(() => spokenSize(bytes))
  }
  assert.throws(() => spokenSize(GB, 'true'))
})
