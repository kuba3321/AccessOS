import { hardwareConflict } from './hardware-proof.mjs'
import { networkConflict } from './network-proof.mjs'
import { privateAudioConflict } from './private-audio-proof.mjs'
import { dndConflict } from './dnd-proof.mjs'

// Narrow checks on the model's Polish transcript. The session owner supplies
// fresh observations for this utterance only. Never infer a tool request,
// the actual sound or an observation from the transcript.
const small = ('zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście ' +
  'dwanaście trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście').split(' ')
const tens = 'dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt osiemdziesiąt dziewięćdziesiąt'.split(' ')
const numbers = new Map([...small.map((s, i) => [s, i]), ...tens.map((s, i) => [s, 20 + i * 10]),
  ['sto', 100], ['stu', 100], ['jedna', 1], ['dwie', 2]])
for (const [i, form] of ('zera jednym dwóch trzech czterech pięciu sześciu siedmiu ośmiu dziewięciu ' +
  'dziesięciu jedenastu dwunastu trzynastu czternastu piętnastu szesnastu siedemnastu osiemnastu dziewiętnastu ' +
  'dwudziestu trzydziestu czterdziestu pięćdziesięciu sześćdziesięciu siedemdziesięciu osiemdziesięciu dziewięćdziesięciu')
  .split(' ').entries()) numbers.set(form, i < 20 ? i : 20 + (i - 20) * 10)

function spellings(words) {
  const result = []
  for (let i = 0; i < words.length; i++) {
    let number = numbers.get(words[i])
    const unit = numbers.get(words[i + 1])
    if (number >= 20 && number < 100 && unit >= 1 && unit <= 9) {
      number += unit
      i++
    }
    result.push(number ?? words[i])
  }
  return result.join(' ')
}

const percentage = /(?:^| )(\d+(?:[.,]\d+)?) *(?:%|proc(?:ent(?:a|y|ów|ach|ami|om)?)?(?!\p{L}))/gu
// Keep the link local. A second percentage in the same sentence can describe
// volume, storage or a future target. A bare percentage has no proven subject.
const subject = /(?:^| )(?:bateria|baterii|akumulator|akumulatora|akumulatorze|naładowan(?:a|y|e|ie|ia))(?: (?:telefonu|telefonie|urządzenia|urządzeniu|twoim|pana|teraz|obecnie|aktualnie|w tej chwili|jeszcze|dokładnie|już|tylko|jest|wynosi|to|ma|masz|wskazuje|pokazuje|pozostało|zostało|na|do|poziomu|poziomie|w|naładowan[aye])){0,8}$/u
const following = /^(?:baterii|akumulatora|naładowania)(?: |$)/u
const observation = /(?:^| )(?:masz|ma|jest|to|pozostał[oy]?|został[oy]?|wskazuje|pokazuje|wynosi|aktualnie|teraz|obecnie|w tej chwili)(?: (?:ci|panu|jeszcze|już|tylko|dokładnie|teraz|obecnie|aktualnie)){0,4}$/u
const conditional = /(?:^| )(?:jeśli|jeżeli|gdy\p{L}*|kiedy|załóż\p{L}*|wyobraź\p{L}*|przypuść\p{L}*|hipotetycz\p{L}*|przykład\p{L}*)(?: |$)/u
const uncertain = /(?:^| )(?:by|może|zostanie|wczoraj|wcześniej|przedtem|zwykle|około|ponad|prawie|poniżej|powyżej|przy|niż|między|od|próg|progu|słuchawek|zegarka|laptopa|cytat|czy|nie)(?: |$)/u
const otherContext = /(?:^| )(?:mogł|będ|był|miał|powinn|spad|osiąg|poprzedni|zuży|brakuj|oszczęd|kondycj|żywotnoś|pojemnoś|limit|alert|alarm|powiadom|słuchaw|zegark|powerbank|tablet|laptop)/u
const alternative = /^(?:baterii |akumulatora |naładowania )?(?:do pełna|do pełnego|do \d|lub |albo |czy |na godzinę|na dobę|wystarczy|odpowiada|jeśli|jeżeli|gdy|na przykład)/u

function statements(text) {
  if (typeof text !== 'string' || text.length > 8192) return []
  const normalized = text.normalize('NFKC').toLowerCase().replace(/\p{Cf}/gu, '')
    .replace(/„[^”“]*[”“]|«[^»]*»|"[^"]*"|“[^”]*”/gu, ' cytat ')
    .replace(/(\d)\s*[-–—]\s*(?=\d)/gu, '$1 do ')
  return normalized.split(/(?<=[!?;])|\.(?!\d)/u).filter(s => !s.endsWith('?'))
}

