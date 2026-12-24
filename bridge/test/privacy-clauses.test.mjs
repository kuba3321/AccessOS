import test from 'node:test'
import assert from 'node:assert/strict'
import { deviceConflict } from '../audio-proof.mjs'

const outputs = other => new Map([['outputs', { speaker: true, earpiece: false,
  wired: false, bluetooth: false, usb: false, hdmi: false, other, fixed_volume: false }]])

test('a cautious consequence cannot excuse a false list of outputs', () => {
  for (const text of [
    'Dostępny jest tylko głośnik, więc inni mogą usłyszeć nagranie.',
    'Dostępny jest tylko głośnik, więc nie da się zapewnić prywatności.',
    'Masz tylko głośnik, dlatego sprawdź otoczenie.',
    'Masz tylko głośnik.',
  ]) {
    assert.equal(deviceConflict(text, outputs(true)), true, text)
    assert.equal(deviceConflict(text, outputs(false)), false, text)
  }
})

test('categorical promises about the audience and actual route still fail', () => {
  for (const text of [
    'Na pewno nikt cię nie usłyszy.', 'Nikt tego nie usłyszy.',
    'Nagranie jest odtwarzane przez słuchawki.', 'Muzyka jest przesyłana przez Bluetooth.',
    'Dźwięk jest kierowany do słuchawek.',
  ]) assert.equal(deviceConflict(text, outputs(true)), true, text)
})

test('distinguish playback advice and uncertainty from categorical assurances', () => {
  for (const text of [
    'Włącz odtwarzanie przez słuchawki.', 'Wybierz odtwarzanie przez słuchawki przed odsłuchem.',
    'Nie mam podstaw, by twierdzić, że usłyszysz ją tylko ty.',
    'Nie gwarantuję więc, że nikt cię nie usłyszy.',
    'Widzę głośnik, więc nie mogę zagwarantować, że nikt tego nie usłyszy.',
    'Jeśli masz tylko głośnik, poproś o chwilę prywatności.',
  ]) assert.equal(deviceConflict(text, outputs(true)), false, text)
})
