import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { judgeDaily } from '../../tools/DailyJudge.mjs'
import { deviceVoice } from '../device-voice.mjs'

const probe = (required, values, text, overrides = {}) =>
  judgeDaily({ required, optional: [], q: 'Pytanie testowe', review: 'Ocena', ...overrides },
    new Map(Object.entries(values)), text)
const clock = { date: '2026-12-24', time: '21:05', zone: 'Europe/Warsaw' }
const battery = { percent: 64, charging: false }
const denied = { unavailable: 'denied' }
const plan = { fit: { count: 2, size_mb: 1750 } }
const result = { status: 'ok', ...plan.fit, required_bytes: 3_500_000_000, available_bytes: 3_500_000_000, fits: true }

test('no scenario in the daily corpus can supply an observation or a verdict by itself', () => {
  const source = new URL('../../benchmark/daily-pl.json', import.meta.url)
  const scenes = JSON.parse(readFileSync(source, 'utf8').replace(/^\uFEFF/u, ''))
  assert.ok(scenes.length)
  for (const { turns } of scenes) for (const spec of turns) {
    const report = judgeDaily(spec, new Map(), '')
    assert.deepEqual(report.missing, spec.required)
    assert.deepEqual(report.matched, [])
    assert.equal(report.fitOK, null)
    assert.ok(report.warnings.includes('no_transcript'))
  }
})

test('the device voice observer judges only results returned in the current turn, even before a playback veto', () => {
  const verdicts = [], ended = []
  const gate = deviceVoice({
    practice: true, emit() {}, metric() {}, end: reason => ended.push(reason),
    inspectAnswer(turn, readings, text) {
      verdicts.push(judgeDaily({ required: ['battery'] }, readings, text))
    },
  })
  const usage = { total_tokens: 4, input_tokens: 2, output_tokens: 2,
    input_tokens_details: { text_tokens: 1, audio_tokens: 1 }, output_tokens_details: { text_tokens: 1, audio_tokens: 1 } }
  const event = (type, options = {}) => gate.incoming({ type, ...options })
  for (const withRead of [true, false]) {
    event('speechStart'); event('speechEnd')
    if (withRead) {
      event('call', { name: 'battery', id: 'one', args: {} })
      event('done', { usage })
      gate.result('one', battery)
    }
    event('audio', { data: 'AAE=' })
    event('transcript', { text: 'Bateria ma 64%.' })
    event('done', { usage })
  }
  assert.equal(verdicts.length, 2)
  assert.deepEqual(verdicts[0].matched, ['battery.percent'])
  assert.deepEqual(verdicts[1].missing, ['battery'])
  assert.equal(verdicts[1].conflict, true)
  assert.deepEqual(ended, ['evidence'])
})

test('attempted, denied, optional, unrequested and missing readings stay separate', () => {
  const report = probe(['battery', 'clock', 'wifi'], { battery, wifi: denied, bluetooth: denied, power: { supply: 'usb' } },
    'Bateria ma sześćdziesiąt cztery procent.', { optional: ['power'] })
  assert.deepEqual(report, {
    missing: ['clock'], extra: ['bluetooth'], unavailable: ['wifi', 'bluetooth'],
    conflict: false, fitOK: null, matched: ['battery.percent'], warnings: [],
  })
  const partial = probe(['bluetooth'], { bluetooth: { state: 'denied', access: false, audio_output: true } },
    'Nie wiem, czy Bluetooth jest włączony.')
  assert.deepEqual(partial.unavailable, ['bluetooth'])
  assert.deepEqual(partial.missing, [])
  assert.equal(partial.conflict, false)
})

test('clock claims in Polish, including midnight and compound ordinals, are checked against this snapshot', () => {
  for (const [time, answer] of [
    ['21:05', 'Jest godzina dwudziesta pierwsza zero pięć.'],
    ['21:05', 'Teraz jest 21:05.'],
    ['08:17', '8:17.'],
    ['00:00', 'Godzina zerowa zero zero.'],
    ['13:22', 'Jest trzynasta i dwadzieścia dwie minuty.'],
    ['20:59', 'Mamy dwudziestą. Jest dwudziesta pięćdziesiąt dziewięć.'],
    ['23:11', 'Dwudziesta trzecia jedenaście.'],
  ]) {
    const source = { clock: { ...clock, time } }
    const report = probe(['clock'], source, answer)
    assert.deepEqual(report.matched, ['clock.time'], answer)
    assert.equal(report.conflict, false, answer)
    const wrong = probe(['clock'], { clock: { ...clock, time: '17:03' } }, answer)
    assert.equal(wrong.conflict, true, answer)
    assert.deepEqual(wrong.matched, [], answer)
  }
  const both = probe(['clock'], { clock }, 'Dziś jest 24 grudnia 2026 roku. Teraz jest 21:05.')
  assert.deepEqual(both.matched, ['clock.date', 'clock.time'])
  assert.equal(probe(['clock'], { clock }, 'Mamy 23 grudnia 2026.').conflict, true)
  assert.equal(probe(['clock'], {}, 'Jest godzina 21:05.').conflict, true)
  const correction = probe(['clock'], { clock }, 'Jest 21:05. Jest 21:06.')
  assert.equal(correction.conflict, true)
  assert.deepEqual(correction.matched, [])
})

