// Pilot guard for numeric claims in the final answer only. It never interprets
// the question, chooses tools or promotes model output to an action.
const percent = /(?<!\p{Nd})([−+-]?\p{Nd}+(?:[.,]\p{Nd}+)?)\s*(?:%|proc\b|procent(?:a|y|ów|ach|ami|om)?(?!\p{L}))/gu
const time = /(?<![\p{Nd}:])(\p{Nd}{1,2})\s*:\s*(\p{Nd}{2})(?!\p{Nd})/gu
const storage = /\p{Nd}\s*(?:gib|gb|giga(?:bajt\p{L}*)?)(?!\p{L})/u
// This pilot has zero write capabilities. A completion claim has no possible receipt.
// Conservative last line of defence for both providers, including passive voice.
const change = /(?<!\p{L})(?:doda|dopisa|zapisa|wysła|przesła|ustawi|zamówi|zmieni|zarezerwowa|zaplanowa|utworzy|wyłączy|włączy|zrobi|wykona|zapłaci|zapłac|usun(?:ię|ą|ę)|skasowa|zanotowa|przypomn)(?:[łl](?:a)?m|[łl][oa]?|n[aeoy]|on[aeoy]|łem|łam|ię|ę|to)(?!\p{L})/gu
const version = /\bandroid(?:a|zie|em)?(?:\s+(?:w\s+)?wersj[aię])?(?:\s+(?:to|jest|wynosi|numer))?\s*[:=-]?\s*(\p{Nd}+(?:\.\p{Nd}+)*)/gu
const derived = /(?:^\s*do\s*$|(?<!\p{L})(?:za |po |do pełn|gdy |jeśli |brakuj|będzie|zostanie|miną|zuży|spad|wzro|przy |przed |jutro|wczoraj|wcześniej|był))/u

// A spoken answer can spell out a battery percentage instead of using digits.
const small = ('zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście ' +
  'dwanaście trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście').split(' ')
const tens = 'dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt osiemdziesiąt dziewięćdziesiąt'.split(' ')
const cardinal = new RegExp('(?<!\\p{L})(?:(' + tens.join('|') + ')(?:\\s+(' +
  small.slice(1, 10).join('|') + '))?|sto|' + small.join('|') + ')(?!\\p{L})', 'gu')

function digits(word, ten, unit) {
  if (ten) return String((tens.indexOf(ten) + 2) * 10 + (unit ? small.indexOf(unit) : 0))
  return String(word === 'sto' ? 100 : small.indexOf(word))
}

// A duration, forecast, target or difference need not match the current value.
// In an ambiguous clause still require a fresh read, without guessing the math.
function matches(clause, pattern, observed, parse) {
  let end = 0
  for (const claim of clause.matchAll(pattern)) {
    if (observed === undefined) return false
    const before = clause.slice(end, claim.index)
    end = claim.index + claim[0].length
    if (observed === parse(claim)) continue
    if (!derived.test(before) && !/^\s+do pełn/u.test(clause.slice(end))) return false
  }
  return true
}

export function hasEvidence(answer, readings) {
  const normalized = answer.normalize('NFKC').toLowerCase().replace(/\p{Cf}/gu, '').replace(cardinal, digits)
  if (/^\s*(?:gotowe|załatwione|zrobione)(?:[.!,\s]|$)/u.test(normalized)) return false
  for (const match of normalized.matchAll(change)) {
    if (!/(?:^|\s)nie\s+$/u.test(normalized.slice(0, match.index))) return false
  }
  // File sizes and totals may be operands or derived results, e.g. two 8 GB files.
  if (storage.test(normalized) && !readings.has('storage')) return false
  for (const [, number] of normalized.matchAll(version)) {
    const release = readings.get('device')?.android_release
    if (release !== number && !release?.startsWith(number + '.')) return false
  }
  for (const clause of normalized.split(/[;!?\n]|[.,](?!\p{Nd})/u)) {
    if (!matches(clause, percent, readings.get('battery')?.percent,
      ([, number]) => Number(number.replace(',', '.')))) return false
    if (!matches(clause, time, readings.get('clock')?.time,
      ([, h, m]) => h.padStart(2, '0') + ':' + m)) return false
  }
  return true
}
