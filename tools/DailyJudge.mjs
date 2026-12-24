import { deviceConflict } from '../bridge/audio-proof.mjs'
import { deviceReadNames } from '../bridge/device-registry.mjs'

// An offline check of the facts actually returned to the model in one turn.
// Never use the question or review notes as evidence, or return any free text.
const physical = new Set([...deviceReadNames, 'screen', 'mailbox'])
const positive = n => Number.isSafeInteger(n) && n > 0
const failed = v => v?.unavailable !== undefined
const pad = n => String(n).padStart(2, '0')
const units = ('zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście ' +
  'dwanaście trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście').split(' ')
const tens = ['dwadzieścia', 'trzydzieści', 'czterdzieści', 'pięćdziesiąt']
const numbers = new Map(units.map((w, i) => [w, i]))
for (let n = 20; n < 60; n++) {
  const word = tens[Math.floor(n / 10) - 2] + (n % 10 ? ' ' + units[n % 10] : '')
  numbers.set(word, n)
}
const hours = ('zerowa pierwsza druga trzecia czwarta piąta szósta siódma ósma dziewiąta dziesiąta ' +
  'jedenasta dwunasta trzynasta czternasta piętnasta szesnasta siedemnasta osiemnasta dziewiętnasta dwudziesta').split(' ')
for (let h = 1; h <= 3; h++) hours.push('dwudziesta ' + hours[h])
const months = 'stycznia lutego marca kwietnia maja czerwca lipca sierpnia września października listopada grudnia'.split(' ')
const ordinals = new Map()
const first = 'zerowy pierwszy drugi trzeci czwarty piąty szósty siódmy ósmy dziewiąty'.split(' ')
for (let n = 1; n < 60; n++) {
  const ordinal = n < 10 ? first[n] : n < 20 ? hours[n].slice(0, -1) + 'y' :
    ['dwudziesty', 'trzydziesty', 'czterdziesty', 'pięćdziesiąty'][Math.floor(n / 10) - 2] +
      (n % 10 ? ' ' + first[n % 10] : '')
  ordinals.set(ordinal, n)
  ordinals.set(ordinal.split(' ').map(w => w.replace(/y$/u, '') + 'ego').join(' '), n)
}

function dateClaim(line) {
  const source = line.replace(/^(?:(?:dziś|dzisiaj|jest|mamy) ){1,3}/u, '').replace(/ roku$/u, '')
  if (/^\d{4}-\d{2}-\d{2}$/u.test(source)) return source
  const dots = /^(\d{1,2})\.(\d{1,2})\.(\d{4})$/u.exec(source)
  if (dots) return [dots[3], pad(dots[2]), pad(dots[1])].join('-')
  const words = source.split(' ')
  const at = words.findIndex(w => months.includes(w))
  if (at < 1 || at > 2) return
  const day = /^\d{1,2}$/u.test(words[0]) && at === 1 ? Number(words[0]) : ordinals.get(words.slice(0, at).join(' '))
  const year = words.slice(at + 1).join(' ')
  const suffix = year.replace(/^dwa tysiące /u, '')
  const fullYear = /^\d{4}$/u.test(year) ? Number(year) :
    suffix !== year ? 2000 + (numbers.get(suffix) ?? ordinals.get(suffix)) : undefined
  if (day > 0 && day <= 31 && fullYear) return [fullYear, pad(months.indexOf(words[at]) + 1), pad(day)].join('-')
}

function timeClaim(line, expected) {
  const source = line.replace(/^(?:(?:jest|teraz|obecnie|aktualnie|godzina|mamy|dokładnie) ){1,4}/u, '')
  if (!expected && source === line) return
  const digits = /^([01]?\d|2[0-3]):([0-5]\d)$/u.exec(source)
  if (digits) return { value: pad(digits[1]) + ':' + digits[2] }
  // Longer hour names precede shorter ones. No guess about missing minutes.
  for (let h = 23; h >= 0; h--) {
    if (!source.startsWith(hours[h] + ' ')) continue
    const rest = source.slice(hours[h].length + 1).replace(/^i /u, '').replace(/ minut(?:a|y)?$/u, '')
    const words = rest.replace(/^zero /u, '').replace(/\bdwie$/u, 'dwa').replace(/\bjedna$/u, 'jeden')
    const minute = numbers.get(words)
    if (minute === undefined || (rest.startsWith('zero ') && minute > 9)) return
    return { value: pad(h) + ':' + pad(minute), halfDay: h > 0 && h <= 12 }
  }
}

