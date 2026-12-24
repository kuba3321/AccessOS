import { phoneReading, tools } from './server.mjs'
import { screenReading, screenTool } from './lab-screen.mjs'

function check(ok) { if (!ok) throw new Error() }
const flag = value => typeof value === 'boolean'
const oneOf = (...choices) => value => choices.includes(value)
const integer = (min, max) => value => Number.isSafeInteger(value) && value >= min && value <= max
const radio = ['on', 'off', 'enabling', 'disabling']
const level = integer(0, 10000)
const failures = ['denied', 'unsupported', 'unknown']

// Keep physical capabilities, their public meaning and wire validators together.
// The original four readings continue to use the bridge's existing validators.
const extra = {
  power: {
    description: 'Podłączenie telefonu do zasilania i oszczędzanie energii. supply=battery oznacza własną baterię, pozostałe wartości oznaczają zasilanie zewnętrzne. Ładowanie sprawdź przez battery.',
    fields: {
      supply: oneOf('battery', 'ac', 'usb', 'wireless', 'dock', 'other'),
      power_save: flag, interactive: flag, idle: flag,
    },
  },
  network: {
    description: 'Sprawdź połączenie z internetem, aktywną sieć (np. Wi-Fi), tryb samolotowy i taryfowy transfer danych (metered). none oznacza brak widocznej sieci lub blokadę dla aplikacji. validated oznacza udaną kontrolę Androida. Brak potwierdzenia nie dowodzi awarii telefonu.',
    fields: {
      transport: oneOf('none', 'wifi', 'cellular', 'ethernet', 'vpn', 'other'),
      validated: flag, metered: flag, airplane: flag,
    },
    valid: v => v.transport !== 'none' || (!v.validated && !v.metered),
  },
  wifi: {
    description: 'Stan przełącznika Wi-Fi, w tym włączanie i wyłączanie. Samo włączenie nie potwierdza połączenia ani internetu.',
    fields: { state: oneOf(...radio) },
  },
  bluetooth: {
    description: 'Dostęp do odczytu stanu Bluetooth, stan przełącznika i dostępność wyjścia audio Bluetooth. Bez nazw i listy urządzeń. Brak uprawnień nie oznacza wyłączenia.',
    fields: { access: flag, state: oneOf(...radio, ...failures), audio_output: flag },
    valid: v => v.state === 'unknown' || v.access === radio.includes(v.state),
  },
  volume: {
    description: 'Pierwszy odczyt przy problemach z dźwiękiem. Sprawdź głośność muzyki i filmów (media), dzwonka i alarmów w osobnych skalach. Tryb dzwonka, Nie przeszkadzać, wyciszenie multimediów i mikrofonu są niezależnymi wskazaniami.',
    fields: {
      media: level, media_max: level, ring: level, ring_max: level, alarm: level, alarm_max: level,
      ringer: oneOf('normal', 'vibrate', 'silent'), media_muted: flag, mic_muted: flag,
      dnd: oneOf('all', 'priority', 'none', 'alarms', 'unknown'),
    },
    valid: v => v.media <= v.media_max && v.ring <= v.ring_max && v.alarm <= v.alarm_max,
  },
  outputs: {
    description: 'Dostępne rodzaje wyjść dźwięku i stała głośność. Nie można ustalić, którym wyjściem płynie teraz dźwięk ani czy go słychać.',
    fields: {
      speaker: flag, earpiece: flag, wired: flag, bluetooth: flag, usb: flag, hdmi: flag,
      other: flag, fixed_volume: flag,
    },
  },
  memory: {
    description: 'Pamięć operacyjna RAM w bajtach. low to sygnał niedoboru RAM z Androida. Miejsce na zdjęcia i pliki wymaga osobnego odczytu.',
    fields: { available_bytes: integer(0, Number.MAX_SAFE_INTEGER), total_bytes: integer(1, Number.MAX_SAFE_INTEGER), low: flag },
    valid: v => v.available_bytes <= v.total_bytes,
  },
  system: {
    description: 'Obsługa sprzętu telefonu (NFC, aparat, lampa błyskowa, mikrofon), poziom API Androida i klasa urządzenia z małą pamięcią. Obecność nie dowodzi włączenia ani uprawnienia.',
    fields: {
      sdk: integer(28, 1000), low_ram: flag, has_camera: flag, has_flash: flag,
      has_nfc: flag, has_microphone: flag,
    },
  },
  apps: {
    description: 'Widoczność aplikacji Gmail, Mapy, Chrome, YouTube i Sklep Play dla AccessOS. Brak widoczności nie dowodzi braku instalacji. Bez dostępu do zawartości, kont i uruchamiania.',
    fields: {
      gmail_visible: flag, maps_visible: flag, chrome_visible: flag, youtube_visible: flag, play_store_visible: flag,
    },
  },
  permissions: {
    description: 'Uprawnienia samego AccessOS do mikrofonu, stanu sieci i Wi-Fi, aparatu, kontaktów i lokalizacji. Nie sprawdza uprawnień innych aplikacji ani globalnej blokady czujników.',
    fields: { microphone: flag, network_state: flag, wifi_state: flag, camera: flag, contacts: flag, location: flag },
  },
}

