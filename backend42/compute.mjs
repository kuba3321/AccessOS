// A bounded language of exact fractions. No evaluation of source code or device access.
const words = 'zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście dwanaście trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście'.split(' ')
const tens = 'x x dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt osiemdziesiąt dziewięćdziesiąt'.split(' ')
const hundreds = 'x sto dwieście trzysta czterysta pięćset sześćset siedemset osiemset dziewięćset'.split(' ')

function form(n, one, few, many) {
  return n === 1 ? one : n % 10 >= 2 && n % 10 <= 4 && Math.floor(n / 10) % 10 !== 1 ? few : many
}

function count(n) {
  if (n < 20) return words[n]
  const scale = n >= 1000 ? 1000 : n >= 100 ? 100 : 10
  const head = Math.floor(n / scale)
  const top = scale === 1000 ? (head === 1 ? '' : count(head) + ' ') + form(head,'tysiąc','tysiące','tysięcy')
    : scale === 100 ? hundreds[head] : tens[head]
  return top + (n % scale ? ' ' + count(n % scale) : '')
}

function check(ok) {
  if (!ok) throw new RangeError('Outside tool contract')
}

function evaluate(expression) {
  check(typeof expression === 'string' && expression.length <= 96)
  const tokens = expression.match(/\d+(?:[.,]\d+)?|\S/g) ?? []
  let i = 0, operations = 0
  function atom() {
    const sign = tokens[i] === '-' ? (i++, -1n) : 1n
    const token = tokens[i++]
    if (token === '(') {
      const [n,d] = sum()
      check(tokens[i++] === ')')
      return [sign * n,d]
    }
    check(/^\d{1,6}(?:[.,]\d{1,6})?$/.test(token))
    const [whole,fraction=''] = token.split(/[.,]/)
    return [sign * BigInt(whole + fraction),10n ** BigInt(fraction.length)]
  }
  function product() {
    let [a,b] = atom()
    while (tokens[i] === '*' || tokens[i] === '/') {
      operations++
      const divide = tokens[i++] === '/'
      const [c,d] = atom()
      check(!divide || c !== 0n)
      a *= divide ? d : c
      b *= divide ? c : d
    }
    return [a,b]
  }
  function sum() {
    let [a,b] = product()
    while (tokens[i] === '+' || tokens[i] === '-') {
      operations++
      const plus = tokens[i++] === '+'
      const [c,d] = product()
      a = a*d + (plus ? c : -c)*b
      b *= d
    }
    return [a,b]
  }
  const [a,b] = sum()
  check(i === tokens.length && operations > 0)
  return b < 0n ? [-a,-b] : [a,b]
}

function calculate({expression,unit}) {
  check(unit === 'number' || unit === 'PLN')
  const [n,d] = evaluate(expression)
  const amount = n < 0n ? -n : n
  check(amount < d * 1_000_000n)
  const whole = Number(amount / d)
  let result = 'Wynik to ' + (n < 0n ? 'minus ' : '') + count(whole)
  const remainder = amount % d
  if (unit === 'PLN') {
    // Money must be representable to the penny. Never silently round.
    check(remainder * 100n % d === 0n)
    const cents = Number(remainder * 100n / d)
    result += ' ' + form(whole,'złoty','złote','złotych')
    if (cents) result += ' i ' + count(cents) + ' ' + form(cents,'grosz','grosze','groszy')
  } else if (remainder) {
    check(remainder * 1_000_000n % d === 0n)
    const digits = String(remainder * 1_000_000n / d).padStart(6,'0').replace(/0+$/,'')
    result += ' przecinek ' + [...digits].map(digit => words[digit]).join(' ')
  }
  return result + '.'
}

const ordinal = 'zerowy pierwszy drugi trzeci czwarty piąty szósty siódmy ósmy dziewiąty dziesiąty jedenasty dwunasty trzynasty czternasty piętnasty szesnasty siedemnasty osiemnasty dziewiętnasty dwudziesty trzydziesty czterdziesty pięćdziesiąty sześćdziesiąty siedemdziesiąty osiemdziesiąty dziewięćdziesiąty'.split(' ')

function order(n, ending='') {
  const part = x => ending ? ordinal[x].replace(ending === 'a' && x === 2 ? /i$/ : /y$/, '') + ending : ordinal[x]
  if (n < 20) return part(n)
  return part(18 + Math.floor(n / 10)) + (n % 10 ? ' ' + part(n % 10) : '')
}

function shiftClock({start,minutes}) {
  check(typeof start === 'string' && /^(?:[01]\d|2[0-3]):[0-5]\d$/.test(start))
  check(Number.isInteger(minutes) && Math.abs(minutes) <= 1440)
  const [hour,minute] = start.split(':').map(Number)
  const at = hour * 60 + minute + minutes
  const clock = (at + 1440) % 1440
  const h = Math.floor(clock / 60)
  const m = clock % 60
  const day = at < 0 ? ' poprzedniego dnia' : at >= 1440 ? ' następnego dnia' : ''
  return 'Po przeliczeniu czasu wychodzi ' + order(h,'a') + ' ' + (m < 10 ? 'zero ' : '') + count(m) + day + '.'
}

const months = 'stycznia lutego marca kwietnia maja czerwca lipca sierpnia września października listopada grudnia'.split(' ')
const weekdays = 'niedziela poniedziałek wtorek środa czwartek piątek sobota'.split(' ')

function shiftDate({start,days}) {
  check(typeof start === 'string' && /^20\d\d-\d\d-\d\d$/.test(start))
  check(Number.isInteger(days) && Math.abs(days) <= 3660)
  const date = new Date(start+'T00:00:00Z')
  check(date.toISOString().slice(0,10) === start)
  date.setUTCDate(date.getUTCDate() + days)
  const year = date.getUTCFullYear()
  check(year >= 2000 && year < 2100)
  const label = year === 2000 ? 'dwutysięcznego' : 'dwa tysiące ' + order(year-2000,'ego')
  return 'Po przeliczeniu daty wychodzi ' + weekdays[date.getUTCDay()] + ', ' +
    order(date.getUTCDate()) + ' ' + months[date.getUTCMonth()] + ' ' + label + ' roku.'
}

const contracts = new Map([
  ['calculate', ['expression','unit',calculate]],
  ['shift_clock', ['start','minutes',shiftClock]],
  ['shift_date', ['start','days',shiftDate]]
])

export function compute(name, raw) {
  const contract = contracts.get(name)
  if (!contract) return undefined
  try {
    // Exactly two primitive values. Quotes and separators cannot be embedded in strings.
    check(typeof raw === 'string' && raw.length <= 256 && /^\s*\{[^{}]*\}\s*$/.test(raw))
    // Count keys before JSON.parse, which silently keeps the last duplicate.
    check(raw.match(/"[a-z]+"\s*:/g)?.length === 2 && !raw.includes('\\'))
    // Validate lexical integers before JSON.parse can round to a different integer.
    if (name !== 'calculate') check(/"(?:minutes|days)"\s*:\s*-?(?:0|[1-9]\d{0,3})\s*[,}]/.test(raw))
    const values = JSON.parse(raw)
    const [first,second,fn] = contract
    check(Object.keys(values).length === 2 && Object.hasOwn(values,first) && Object.hasOwn(values,second))
    return fn(values)
  } catch (error) {
    if (error instanceof RangeError || error instanceof SyntaxError) return null
    throw error
  }
}
