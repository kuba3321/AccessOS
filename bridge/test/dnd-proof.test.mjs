import test from 'node:test'
import assert from 'node:assert/strict'
import { forSpeech } from '../device-voice.mjs'
import { dndConflict } from '../dnd-proof.mjs'

const readings = dnd => new Map([['volume', { dnd, media_muted: true, ringer: 'silent' }]])
const positive = [
  'Tryb Nie przeszkadzać jest aktywny dla wszystkich.',
  'Masz teraz włączony tryb „Nie przeszkadzać”.',
  'Tryb Nie przeszkadzać nie jest wyłączony.',
  'Włączony jest tryb Nie przeszkadzać.',
  'Na tym telefonie tryb Nie przeszkadzać jest obecnie włączony.',
  'Nie masz wyłączonego dzwonka, ale tryb Nie przeszkadzać jest aktywny.',
]
const negative = [
  'Tryb Nie przeszkadzać jest wyłączony.',
  'Tryb „Nie przeszkadzać” nie jest aktywny.',
  'Nie masz włączonego trybu Nie przeszkadzać.',
  'DND jest nieaktywny.',
  'Nie przeszkadzać nie jest teraz włączone.',
]

test('voice gets Polish filter meaning without mutating raw evidence or inferring audibility', () => {
  for (const [dnd, wording] of [
    ['all', /wyłączony/], ['priority', /priorytetowe/], ['none', /blokuje/],
    ['alarms', /tylko alarmy/], ['unknown', /Nie udało się/],
  ]) {
    const raw = Object.freeze({ dnd, media: 6, ringer: 'silent' })
    const copy = forSpeech('volume', raw)
    assert.match(copy.dnd, wording)
    assert.notEqual(copy, raw)
    assert.deepEqual({ ...copy, dnd }, raw)
    assert.equal(raw.dnd, dnd)
    assert.equal(dndConflict(copy.dnd, readings(dnd)), false)
  }
  assert.deepEqual(forSpeech('volume', { unavailable: 'denied' }), { unavailable: 'denied' })
})

test('all disables filtering, priority, alarms and none enable it even when the ringer is silent', () => {
  for (const dnd of ['all', 'priority', 'alarms', 'none']) {
    for (const text of positive) assert.equal(dndConflict(text, readings(dnd)), dnd === 'all', text)
    for (const text of negative) assert.equal(dndConflict(text, readings(dnd)), dnd !== 'all', text)
  }
})

test('unavailable, unknown and absent observations support neither definitive state', () => {
  for (const data of [new Map(), readings('unknown'), new Map([['volume', { unavailable: 'unknown' }]])]) {
    for (const text of [...positive, ...negative]) assert.equal(dndConflict(text, data), true, text)
  }
})

test('questions, uncertainty, quotes, advice and unrelated mute claims remain untouched', () => {
  for (const text of [
    'Czy tryb Nie przeszkadzać jest aktywny?', 'Tryb Nie przeszkadzać jest włączony?',
    'Nie wiem, czy tryb Nie przeszkadzać jest włączony.',
    'Być może tryb Nie przeszkadzać jest wyłączony.',
    'Powiedz „Tryb Nie przeszkadzać jest aktywny”.',
    'Jeśli tryb Nie przeszkadzać jest włączony, wyłącz go.',
    'Sprawdź, czy tryb Nie przeszkadzać jest wyłączony.',
    'Włącz tryb Nie przeszkadzać.', 'Dzwonek jest wyciszony.',
    'Nie mam dostępu do stanu trybu Nie przeszkadzać.',
  ]) assert.equal(dndConflict(text, new Map()), false, text)
})
