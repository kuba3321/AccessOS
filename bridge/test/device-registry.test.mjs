import test from 'node:test'
import assert from 'node:assert/strict'
import { deviceReading, deviceReadNames, deviceTools, fitRequest, fitResult } from '../device-registry.mjs'

const samples = {
  permissions: { microphone: true, network_state: true, wifi_state: true, camera: false, contacts: false, location: false },
  battery: { percent: 59, charging: false },
  storage: { available_bytes: 999_999_999, total_bytes: 1_000_000_000 },
  clock: { date: '2026-12-23', time: '18:30', zone: 'Europe/Warsaw' },
  device: { model: 'Test A', android_release: '16' },
  power: { supply: 'usb', power_save: false, interactive: true, idle: false },
  network: { transport: 'wifi', validated: true, metered: true, airplane: true },
  wifi: { state: 'enabling' },
  bluetooth: { access: false, state: 'denied', audio_output: true },
  volume: {
    media: 6, media_max: 10, ring: 0, ring_max: 0, alarm: 5, alarm_max: 5,
    ringer: 'silent', media_muted: true, mic_muted: false, dnd: 'priority',
  },
  outputs: {
    speaker: true, earpiece: true, wired: false, bluetooth: true, usb: false, hdmi: false,
    other: false, fixed_volume: true,
  },
  memory: { available_bytes: 0, total_bytes: 1_000_000_000, low: true },
  system: { sdk: 36, low_ram: false, has_camera: true, has_flash: true, has_nfc: false, has_microphone: true },
  apps: {
    gmail_visible: true, maps_visible: false, chrome_visible: false, youtube_visible: true, play_store_visible: true,
  },
}

test('only known physical names are exposed and recognized by the IPC validator', () => {
  assert.deepEqual([...deviceReadNames].sort(), Object.keys(samples).sort())
  assert.ok(Object.isFrozen(deviceReadNames))
  for (const [name, value] of Object.entries(samples)) {
    const expected = name === 'storage' ? { ...value, available_gb: 0.999, total_gb: 1 } : value
    assert.deepEqual(deviceReading(name, structuredClone(value)), expected)
  }
  for (const name of ['storage_fit', 'finish_conversation', 'ask_sol', 'read_mail', 'constructor', '__proto__', null]) {
    assert.throws(() => deviceReading(name, samples.battery))
    assert.throws(() => deviceReading(name, { unavailable: 'unknown' }))
  }
})

test('every reading has a closed shape and only three unavailable states, without details', () => {
  for (const [name, value] of Object.entries(samples)) {
    for (const unavailable of ['denied', 'unknown', 'unsupported']) {
      assert.deepEqual(deviceReading(name, { unavailable }), { unavailable })
      assert.throws(() => deviceReading(name, { ...value, unavailable }))
    }
    for (const invalid of [null, [], 0, '', { ...value, debug: 'private' },
      { unavailable: true }, { unavailable: 'private' }, { unavailable: 'denied', details: 'info' }]) {
      assert.throws(() => deviceReading(name, invalid), name)
    }
    for (const [key, field] of Object.entries(value)) {
      const partial = { ...value }
      delete partial[key]
      assert.throws(() => deviceReading(name, partial), name + '.' + key)
      const wrongType = typeof field === 'string' ? 1 : String(field)
      assert.throws(() => deviceReading(name, { ...value, [key]: wrongType }), name + '.' + key)
    }
  }
})

test('radio access, adapter state and available audio output are distinct', () => {
  for (const state of ['on', 'off', 'enabling', 'disabling']) {
    assert.deepEqual(deviceReading('wifi', { state }), { state })
    const value = { access: true, state, audio_output: false }
    assert.deepEqual(deviceReading('bluetooth', value), value)
    assert.throws(() => deviceReading('bluetooth', { ...value, access: false }))
  }
  for (const state of ['denied', 'unsupported']) {
    const value = { access: false, state, audio_output: true }
    assert.deepEqual(deviceReading('bluetooth', value), value)
    assert.throws(() => deviceReading('bluetooth', { ...value, access: true }))
    assert.throws(() => deviceReading('wifi', { state }))
  }
  for (const access of [true, false]) {
    const value = { access, state: 'unknown', audio_output: true }
    assert.deepEqual(deviceReading('bluetooth', value), value)
  }
  assert.throws(() => deviceReading('bluetooth', { ...samples.bluetooth, state: 'connected' }))
})

test('network validation permits Wi-Fi in airplane mode, but no network has no metering or validation', () => {
  for (const transport of ['cellular', 'wifi', 'ethernet', 'vpn', 'other']) {
    const value = { ...samples.network, transport }
    assert.deepEqual(deviceReading('network', value), value)
  }
  const none = { transport: 'none', validated: false, metered: false, airplane: true }
  assert.deepEqual(deviceReading('network', none), none)
  for (const invalid of [{ validated: true }, { metered: true }, { transport: 'unknown' }]) {
    assert.throws(() => deviceReading('network', { ...none, ...invalid }))
  }
})