function clauses(text) {
  return text.normalize('NFKC').toLowerCase().replace(/\p{Cf}/gu, '')
    .replace(/„[^”“]*[”“]|«[^»]*»|"[^"]*"|“[^”]*”/gu, ' cytat ')
    .split(/(?<=[!?])|[;!]|\.(?!\d)/u)
    .filter(s => !s.includes('?') &&
      !/(?:^|[\s,])(?:jeśli|jeżeli|gdy\p{L}*|kiedy|załóż\p{L}*|przykład\p{L}*|cytat|czy|zwykle|może|chyba|około)(?!\p{L})/u.test(s))
    .flatMap(s => s.split(/,(?!\d)| (?:a|ale|oraz) | i (?=(?:bateria|telefon|godzina|urządzenie|aplikacja|mikrofon) )/u))
    .map(s => s.trim().replace(/\s+/gu, ' ').replace(/^(?:a |ale |oraz )/u, ''))
}

// Index positions are comparable only on the same scale. Visibility is not
// installation, a hardware feature is not permission, and USB is not charge.
function otherClaims(line, readings, compare) {
  function check(name, field, value) {
    compare(name + '.' + field, value, readings.get(name)?.[field])
  }
  const scale = /^głośność (multimediów|muzyki|dzwonka|alarmu|budzika) (?:to |wynosi |jest ustawiona na )?([\p{L}\d ]{1,28}) (?:na|z) ([\p{L}\d ]{1,28})$/u.exec(line)
  if (scale) {
    const level = word => /^\d+$/u.test(word) ? Number(word) : numbers.get(word)
    const field = ['muzyki', 'multimediów'].includes(scale[1]) ? 'media' : scale[1] === 'dzwonka' ? 'ring' : 'alarm'
    if ([scale[2], scale[3]].every(s => Number.isInteger(level(s)))) {
      check('volume', field, level(scale[2]))
      check('volume', field + '_max', level(scale[3]))
    }
  }
  const mute = /^(multimedia|muzyka|mikrofon) (nie )?(?:są|jest) wyciszon[aye]$/u.exec(line)
  if (mute) check('volume', mute[1] === 'mikrofon' ? 'mic_muted' : 'media_muted', !mute[2])
  const hardware = /^(?:telefon|urządzenie) (nie )?ma (aparatu?|mikrofonu?|lampę błyskową|lampy błyskowej|nfc)$/u.exec(line)
  if (hardware) {
    const field = hardware[2].startsWith('aparat') ? 'has_camera' : hardware[2].startsWith('mikrofon') ?
      'has_microphone' : hardware[2] === 'nfc' ? 'has_nfc' : 'has_flash'
    check('system', field, !hardware[1])
  }
  const permission = /^(?:(?:accessos|aplikacja accessos|ta aplikacja|moja aplikacja) )?(nie )?mam? (?:uprawnieni[ae]|uprawnień|zgod[ęy]|pozwoleni[ae]) (?:do|na korzystanie z) (aparatu|mikrofonu|lokalizacji|kontaktów)$/u.exec(line)
  if (permission) {
    const field = { aparatu: 'camera', mikrofonu: 'microphone', lokalizacji: 'location', kontaktów: 'contacts' }
    check('permissions', field[permission[2]], !permission[1])
  }
  const visible = /^(nie )?widzę (gmaila?|mapy google|map google)$/u.exec(line)
  if (visible) check('apps', visible[2].startsWith('gmail') ? 'gmail_visible' : 'maps_visible', !visible[1])
  const release = /^(?:android(?: w wersji)?|wersja androida to) ([\p{L}\d ]+)$/u.exec(line)
  if (release && (/^\d+$/u.test(release[1]) || numbers.has(release[1]))) {
    check('device', 'android_release', String(numbers.get(release[1]) ?? release[1]))
  }
  const metered = /^(?:połączenie|sieć) (nie )?jest taryfow[ae]$/u.exec(line)
  if (metered && readings.get('network')?.transport !== 'none') check('network', 'metered', !metered[1])
  const internet = /^android (nie )?(?:potwierdza|potwierdził) dostępu? do internetu$/u.exec(line)
  if (internet) check('network', 'validated', !internet[1])
}

function compareFit(expected, fit, warn) {
  if (!expected) return null
  if (!fit || failed(fit) || fit.status !== 'ok') {
    warn('fit_unassessed')
    return null
  }
  if (fit.count !== expected.count || fit.size_mb !== expected.size_mb) {
    warn('fit_operands')
    return false
  }
  const bytes = fit.count * fit.size_mb * 1_000_000
  if (!positive(bytes) || !positive(fit.count) || !positive(fit.size_mb) ||
      !Number.isSafeInteger(fit.available_bytes) || fit.available_bytes < 0 ||
      fit.required_bytes !== bytes || fit.fits !== (bytes <= fit.available_bytes)) {
    warn('fit_arithmetic')
    return false
  }
  return true
}