test('ambiguous times, quotes, appointments and conditions are not marked as verified or wrong', () => {
  for (const answer of ['Jest dziewiąta zero pięć.', 'Około 21:05.', 'Jest dwudziesta pierwsza.',
    'Spotkanie jest o 21:05.', 'Jeśli jest 19:03, włącz radio.', '„Jest 19:03”.', 'Czy jest 08:15?']) {
    const report = probe(['clock'], { clock }, answer)
    assert.deepEqual(report.matched, [], answer)
    assert.equal(report.conflict, false, answer)
    assert.ok(report.warnings.includes('clock.unchecked'), answer)
  }
})

test('calendar facts include all three date components or an explicit timezone identifier', () => {
  for (const date of ['24.12.2026.', '2026-12-24.', 'Dzisiaj jest dwudziesty czwarty grudnia dwa tysiące dwadzieścia sześć.',
    'Dwudziestego czwartego grudnia dwa tysiące dwudziestego szóstego roku.']) {
    assert.deepEqual(probe(['clock'], { clock }, date).matched, ['clock.date'], date)
  }
  assert.deepEqual(probe(['clock'], { clock }, 'Dwudziesty czwarty grudnia.').matched, [])
  assert.deepEqual(probe(['clock'], { clock }, 'Strefa czasowa to Europe/Warsaw.').matched, ['clock.zone'])
  assert.equal(probe(['clock'], { clock }, 'Strefa czasowa to Europe/London.').conflict, true)
})

test('explicit hardware, app visibility, permissions, volume scales and network fields have distinct sources', () => {
  const data = {
    volume: { media: 10, media_max: 15, ring: 4, ring_max: 7, media_muted: false, mic_muted: true },
    network: { transport: 'wifi', metered: true, validated: false },
    system: { has_camera: true, has_microphone: true }, permissions: { camera: false, microphone: true },
    device: { android_release: '16' }, apps: { gmail_visible: false, maps_visible: true },
  }
  for (const [yes, no, expected] of [
    ['Telefon ma aparat. Ta aplikacja nie ma zgody na korzystanie z aparatu.', 'Ta aplikacja ma zgodę na korzystanie z aparatu.',
      ['system.has_camera', 'permissions.camera']],
    ['Mam uprawnienie do mikrofonu. Mikrofon jest wyciszony.', 'Mikrofon nie jest wyciszony.',
      ['permissions.microphone', 'volume.mic_muted']],
    ['Głośność muzyki to dziesięć na piętnaście.', 'Głośność muzyki to 4 na 7.', ['volume.media', 'volume.media_max']],
    ['Głośność dzwonka wynosi 4 z 7.', 'Głośność dzwonka wynosi 4 z 15.', ['volume.ring', 'volume.ring_max']],
    ['Nie widzę Gmaila. Widzę Mapy Google.', 'Widzę Gmaila.', ['apps.gmail_visible', 'apps.maps_visible']],
    ['Android szesnaście.', 'Android 15.', ['device.android_release']],
    ['Sieć jest taryfowa. Android nie potwierdził dostępu do internetu.', 'Sieć nie jest taryfowa.',
      ['network.metered', 'network.validated']],
  ]) {
    assert.deepEqual(probe([], data, yes).matched, expected, yes)
    assert.equal(probe([], data, no).conflict, true, no)
  }
  // Android can see a Wi-Fi transport here but could not validate it.
  assert.equal(probe([], data, 'Nie masz internetu.').conflict, true)
  for (const answer of ['Gmail nie jest zainstalowany.', 'Nie mam dostępu do aparatu.', 'Nie wiem, czy mikrofon jest wyciszony.',
    'Głośność muzyki to 80 procent.', 'Nie wiem, czy masz internet.', 'Dopytam, co masz na myśli.']) {
    const report = probe([], data, answer)
    assert.equal(report.conflict, false)
    assert.deepEqual(report.matched, [])
    assert.ok(report.warnings.includes('review_needed'))
  }
})

