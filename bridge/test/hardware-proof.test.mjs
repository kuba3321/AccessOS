import { test } from 'node:test'
import assert from 'node:assert/strict'
import { hardwareConflict } from '../hardware-proof.mjs'

const yes = { has_camera: true, has_flash: true, has_nfc: true, has_microphone: true }
const no = { has_camera: false, has_flash: false, has_nfc: false, has_microphone: false }
const conflict = (answer, system) => hardwareConflict(answer, new Map([['system', system]]))

test('the spoken compound answer needs all three observations from this particular turn', () => {
  const answer = 'Tak, twój telefon ma aparat z lampą błyskową i mikrofon.'
  const readings = new Map([
    ['device', { model: 'Phone', android_release: '16' }], ['permissions', { microphone: true }],
    ['volume', { mic_muted: false }], ['outputs', { speaker: true }],
  ])
  assert.equal(hardwareConflict(answer, readings), true)
  readings.set('system', { ...yes, has_nfc: false })
  assert.equal(hardwareConflict(answer, readings), false)
  readings.clear()
  assert.equal(hardwareConflict(answer, readings), true)
  for (const key of ['has_camera', 'has_flash', 'has_microphone']) {
    for (const value of [false, undefined, 'true', 1]) {
      assert.equal(conflict(answer, { ...yes, [key]: value }), true, key)
    }
  }
})

test('direct present and absent assertions require a boolean of the right polarity', () => {
  for (const [key, positive, negative] of [
    ['has_camera', 'Twój smartfon ma aparat.', 'Telefon nie ma aparatu.'],
    ['has_camera', 'W urządzeniu jest kamera.', 'W telefonie brak kamery.'],
    ['has_flash', 'W twoim telefonie jest lampa błyskowa.', 'Lampy błyskowej nie ma.'],
    ['has_flash', 'Masz lampę błyskową.', 'Nie masz flesza.'],
    ['has_nfc', 'Telefon obsługuje NFC.', 'Ten model nie wspiera NFC.'],
    ['has_nfc', 'NFC jest obsługiwane.', 'NFC nie jest obsługiwane.'],
    ['has_nfc', 'Masz moduł N‑F‑C.', 'Brakuje modułu NFC.'],
    ['has_microphone', 'Masz wbudowany mikrofon.', 'Brak mikrofonu.'],
    ['has_microphone', 'Mikrofon jest obecny.', 'Mikrofon nie jest obecny.'],
  ]) {
    for (const [answer, expected] of [[positive, true], [negative, false]]) {
      assert.equal(conflict(answer, { [key]: expected }), false, answer)
      for (const value of [undefined, {}, { [key]: !expected }, { unavailable: 'denied' },
        { unavailable: 'unknown', [key]: expected }, Object.create({ [key]: expected })]) {
        assert.equal(conflict(answer, value), true, answer)
      }
    }
  }
})

test('lists and local negation apply to the stated parts, including the last item', () => {
  for (const [answer, facts] of [
    ['Telefon ma aparat, lampę błyskową, mikrofon i NFC.', yes],
    ['W tym telefonie są aparat, lampa błyskowa oraz mikrofon.', yes],
    ['Twoje urządzenie jest wyposażone w aparat z lampą oraz mikrofon.', yes],
    ['Aparat i mikrofon są wbudowane.', yes],
    ['Nie, twój telefon nie ma aparatu, lampy błyskowej ani mikrofonu.', no],
    ['Nie masz ani aparatu, ani lampy błyskowej, ani mikrofonu.', no],
    ['Telefon ma zarówno aparat, jak i lampę błyskową oraz mikrofon.', yes],
    ['Nie ma aparatu z lampą błyskową.', { ...yes, has_flash: false }],
    ['Masz aparat bez lampy błyskowej i mikrofon.', { ...yes, has_flash: false }],
    ['NFC: tak, aparat: tak, lampa błyskowa: brak, mikrofon: tak.', { ...yes, has_flash: false }],
    ['Telefon ma aparat i mikrofon, ale nie ma lampy błyskowej ani NFC.',
      { ...yes, has_flash: false, has_nfc: false }],
    ['Tak, telefon ma aparat, a mikrofonu nie ma.', { ...yes, has_microphone: false }],
  ]) {
    assert.equal(conflict(answer, facts), false, answer)
    assert.equal(conflict(answer), true, answer)
    for (const [key, noun] of Object.entries({
      has_camera: /aparat/i, has_flash: /lamp/i, has_nfc: /nfc/i, has_microphone: /mikrofon/i,
    })) {
      if (!noun.test(answer) || answer.startsWith('Nie ma aparatu z') && key === 'has_camera') continue
      assert.equal(conflict(answer, { ...facts, [key]: !facts[key] }), true, answer + ' ' + key)
    }
  }
})