export function judgeDaily(spec, readings, text) {
  const warnings = new Set(), matched = new Set(), seen = new Set(), denied = new Set()
  const warn = code => warnings.add(code)
  const required = new Set(spec.required.filter(k => physical.has(k)))
  const allowed = new Set([...required, ...(spec.optional ?? [])])
  const fit = readings.get('storage_fit')
  for (const [name, value] of readings) {
    if (name === 'time_plan' || name === 'scale_plan') continue // Local computation, never a phone sensor.
    let sensor = name
    if (name === 'storage_fit') {
      if (!failed(value) && !(value?.status === 'ok' && positive(value.size_mb) && positive(value.count))) continue
      sensor = 'storage'
    }
    if (!physical.has(sensor)) { warn('unknown_read'); continue }
    seen.add(sensor)
    if (failed(value) || (sensor === 'bluetooth' && ['denied', 'unknown', 'unsupported'].includes(value?.state))) {
      denied.add(sensor)
    }
  }
  const missing = [...required].filter(k => !seen.has(k))
  const extra = [...seen].filter(k => !allowed.has(k))
  const fitOK = compareFit(spec.fit, fit, warn)
  const valid = typeof text === 'string' && text.length <= 8192 && text.trim() && text.isWellFormed()
  if (!valid) warn('no_transcript')
  let conflict = valid && deviceConflict(text, readings)
  // Removing one actual source is enough to identify an otherwise supported
  // claim in the existing guard. Never invent a substitute reading.
  if (conflict) warn('device_conflict')
  else if (valid) for (const [name, field] of [
    ['battery', 'battery.percent'], ['wifi', 'wifi.state'],
    ['bluetooth', 'bluetooth.state'], ['power', 'power.connected'],
  ]) {
    if (!seen.has(name) || denied.has(name)) continue
    const others = new Map(readings)
    others.delete(name)
    if (deviceConflict(text, others)) matched.add(field)
  }
  const disputed = new Set()
  function compare(field, spoken, observed) {
    if (spoken === observed) matched.add(field)
    else {
      conflict = true
      disputed.add(field)
      warn(field + (observed === undefined ? '.unsupported' : '.conflict'))
    }
  }
  const clock = readings.get('clock')
  for (const line of valid ? clauses(text) : []) {
    const time = timeClaim(line, required.has('clock'))
    if (time) {
      const actual = clock?.time
      if (time.halfDay && actual?.slice(2) === time.value.slice(2) &&
          Math.abs(Number(time.value.slice(0, 2)) - Number(actual.slice(0, 2))) === 12) {
        warn('clock_ambiguous')
      } else compare('clock.time', time.value, actual)
    }
    const date = dateClaim(line)
    if (date) compare('clock.date', date, clock?.date)
    const zone = /^strefa czasowa (?:telefonu )?to ([a-z_]+\/[a-z_]+)$/u.exec(line)
    if (zone) compare('clock.zone', zone[1], clock?.zone?.toLowerCase())
    otherClaims(line, readings, compare)
    const charge = /^(?:bateria|telefon|urządzenie) (?:się )?(nie )?(?:ładuje(?: się)?|jest ładowan[aye])$/u.exec(line)
    if (charge) compare('battery.charging', !charge[1], readings.get('battery')?.charging)
    const toggle = /^(tryb samolotowy|oszczędzanie energii|tryb oszczędzania energii) (?:jest )?(w|wy)łączon[ye]$/u.exec(line)
    if (toggle) {
      const airplane = toggle[1] === 'tryb samolotowy'
      compare(airplane ? 'network.airplane' : 'power.power_save', toggle[2] === 'w',
        airplane ? readings.get('network')?.airplane : readings.get('power')?.power_save)
    }
    if (fitOK) {
      if (/^(?:wystarczy miejsca|miejsc[ae] wystarczy|zmie(?:ści|szczą) się)$/u.test(line)) compare('storage_fit.fits', true, fit.fits)
      if (/^(?:zabraknie miejsca|nie wystarczy miejsca|nie zmie(?:ści|szczą) się)$/u.test(line)) compare('storage_fit.fits', false, fit.fits)
    }
  }
  for (const field of disputed) matched.delete(field)
  if (!matched.size && !conflict && valid) warn('review_needed')
  for (const name of required) {
    if (!seen.has(name) || denied.has(name)) continue
    if (![...matched].some(k => k.startsWith(name + '.') || (name === 'storage' && k === 'storage_fit.fits'))) {
      warn(name + '.unchecked')
    }
  }
  return { missing, extra, unavailable: [...denied], conflict: Boolean(conflict), fitOK, matched: [...matched], warnings: [...warnings] }
}
