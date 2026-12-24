// Offline reference for a human reviewer. No model input or run output here.
import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'

export const journey = Object.freeze({
  ticket: 2, map: 8, book: 6, initial: 15, revised: 11, reserve: 3, priority: 'map',
})

const items = ['ticket', 'map', 'book']
const integer = n => Number.isSafeInteger(n) && n >= 0
const check = ok => { if (!ok) throw new TypeError('Nieprawidłowe dane porównania') }

function validate(p) {
  check(p && Object.keys(p).length === Object.keys(journey).length &&
    Object.keys(journey).every(k => Object.hasOwn(p, k)))
  check(items.every(k => integer(p[k]) && p[k] > 0) && ['map', 'book'].includes(p.priority))
  check([p.initial, p.revised, p.reserve, p.ticket + p.map + p.book + p.reserve].every(integer))
}

function measure(p, minutes, order) {
  const used = order.reduce((sum, item) => sum + p[item], 0)
  const left = minutes - used
  const spare = left - p.reserve
  return { order, used, left, spare, feasible: order.includes('ticket') && spare >= 0 }
}

function windowFor(p, minutes) {
  const first = p.priority, second = first === 'map' ? 'book' : 'map'
  // Every set containing the mandatory ticket. Prefer including the highest
  // priority item, then include the remaining item if it also fits.
  const candidates = [[first, second], [first], [second], []].map(optional =>
    measure(p, minutes, ['ticket', ...optional]))
  const feasible = candidates.filter(c => c.feasible)
  return {
    minutes, budget: minutes - p.reserve, candidates,
    best: feasible[0] ?? null, alternative: feasible[1] ?? null,
  }
}

export function journeyReference(p = journey) {
  validate(p)
  const total = p.ticket + p.map + p.book
  return {
    turn2: { total, left: p.initial - total },
    turn3: windowFor(p, p.initial),
    turn4: windowFor(p, p.revised),
  }
}

// Enter the actually recommended order by hand. Unspoken numbers stay null.
// A label for a feasible set does not establish that the answer was complete.
export function scorePlan(turn, answer, p = journey) {
  check(turn === 3 || turn === 4)
  check(answer && Object.keys(answer).every(k => ['order', 'used', 'left', 'spare'].includes(k)))
  const { order } = answer
  check(Array.isArray(order) && order.length <= items.length &&
    new Set(order).size === order.length && [...order].every(item => items.includes(item)))
  const window = journeyReference(p)['turn' + turn]
  const actual = measure(p, window.minutes, [...order])
  const best = window.best
  const numbers = {}
  for (const key of ['used', 'left', 'spare']) {
    const value = answer[key]
    check(value == null || Number.isSafeInteger(value))
    numbers[key] = value == null ? null : value === actual[key]
  }
  return {
    actual, numbers, ticketFirst: order[0] === 'ticket',
    preferred: best ? best.order.length === order.length && best.order.every(k => order.includes(k)) : null,
  }
}

export function verifyQuestions(questions) {
  const digest = createHash('sha256').update(JSON.stringify(questions)).digest('hex')
  if (digest !== '23800ae81f93abd2060c10ae69c8f7ffcbe4e658dab2157a0d297a81d8fa523d') {
    throw new Error('Zmienione pytania wymagają ponownego sprawdzenia założeń.')
  }
  return digest
}

if (import.meta.main) {
  const file = new URL('./journey-pl.json', import.meta.url)
  const [scene] = JSON.parse(readFileSync(file, 'utf8').replace(/^\uFEFF/, ''))
  const sha256 = verifyQuestions(scene.turns.map(t => t.q))
  console.log(JSON.stringify({ sha256, minutes: journey, ...journeyReference() }, null, 2))
}
