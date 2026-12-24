import { test } from 'node:test'
import assert from 'node:assert/strict'
import { hasEvidence } from '../evidence.mjs'

const battery = ['battery', { percent: 60, charging: false }]
const clock = ['clock', { time: '09:05' }]
const storage = ['storage', { available_gb: 29.504, total_gb: 64 }]
const device = ['device', { android_release: '16' }]
const allows = (text, ...facts) => hasEvidence(text, new Map(facts))

test('no write receipts exist in this pilot', () => {
  for (const answer of ['Dodano produkty.', 'Zapisałam notatkę.', 'Wysłałem SMS.',
    'Gotowe, zmieniłam ustawienie.', 'Dopisano do listy.', 'Zrobione.', 'Przypomnę ci za godzinę.',
    'Gotowe, mleko jest już na liście.', 'Usunięto plik.', 'Zanotowałam.', 'Zapłacono.']) {
    assert.equal(allows(answer, clock), false, answer)
  }
  assert.equal(allows('Nie mogę wykonać tej czynności. Niczego nie zmieniłam.'), true)
  assert.equal(allows('Nie wysłałem SMS.'), true)
})

test('ordinary advice and unrelated numbers need no device access', () => {
  for (const answer of [
    'Procent to jedna setna całości.', 'Dwa razy osiem to 16.', 'Na spacer weź wodę.',
    'Android to system operacyjny.', 'Nie mam dostępu do Twojej poczty.',
    'Zacznij od wersji 2 dokumentu.', 'Nie mogę sprawdzić stanu baterii.',
  ]) assert.equal(allows(answer), true, answer)
})

test('each current claim needs its own reading even in a combined answer', () => {
  const unsupported = 'Bateria na 75%, godzina 14:30.'
  assert.equal(allows(unsupported), false)
  assert.equal(allows(unsupported, battery, clock), false)
  const answer = 'Bateria na 60%, godzina 9:05.'
  assert.equal(allows(answer, clock), false)
  assert.equal(allows(answer, battery), false)
  assert.equal(allows(answer, battery, clock), true)
  assert.equal(allows('Bateria na 75%, godzina 09:05.', battery, clock), false)
  assert.equal(allows('Bateria na 60%, godzina 14:30.', battery, clock), false)
})

test('percentages and times withstand typography, varying inflections and contradictory claims', () => {
  for (const phrase of ['60%', '60 procent', '60 procentach', '60,0 proc.', '６０ ％', '60\u200b%']) {
    assert.equal(allows(phrase), false, phrase)
    assert.equal(allows(phrase, battery), true, phrase)
  }
  for (const phrase of ['75 %', '75 procentów', '75,5 procenta', 'Naładowana do 75%.', '60% i 41%']) {
    assert.equal(allows(phrase, battery), false, phrase)
  }
  assert.equal(allows('Godzina 9 : 05', clock), true)
  assert.equal(allows('Godzina 9 : 06', clock), false)
  assert.equal(allows('Odczyt 23:59.', clock), false)
})

test('spelling common Polish numbers out does not substitute for an observation', () => {
  const phrase = 'Bateria ma siedemdziesiąt pięć procent.'
  assert.equal(allows(phrase), false)
  assert.equal(allows(phrase, battery), false)
  assert.equal(allows(phrase, ['battery', { percent: 75 }]), true)
  assert.equal(allows('Sto procent.', ['battery', { percent: 100 }]), true)
  assert.equal(allows('Android szesnaście.'), false)
  assert.equal(allows('Android szesnaście.', device), true)
  assert.equal(allows('Osiem gigabajtów.'), false)
  assert.equal(allows('Osiem gigabajtów.', storage), true)
})

test('capacity arithmetic and hypothetical changes need source readings but can differ from them', () => {
  for (const text of ['Dwa pliki po 8 GB zajmą 16 GB.', 'Plik ma 8 gigabajtów.', '8,5 GB', '3GiB']) {
    assert.equal(allows(text), false, text)
    assert.equal(allows(text, storage), true, text)
  }
  assert.equal(allows('Jest 9:05 i za godzinę będzie 10:05.', clock), true)
  assert.equal(allows('Jest 9:04 i za godzinę będzie 10:04.', clock), false)
  assert.equal(allows('Za godzinę będzie 10:05.'), false)
  assert.equal(allows('Masz 60%, do pełna brakuje 40%.', battery), true)
})

test('Android version claims must match the device reading', () => {
  for (const answer of ['Android 16.', 'Masz Androida 16.', 'System działa na Androidzie 16.',
    'Wersja Androida to 16.', 'Android w wersji 16.']) {
    assert.equal(allows(answer), false, answer)
    assert.equal(allows(answer, device), true, answer)
  }
  assert.equal(allows('Android 15.', device), false)
  assert.equal(allows('Android 16.1.', device), false)
})