export const deviceReadNames = Object.freeze([...tools.map(tool => tool.name), ...Object.keys(extra)])

export function deviceReading(name, value) {
  check(value && typeof value === 'object' && !Array.isArray(value))
  if (name === 'screen') return screenReading(value)
  check(deviceReadNames.includes(name))
  if (Object.hasOwn(value, 'unavailable')) {
    check(Object.keys(value).length === 1 && failures.includes(value.unavailable))
    return { unavailable: value.unavailable }
  }
  if (!Object.hasOwn(extra, name)) return phoneReading(name, value)
  const { fields, valid } = extra[name]
  const entries = Object.entries(fields)
  check(Object.keys(value).length === entries.length &&
    entries.every(([key, accepts]) => Object.hasOwn(value, key) && accepts(value[key])))
  if (valid) check(valid(value))
  return value
}

export function deviceTools(capabilities = deviceReadNames) {
  check(Array.isArray(capabilities) && capabilities.length <= deviceReadNames.length + 1)
  const enabled = new Set(capabilities)
  check(enabled.size === capabilities.length && [...enabled].every(name => name === 'screen' || deviceReadNames.includes(name)))
  const declarations = [
    ...tools,
    screenTool,
    ...Object.entries(extra).map(([name, { description }]) => ({ name, description })),
  ].filter(tool => enabled.has(tool.name))
  if (enabled.has('storage')) declarations.push({
    name: 'storage_fit',
    description: 'Czy pliki się zmieszczą? Podaj count i rozmiar jednej sztuki w oryginalnej jednostce. Przy dokładaniu identycznych plików do poprzedniego planu użyj wyłącznie additional_count. Wszystko oblicza narzędzie.',
    parameters: {
      type: 'object',
      properties: {
        count: { type: 'integer', description: 'Nowa łączna liczba plików. Pomiń, gdy użytkownik dodaje kolejne.' },
        size_gb: { type: 'number', description: 'Rozmiar jednego pliku w GB z dokładnością do trzech miejsc po przecinku, tylko z count. Bez przeliczania na MB.' },
        size_mb: { type: 'integer', description: 'Rozmiar jednego pliku w całych MB. Tylko z count i tylko gdy mowa o megabajtach.' },
        additional_count: { type: 'integer', description: 'Liczba dodawanych plików tego samego rozmiaru. Użyj jako jedynego argumentu bez sumowania.' },
      },
      required: [],
    },
  })
  return declarations
}

// Resolve a request during batch validation, before any device read.
export function fitRequest(args, previous) {
  const additional = Object.hasOwn(args, 'additional_count')
  const gb = Object.hasOwn(args, 'size_gb')
  const explicit = gb || Object.hasOwn(args, 'size_mb')
  check(additional ? Object.keys(args).length === 1 :
    Object.hasOwn(args, 'count') && Object.keys(args).length === (explicit ? 2 : 1))
  const positive = integer(1, Math.floor(Number.MAX_SAFE_INTEGER / 1e6))
  check(positive(additional ? args.additional_count : args.count))
  if (!explicit && previous === undefined) return null
  const count = additional ? previous.count + args.additional_count : args.count
  const size_mb = gb ? Math.round(args.size_gb * 1000) : explicit ? args.size_mb : previous.size_mb
  if (gb) check(size_mb / 1000 === args.size_gb)
  check(positive(count) && positive(size_mb))
  const required_bytes = size_mb * count * 1_000_000
  check(Number.isSafeInteger(required_bytes))
  return { count, size_mb, required_bytes }
}

function size(bytes) {
  if (bytes < 1_000_000) return 'mniej niż 1 MB'
  const mb = Math.floor(bytes / 1_000_000)
  const rounded = bytes % 1_000_000 ? 'około ' : ''
  return rounded + (mb < 1000 ? mb + ' MB' : String(mb / 1000).replace('.', ',') + ' GB')
}

export function fitResult(plan, storage) {
  if (storage.unavailable) return storage
  const { available_bytes } = storage
  const difference = available_bytes - plan.required_bytes
  const fits = difference >= 0
  const verdict = fits ? 'Tak, wystarczy miejsca.' : 'Nie, zabraknie miejsca.'
  const margin = difference === 0 ? 'Nie zostanie zapas.' :
    (fits ? 'Zostanie ' : 'Brakuje ') + size(Math.abs(difference)) + '.'
  return {
    status: 'ok', ...plan, fits, available_bytes,
    summary: verdict + ' Liczba plików łącznie to ' + plan.count + '. Potrzeba ' + size(plan.required_bytes) + '. ' + margin,
  }
}