test('volume indices use their own scales, bounded independently of mute and ringer state', () => {
  for (const name of ['media', 'ring', 'alarm']) {
    const max = name + '_max'
    const boundary = { ...samples.volume, [name]: 10000, [max]: 10000 }
    assert.deepEqual(deviceReading('volume', boundary), boundary)
    for (const invalid of [{ [name]: -1 }, { [name]: 0.5 }, { [max]: 9999 }, { [max]: 10001 }]) {
      assert.throws(() => deviceReading('volume', { ...boundary, ...invalid }))
    }
  }
  for (const dnd of ['all', 'priority', 'none', 'alarms', 'unknown']) {
    const value = { ...samples.volume, dnd }
    assert.deepEqual(deviceReading('volume', value), value)
  }
  assert.throws(() => deviceReading('volume', { ...samples.volume, dnd: 'silent' }))
  assert.throws(() => deviceReading('volume', { ...samples.volume, ringer: 'none' }))
})

test('unknown power and system states, bogus memory sizes and invalid legacy values are rejected', () => {
  for (const supply of ['ac', 'battery', 'usb', 'wireless', 'dock', 'other']) {
    const value = { ...samples.power, supply }
    assert.deepEqual(deviceReading('power', value), value)
  }
  for (const [name, invalid] of [
    ['power', { supply: 'charging' }], ['system', { sdk: 27 }], ['system', { sdk: 1001 }],
    ['memory', { available_bytes: 1_000_000_001 }], ['memory', { total_bytes: 0 }],
    ['memory', { total_bytes: Number.MAX_SAFE_INTEGER + 1 }], ['memory', { available_bytes: NaN }],
    ['battery', { percent: 101 }], ['clock', { date: '2026-02-29' }], ['device', { model: 'a\nb' }],
    ['storage', { available_bytes: -1 }], ['storage', { available_gb: 9999 }],
  ]) assert.throws(() => deviceReading(name, { ...samples[name], ...invalid }), name)
})

test('empty capabilities do not imply consent and a computed fit requires storage', () => {
  const names = caps => deviceTools(caps).map(t => t.name).sort()
  assert.deepEqual(names(undefined), [...deviceReadNames, 'storage_fit'].sort())
  assert.deepEqual(names([]), [])
  assert.deepEqual(names(['memory', 'wifi']), ['memory', 'wifi'])
  assert.deepEqual(names(['storage']), ['storage', 'storage_fit'])
  for (const bad of [null, 'clock', {}, ['battery', 'battery'], ['storage_fit'], ['finish_conversation'],
    ['voice'], ['clock', 'constructor'], Array(1), [null]]) assert.throws(() => deviceTools(bad))
})

test('exact bytes decide fit including the one-byte boundary and zero margin', () => {
  const plan = fitRequest({ count: 3, size_mb: 500 })
  assert.deepEqual(plan, { count: 3, size_mb: 500, required_bytes: 1_500_000_000 })
  assert.deepEqual(fitRequest({ count: 3 }, { count: 9, size_mb: 500 }), plan)
  assert.deepEqual(fitRequest({ additional_count: 2 }, { count: 1, size_mb: 500 }), plan)
  assert.equal(fitRequest({ additional_count: 2 }), null)
  assert.equal(fitRequest({ count: 3 }), null)
  for (const gap of [-1, 0, 1]) {
    const result = fitResult(plan, { available_bytes: plan.required_bytes + gap })
    assert.equal(result.fits, gap >= 0)
    assert.match(result.summary, gap < 0 ? /^Nie,.*Brakuje/ : gap > 0 ? /^Tak,.*Zostanie/ : /^Tak,.*zapas/)
    assert.match(result.summary, /1,5 GB/)
  }
  assert.deepEqual(fitResult(plan, { unavailable: 'denied' }), { unavailable: 'denied' })
})

test('file count and decimal megabytes must be positive and produce an exact safe integer byte count', () => {
  for (const n of [undefined, null, 0, -1, 1.1, '1', false, Infinity, NaN, Number.MAX_SAFE_INTEGER]) {
    assert.throws(() => fitRequest({ count: n, size_mb: 1 }))
    assert.throws(() => fitRequest({ count: 1, size_mb: n }, { count: 1, size_mb: 500 }))
    assert.throws(() => fitRequest({ additional_count: n }))
  }
  for (const bad of [{}, { size_mb: 1 }, { count: 1, path: 'file' }, { count: 1e6, size_mb: 1e6 }]) {
    assert.throws(() => fitRequest(bad))
  }
})

test('a stated decimal GB size stays in its original unit until the local calculation', () => {
  for (const gb of [0.001, 1.001, 6.5, 4, 12.499]) {
    const plan = fitRequest({ count: 2, size_gb: gb })
    assert.deepEqual(plan, fitRequest({ count: 2, size_mb: Math.round(gb * 1000) }))
  }
  for (const size_gb of ['0.1', null, false, 0, NaN, 0.0007, 4.4444, -1, Infinity, 1e15])
    assert.throws(() => fitRequest({ count: 1, size_gb }))
  assert.throws(() => fitRequest({ count: 2, size_gb: 3, size_mb: 30 }))
  assert.throws(() => fitRequest({ additional_count: 2, size_gb: 3 }))
})

test('increments are exclusive and the sum must still represent a safe byte count', () => {
  const previous = { count: 2, size_mb: 1000 }
  for (const extra of [{ size_mb: 1000 }, { count: 3 }, previous, { filename: 'a' }]) {
    assert.throws(() => fitRequest({ additional_count: 1, ...extra }, previous))
  }
  assert.throws(() => fitRequest({ additional_count: 9_007_199 }, previous))
  assert.deepEqual(fitRequest({ additional_count: 9_007_197 }, previous),
    { count: 9_007_199, size_mb: 1000, required_bytes: 9_007_199_000_000_000 })
})