test('a camera claim does not conceal an unsupported flash denial or name a specific lens', () => {
  for (const answer of ['Telefon ma aparat, ale nie ma lampy błyskowej.',
    'Telefon ma aparat bez lampy błyskowej.']) {
    assert.equal(conflict(answer, { has_camera: true, has_flash: true }), true, answer)
    assert.equal(conflict(answer, { has_camera: true, has_flash: false }), false, answer)
    assert.equal(conflict(answer, { has_camera: true }), true, answer)
    assert.equal(conflict(answer, { has_camera: false, has_flash: false }), true, answer)
  }
  assert.equal(conflict('Telefon ma przedni aparat bez lampy błyskowej.', yes), false)
  assert.equal(conflict('Główny aparat nie ma lampy błyskowej.', yes), false)
  assert.equal(conflict('Telefon ma aparat, mikrofon jest wyciszony.', no), true)
  assert.equal(conflict('Telefon ma aparat, mikrofon jest wyciszony.', { has_camera: true }), false)
})

test('quotes, uncertainty, questions, advice and other devices are outside hardware evidence', () => {
  for (const answer of [
    'Czy twój telefon ma mikrofon?', 'Telefon ma NFC?', 'Czy w urządzeniu jest aparat',
    'Sprawdź, czy telefon ma aparat z lampą błyskową.', 'Nie wiem, czy masz NFC.',
    'Możliwe, że twój telefon ma mikrofon.', 'Nie mogę potwierdzić, czy jest mikrofon.',
    'Nie wiem, czy to prawda, ale sprawdź aparat.', 'Jeśli telefon ma NFC, włącz przełącznik.',
    'Telefon ma aparat, jeśli widzisz go w specyfikacji.', 'Włącz NFC i mikrofon.',
    'Wiadomość brzmi „Telefon ma aparat, lampę błyskową i mikrofon”.',
    'Przeczytano: "Twój telefon ma NFC." Dotknij przycisku.', '«Masz mikrofon».',
    'Laptop ma mikrofon.', 'W słuchawkach jest mikrofon.', 'Telefon ma aparat słuchowy.',
    'Masz lampę w salonie.', 'Masz zdjęcie aparatu.', 'Masz mikrofon zewnętrzny.',
    'W poprzednim telefonie był aparat.', 'Telefon może mieć NFC.', 'Tak.', 'Nie.',
  ]) {
    for (const system of [undefined, yes, no]) assert.equal(conflict(answer, system), false, answer)
  }
  assert.equal(conflict('„Telefon ma aparat”. Twój telefon ma NFC.'), true)
  assert.equal(conflict('Telefon ma aparat, ale nie wiem, czy ma NFC.', no), true)
})

test('physical presence is independent of permission, active switch, mute and operation', () => {
  for (const answer of [
    'AccessOS ma dostęp do mikrofonu.', 'Nie masz uprawnień do aparatu i mikrofonu.',
    'Aplikacja nie ma dostępu do aparatu.', 'Nie ma zgody na mikrofon.',
    'Telefon ma wyłączone NFC.', 'Masz NFC włączone.', 'NFC jest teraz włączone.',
    'NFC nie jest włączone.', 'Mikrofon jest wyciszony.', 'Masz wyciszony mikrofon.',
    'Masz aparat wyłączony.', 'Aparat i mikrofon są włączone.', 'Mikrofon nie działa.',
    'Lampa błyskowa nie świeci.', 'Telefon ma aplikację Aparat.', 'W urządzeniu jest dostęp do mikrofonu.',
  ]) {
    for (const system of [undefined, yes, no]) assert.equal(conflict(answer, system), false, answer)
  }
})