export function batteryConflict(text, reading) {
  const actual = reading && !Object.hasOwn(reading, 'unavailable') && Number.isInteger(reading.percent) &&
    reading.percent >= 0 && reading.percent <= 100 ? reading.percent : undefined
  for (const sentence of statements(text)) {
    // Keep punctuation-free speech, decimal fractions and compound numerals.
    const words = sentence.match(/\d+(?:[,.]\d+)?|\p{L}+|%/gu)
    if (!words) continue
    const line = spellings(words)
    let start = 0
    let hypothetical = false
    for (const match of line.matchAll(percentage)) {
      const prefix = line.slice(start, match.index).trim()
      hypothetical ||= conditional.test(prefix)
      // Negation of a different observation ("nie ma sieci, a bateria ma ...")
      // must not suppress a new explicit claim. Keep the scope of a hypothetical.
      const before = prefix.split(/ (?:a|ale|natomiast|jednak|zaś) (?=(?:twoja |teraz |obecnie |aktualnie )?(?:bateria|akumulator|stan|poziom|masz|telefon)(?: |$))/u).at(-1)
      start = match.index + match[0].length
      const after = line.slice(start, start + 80).trim()
      if (!subject.test(before) && !(following.test(after) && (!before || observation.test(before)))) continue
      if (hypothetical || uncertain.test(before) || otherContext.test(before) || alternative.test(after)) continue
      if (Number(match[1].replace(',', '.')) !== actual) return true
    }
  }
  return false
}

// Require a direct statement about a switch. Being connected to a network
// or seeing an audio output does not establish a switch position.
const switchState = /^(wifi|bluetooth) (?:(nie )?jest )?(?:teraz |obecnie |aktualnie )?(w|wy)łączon[yae]$/u
const switchFirst = /^(?:masz |jest )?(w|wy)łączon[yae] (?:jest )?(wifi|bluetooth)$/u
const externalPower = /^(?:telefon|urządzenie) (nie )?jest (?:teraz |obecnie |aktualnie )?podłączon[ye] do (?:zasilania|prądu)$/u
const fileFits = /^(?:(?:filmy?|pliki?|zdjęci[ae]) )?(?:(nie )?zmie(?:ści|szczą) się|się (nie )?zmie(?:ści|szczą))$/u
const positiveFit = /^(?:(?:wy)?starczy miejsca|miejsc[ae] (?:wy)?starczy|jest wystarczająco dużo miejsca)(?: z (?:dużym )?zapasem)?$/u
const negativeFit = /^(?:nie (?:wy)?starczy miejsca|miejsca nie (?:wy)?starczy|zabraknie miejsca|miejsca zabraknie|(?:jest )?za mało miejsca)$/u
const projectedSpace = /(?:^| )(?:po (?:ich )?(?:zapisaniu|pobraniu|skopiowaniu|instalacji)(?: \p{L}+){0,4} (?:zostanie|pozostanie|zostanie ci|będzie|to)|potrzebne miejsce to|brakujące miejsce to)(?: |$)/u
const fileUnit = /(?:^| |\d)(?:[kmgt]b|(?:kilo|mega|giga|tera)bajt\p{L}*)(?: |$)/u

function contradiction(clause, readings) {
  const state = switchState.exec(clause)
  const reverse = switchFirst.exec(clause)
  if (state || reverse) {
    const name = state ? state[1] : reverse[2]
    const on = state ? (state[3] === 'w') !== Boolean(state[2]) : reverse[1] === 'w'
    return readings.get(name)?.state !== (on ? 'on' : 'off')
  }
  const power = externalPower.exec(clause)
  if (power) {
    // Power supply and the separate battery.charging flag can disagree.
    const supply = readings.get('power')?.supply
    return power[1] ? supply !== 'battery' : !['usb', 'ac', 'wireless', 'dock', 'other'].includes(supply)
  }
  const fit = readings.get('storage_fit')
  const known = fit?.status === 'ok' && typeof fit.fits === 'boolean'
  // A raw free-space reading alone cannot support a projection about a
  // collection of files. A previous turn's calculation cannot support it either.
  if (!known && projectedSpace.test(clause) && fileUnit.test(clause)) return true
  const file = fileFits.exec(clause)
  if (file && (known || /(?:plik|film|zdjęci)/u.test(clause))) return !known || fit.fits === Boolean(file[1] || file[2])
  if (positiveFit.test(clause)) return !known || !fit.fits
  if (negativeFit.test(clause)) return !known || fit.fits
  return false
}

export function deviceConflict(text, readings) {
  if (batteryConflict(text, readings.get('battery')) || hardwareConflict(text, readings) ||
      networkConflict(text, readings) || privateAudioConflict(text, readings) || dndConflict(text, readings)) return true
  for (const sentence of statements(text)) {
    const line = sentence.replace(/wi[\s\p{Pd}]*fi/gu, 'wifi').replace(/[^\p{L}\d,]+/gu, ' ').trim()
    if (conditional.test(line.replaceAll(',', ' '))) continue
    if (readings.get('storage_fit')?.status !== 'ok' && projectedSpace.test(line) && fileUnit.test(line)) return true
    for (const part of line.split(/,| (?:a|ale|i|oraz|natomiast) /u)) {
      const clause = part.trim().replace(/^(?:a |ale |więc |teraz |obecnie |aktualnie |w (?:trybie \p{L}+|telefonie|urządzeniu) )/u, '')
      if (contradiction(clause, readings)) return true
    }
  }
  return false
}
