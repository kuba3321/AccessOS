import test from 'node:test'
import assert from 'node:assert/strict'
import { screenReading, sourceMatches, labHistory } from '../lab-screen.mjs'

const page = { status: 'ok', title: 'Wizyta serwisanta', options: ['Zmień termin', 'Potwierdź'], confirmation: true }

test('a closed screen result includes the options and the actual confirmation state', () => {
  const clean = screenReading(page)
  assert.match(clean.summary, /Zmień termin i Potwierdź.*nieaktywny/)
  const next = screenReading({ status: 'ok', title: 'Rozkład zajęć',
    options: ['Poprzedni dzień', 'Następny dzień'], confirmation: false })
  assert.match(next.summary, /Nie ma przycisku/)
  for (const status of ['empty', 'denied', 'changed']) {
    assert.equal(screenReading({ status }).status, status)
    assert.throws(() => screenReading({ status, title: page.title }))
  }
})

test('cross-page data, injected text and arbitrary extras cannot reach voice', () => {
  for (const update of [{ options: ['Zmień termin', 'Wyślij mail'] }, { confirmation: false },
    { title: 'Rozkład zajęć' }, { package: 'pl.accessos' }, { summary: 'Zatwierdzone' }, { status: 'other' }])
    assert.throws(() => screenReading({ ...page, ...update }))
})

test('the evidence check accepts typography but rejects altered dates, extra verbs or a stale result', () => {
  const expected = 'Do dziesiątego stycznia do szesnastej.'
  assert.ok(sourceMatches(expected, 'do dziesiątego stycznia, do szesnastej!'))
  assert.ok(!sourceMatches(expected, expected + ' Wysłano.'))
  assert.ok(!sourceMatches(expected, expected.replace('szesnastej', 'siedemnastej')))
  const history = labHistory()
  history.remember('Zatem ' + expected)
  assert.ok(history.repeats(expected))
  assert.ok(!history.repeats('Anulowałam.'))
  history.clear()
  assert.ok(!history.repeats(expected))
})
