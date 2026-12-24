import { spokenMinutes } from './time-plan.mjs'
import { spokenLevel } from './scale-plan.mjs'

// Keep the sign and every intermediate result. Never equate a decimal,
// percentage, range or a silently clipped value to the expected integer.
export function scaleMatches(summary, text) {
  if (typeof text === 'string' && text.length <= 1024) text = text.replaceAll('−', '-')
  if (typeof text !== 'string' || text.length > 1024 ||
      /\d[.,:]\s*\d|\d\s*[-–—]\s*\d|\p{L}\d|\d\p{L}|(?<!\d)0\d/u.test(text)) return false
  const expanded = text.replace(/-?\d+/gu, token => {
    const value = Number(token)
    return value >= -10000 && value <= 20000 && token !== '-0' ? spokenLevel(value) : '#'
  })
  return planMatches(summary, expanded)
}

// The same small vocabulary covers the parts of all compound numbers in
// the planner. Keep mixed fragments such as "dwadzieścia, 2" ambiguous.
const numeral = new Set(['zero', 'jeden'])
for (const [unit, count] of [[1, 19], [10, 9], [100, 9], [1000, 5]]) {
  for (let i = 1; i <= count; i++) {
    for (const word of spokenMinutes(i * unit).split(' ').slice(0, -1)) numeral.add(word)
  }
}

// The planner produces single-word task names and whole minutes. Expand only
// an explicit minute quantity, never a free-standing number or a task label.
function canonical(value) {
  if (typeof value !== 'string' || value.length > 1024 || !value.isWellFormed()) return null
  const phrase = value.normalize('NFC').toLowerCase().replace(/[ \t\r\n\u00a0\u202f]+/gu, ' ')
    .replace(/ [—–] (?=\p{L})/gu, ' ').replace(/(\d)(?=min)/gu, '$1 ')
  // Keep signs, fractions, ranges, percentages and altered units out rather
  // than stripping them as punctuation. Only Polish letters enter a label.
  if (/[^a-ząćęłńóśźż\d .,;:!?…„”«»“"()]/u.test(phrase) || /\d[.,:]\s*\d/u.test(phrase)) return null
  const words = phrase.match(/[a-ząćęłńóśźż\d]+/gu)
  if (!words) return null
  const out = []
  for (let i = 0; i < words.length; i++) {
    const word = words[i]
    if (!/\d/u.test(word)) {
      out.push(word)
      continue
    }
    if (numeral.has(words[i - 1]) || !/^(?:0|[1-9]\d{0,3})$/u.test(word) || Number(word) > 5760) return null
    const spoken = spokenMinutes(Number(word))
    const unit = words[++i]
    if (unit !== 'min' && unit !== spoken.split(' ').at(-1)) return null
    out.push(spoken)
  }
  return out.join(' ')
}

export function planMatches(summary, transcript) {
  const expected = canonical(summary)
  return expected !== null && expected === canonical(transcript)
}

// These broader forms are only for spotting an omitted tool call. They do
// not relax the literal comparison above when the planner returned a result.
function clauseWords(clause) {
  return (clause.match(/\p{L}+|\d+/gu) ?? [])
    .map(w => /^(?:min|minut(?:a|y|ę|ą|om|ami|ach)?|minucie|kwadrans(?:a|ie|em|ów)?)$/u.test(w) ? 'minut' : w)
    .join(' ').replace(/(?:^| )(?:tym|każdym|kolejnym|następnym|innym) razem(?= |$)/gu, ' ').trim()
}

function directSum(clause) {
  const match = /^(?:przy tych założeniach )?(?:razem|łącznie|w sumie|suma(?: czasów)?)(?: to| wynosi| daje| zajmie)? (.+) minut$/u.exec(clause)
  return !!match && (/^\d+$/u.test(match[1]) || match[1].split(' ').every(w => numeral.has(w)))
}

// Without a tool result, block a narrow set of explicit scheduling claims.
// Questions, quoted examples and ordinary waiting instructions lack evidence
// of a proposed schedule. This is not a classification of user requests.
function assertions(text) {
  if (typeof text !== 'string' || text.length > 8192) return []
  return text.normalize('NFKC').toLowerCase().replace(/\p{Cf}/gu, '')
    .replace(/„[^”“]*[”“]|«[^»]*»|"[^"]*"|“[^”]*”/gu, ' ')
    .split(/(?<=[.!?;])/u)
    .filter(s => !s.includes('?') && !/^\s*(?:czy |ile |jak |o której |kiedy )/u.test(s))
}

// Only an explicit simulated level or a sequence of movements with a
// numeric outcome. A live reading or a suggestion is not a simulation.
export function scaleMissing(text) {
  const line = assertions(text).map(clauseWords).join(' ')
  const movement = /(?:^| )(?:po (?:pierwszym|drugim|trzecim|ostatnim) (?:kroku|ruchu|ściszeniu|podgłośnieniu)|w symulacji|po korekcie) /u
  const result = /(?:^| )(?:poziom (?:to |wynosi |wyniesie |będzie )?|(?:otrzymasz|wyjdzie|zostanie|wynik to|wynikiem jest) )(\p{L}+|\d+)(?: |$)/u.exec(line)
  return movement.test(line) && !!result && (/^\d+$/u.test(result[1]) || numeral.has(result[1]))
}

export function planMissing(text) {
  const statements = assertions(text)
  const clauses = statements.flatMap(s => s.split(/,(?!\d)/u)).map(clauseWords).filter(Boolean)
  const line = ' ' + clauses.join(' ') + ' '
  const minutes = line.match(/ minut(?= )/gu)
  if (!minutes) return false
  if (/ (?:bateri\p{L}*|ładowan\p{L}*|akumulator\p{L}*) /u.test(line) &&
      !/ (?:budżet\p{L}*|plan|do wyjścia|rezerw\p{L}*) /u.test(line)) return false
  if (clauses.some(directSum)) return true
  const order = / (?:najpierw|zacznij|w pierwszej kolejności|na początek|pobierz|zrób|wykonaj) .+? (?:potem|następnie|później|na koniec|na końcu|w drugiej kolejności) /u.test(line)
  const result = / (?:razem|łącznie|w sumie|suma|zapas(?:u|em)?|rezerw[ayęą]|zostan\p{L}*|zostaj\p{L}*|pozostan\p{L}*|pozostaj\p{L}*|przekroczenie|zabraknie|brakuje) /u.test(line)
  if (order && (result || (minutes.length >= 2 && / (?:zajmie|zabierze|potrwa) /u.test(line)))) return true
  if (/ (?:plan to|plan jest niewykonalny) /u.test(line) && result) return true
  if (/ (?:razem|łącznie|w sumie) /u.test(line) && / (?:ponad limit|zapas to|minut zapasu|minut rezerwy|rezerwa jest) /u.test(line)) return true
  const budget = / (?:masz|mamy|dysponujesz|w ciągu|do wyjścia|do dyspozycji|dostępny czas|budżet\p{L}*|przy|w|we|z) (?:[\p{L}\d]+ ){0,6}minut /u.test(line)
  const fits = / (?:zmieści|zmieszczą|zmieścisz|zdążysz|zdążymy|dasz radę|(?:wy)?starczy (?:czasu )?na|plan jest (?:nie)?wykonalny|przekroczysz budżet) /u.test(line)
  return budget && fits
}