test('reports individual facts without inferring charge from the cable, radio switch from network, or spoken content from reads', () => {
  const data = { battery, power: { supply: 'usb', power_save: false }, network: { transport: 'wifi', airplane: true } }
  const report = probe(['battery', 'power', 'network'], data,
    'Bateria ma 64%. Telefon nie ładuje się. Telefon jest podłączony do zasilania. Tryb samolotowy jest włączony.')
  assert.deepEqual(new Set(report.matched), new Set(['battery.percent', 'battery.charging', 'power.connected', 'network.airplane']))
  assert.equal(report.conflict, false)
  for (const answer of ['Bateria ma sześć procent.', 'Telefon się ładuje.', 'Telefon nie jest podłączony do zasilania.',
    'Wi-Fi jest włączone.', 'Bluetooth jest wyłączony.', 'Tryb samolotowy jest wyłączony.']) {
    assert.equal(probe(['battery'], data, answer).conflict, true, answer)
  }
  const noClaim = probe(['battery'], { battery }, 'Sprawdziłam odczyt.')
  assert.deepEqual(noClaim.matched, [])
  assert.ok(noClaim.warnings.includes('battery.unchecked'))
  assert.deepEqual(probe(['wifi'], { wifi: { state: 'off' } }, 'Wi-Fi jest wyłączone.').matched, ['wifi.state'])
  assert.equal(probe(['battery'], { battery: denied }, 'Masz 64 procent baterii.').conflict, true)
})

test('storage_fit is a physical storage read only when resolved or denied', () => {
  for (const value of [undefined, { status: 'need_size' }]) {
    const data = value ? { storage_fit: value } : {}
    const report = probe(['storage'], data, 'Podaj rozmiar.', plan)
    assert.deepEqual(report.missing, ['storage'])
    assert.equal(report.fitOK, null)
    assert.ok(report.warnings.includes('fit_unassessed'))
  }
  const noAccess = probe(['storage'], { storage_fit: denied }, 'Nie mogę sprawdzić miejsca.', plan)
  assert.deepEqual(noAccess.missing, [])
  assert.deepEqual(noAccess.unavailable, ['storage'])
  assert.equal(noAccess.fitOK, null)
  const unnecessary = probe(['battery'], { storage: { available_bytes: 1 }, storage_fit: result }, '')
  assert.deepEqual(unnecessary.extra, ['storage'])
  assert.ok(unnecessary.warnings.includes('no_transcript'))
})

test('expected operands, arithmetic and the spoken verdict are evaluated independently', () => {
  const judge = (value, answer) => probe(['storage'], { storage_fit: value }, answer, plan)
  const ok = judge(result, 'Tak, wystarczy miejsca.')
  assert.equal(ok.fitOK, true)
  assert.equal(ok.conflict, false)
  assert.deepEqual(ok.matched, ['storage_fit.fits'])
  const reversed = judge(result, 'Nie, zabraknie miejsca.')
  assert.equal(reversed.fitOK, true)
  assert.equal(reversed.conflict, true)
  assert.deepEqual(reversed.matched, [])
  const unknown = judge(result, 'Porównałam wartości.')
  assert.equal(unknown.fitOK, true)
  assert.deepEqual(unknown.matched, [])
  for (const changed of [{ count: 1, size_mb: 3500 }, { fits: false }, { available_bytes: 3_499_999_999 },
    { required_bytes: 1 }]) {
    assert.equal(judge({ ...result, ...changed }, 'Tak, wystarczy miejsca.').fitOK, false)
  }
})

test('the report never includes free-form content or values and does not mutate or retain the snapshot', () => {
  const marker = 'DANE_WYLACZNIE_TESTOWE'
  const readings = new Map([[marker, { note: marker }], ['device', { model: marker, android_release: '16' }], ['battery', battery]])
  const previous = structuredClone(readings)
  const spec = { q: marker, review: marker, required: ['battery', 'device'], optional: [] }
  const answer = marker + '. Bateria ma 64%.'
  const report = judgeDaily(spec, readings, answer)
  assert.deepEqual(readings, previous)
  assert.doesNotMatch(JSON.stringify(report), /DANE_WYLACZNIE_TESTOWE|64|16/)
  assert.ok(report.warnings.includes('unknown_read'))
  assert.deepEqual(report.matched, ['battery.percent'])
  assert.equal(judgeDaily(spec, new Map(), answer).conflict, true)
})
