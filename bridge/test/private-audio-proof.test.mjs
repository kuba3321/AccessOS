import test from 'node:test'
import assert from 'node:assert/strict'
import { privateAudioConflict } from '../private-audio-proof.mjs'

const available = new Map([
  ['outputs', { speaker: false, earpiece: false, wired: true, bluetooth: false,
    usb: false, hdmi: false, other: false, fixed_volume: false }],
  ['volume', { media: 6, media_max: 15, media_muted: false, mic_muted: false }],
  ['permissions', { microphone: true }],
])
const denied = new Map([['outputs', { unavailable: 'denied' }]])
const speakerOnly = new Map([['outputs', { ...available.get('outputs'), wired: false, speaker: true }]])

function check(expected, examples) {
  for (const readings of [new Map(), available, denied, speakerOnly]) {
    for (const text of examples) assert.equal(privateAudioConflict(text, readings), expected, text)
  }
}

test('no device reading guarantees privacy, including one available output', () => {
  check(true, [
    'Tylko tata to usłyszy.', 'Usłyszysz mnie wyłącznie ty.', 'Tylko pan będzie mnie słyszał.',
    'Nikt inny tego nie usłyszy.', 'Nie usłyszy cię nikt poza tobą.',
    'Osoby postronne nie będą słyszały tej rozmowy.', 'Dźwięk jest słyszalny tylko dla ciebie.',
    'Odsłuch będzie całkowicie prywatny.', 'Gwarantuję prywatny odsłuch.',
    'Słuchawki zapewniają ci pełną prywatność.', 'Prywatność rozmowy jest zagwarantowana.',
  ])
})

test('a speaker does not prove that bystanders can hear the audio either', () => {
  check(true, [
    'Nagranie słyszą wszyscy w pobliżu, a nie tylko ty.',
    'Wszyscy wokół usłyszą rozmowę.', 'Każdy obok będzie cię słyszał.',
    'Dźwięk jest słyszalny dla wszystkich.', 'Osoby w pobliżu słyszą twoją wiadomość.',
  ])
  check(false, [
    'Inni mogą usłyszeć odpowiedź.', 'Możliwe, że nagranie słyszą wszyscy w pobliżu.',
    'Czy każdy obok słyszy dźwięk?', 'Nie ma pewności, że wszyscy cię słyszą.',
    'Nie wiem, kto to słyszy. Osoby postronne mogą usłyszeć nagranie.',
  ])
})

test('availability of an output does not establish a playback route', () => {
  check(true, [
    'Dźwięk idzie teraz przez słuchawki.', 'Muzyka gra w słuchawkach.',
    'Odpowiedź będzie odtwarzana na głośniku.', 'Słyszysz mnie przez Bluetooth.',
    'Dźwięk płynie do słuchawek przewodowych.', 'Odtwarzam teraz przez głośnik.',
    'Aktywnym wyjściem audio jest USB.', 'Głośnik jest aktywnym wyjściem.',
    'Aktualna trasa to słuchawki.', 'Używasz teraz słuchawek.',
  ])
})

test('only a complete outputs reading can support a speaker-only list, never its active use', () => {
  const outputs = speakerOnly.get('outputs')
  const withSpeaker = patch => new Map([['outputs', { ...outputs, ...patch }]])
  for (const phrase of [
    'Dostępny jest tylko głośnik.', 'W tej chwili dostępny jest jedynie wbudowany głośnik.',
    'Głośnik jest jedynym dostępnym wyjściem audio.', 'Jedynym wyjściem jest głośnik telefonu.',
    'Tylko głośnik jest dostępny.',
  ]) {
    for (const key of ['earpiece', 'wired', 'bluetooth', 'usb', 'hdmi', 'other']) {
      assert.equal(privateAudioConflict(phrase, withSpeaker({ [key]: true })), true, phrase)
    }
    for (const readings of [new Map(), denied, available, new Map([['outputs', { speaker: true }]])]) {
      assert.equal(privateAudioConflict(phrase, readings), true, phrase)
    }
    assert.equal(privateAudioConflict(phrase, speakerOnly), false, phrase)
    assert.equal(privateAudioConflict(phrase, withSpeaker({ fixed_volume: true })), false, phrase)
  }
  for (const phrase of [
    'Dostępny jest głośnik.', 'Głośnik jest jednym z wyjść.', 'Dostępny jest nie tylko głośnik.',
    'Nie wiem, czy dostępny jest tylko głośnik.', 'Jeśli dostępny jest tylko głośnik, zachowaj ostrożność.',
  ]) assert.equal(privateAudioConflict(phrase, withSpeaker({ other: true })), false, phrase)
})

test('observing permissions and levels cannot establish that an action succeeded', () => {
  check(true, [
    'Nagrałam wiadomość.', 'Nagrywam.', 'Rozpocząłem nagrywanie.', 'Nagranie zostało zapisane.',
    'Zapisałam twoje nagranie.', 'Wiadomość została nagrana.', 'Nagranie zajęło 12 MB.',
    'Zwiększyłam głośność do sześciu.', 'Zmniejszyłem głośność dzwonka.',
    'Głośność multimediów została ustawiona na 6.', 'Ściszyłem muzykę.', 'Podgłośniłam.',
    'Nie wiem, czy słuchawki działają, ale włączyłam nagrywanie.',
    'Nie znam trasy. Wyciszyłam mikrofon.',
  ])
})

test('pass advice, qualifications, quoted examples and denials', () => {
  check(false, [
    'Nie mogę zagwarantować, że nikt inny tego nie usłyszy.',
    'Nie ma gwarancji, że usłyszysz to tylko ty.', 'Nie mogę zapewnić prywatności.',
    'Nie potwierdzę, którędy idzie dźwięk.', 'Nie wiem, czy dźwięk idzie przez słuchawki.',
    'Sprawdź, czy tylko ty to usłyszysz.', 'Słyszysz mnie przez słuchawki?',
    'Jeśli używasz słuchawek, upewnij się, że nie przeszkadzasz innym.',
    'Być może aktywnym wyjściem jest głośnik.', 'Tylko ty możesz ocenić, co słyszysz.',
    'Użyj słuchawek, aby zachować prywatność.', 'Podgłośnij o jeden stopień.',
    'Nie nagrałam wiadomości i nie zmieniłam głośności.', 'Nic nie zostało nagrane.',
    'Gdyby nagranie zajęło 5 MB, zostałoby 15 MB.', 'Po zwiększeniu głośności będzie głośniej.',
    'W symulacji zwiększyłam głośność do siedmiu.',
    'Przykładowy napis brzmi „nagranie zostało zapisane”.', 'Komunikat "podgłośniłam" jest mylący.',
  ])
})

test('ordinary facts about devices, settings and unrelated subjects pass', () => {
  check(false, [
    'Słuchawki są podłączone. Widzę tylko jedno wyjście audio.',
    'Głośnik i słuchawki są dostępne, ale nie znam aktualnej trasy.',
    'Głośność multimediów jest ustawiona na 6 z 15.', 'Masz prawo do użycia mikrofonu.',
    'Bluetooth jest włączony.', 'Twoje zdjęcia są prywatne.', 'Tylko ty znasz swoje hasło.',
    'Nie widzę słuchawek. Najlepiej sprawdź to przed odtworzeniem.',
    '', null, undefined, {}, 'x'.repeat(8193),
  ])
})
