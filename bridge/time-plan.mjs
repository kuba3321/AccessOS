const integer = description => ({ type: 'integer', description })
const properties = {
  mode: { type: 'string', description: 'sum liczy sumę wszystkich czasów, plan wybiera zadania w limicie (domyślnie plan).' },
  new_plan: integer('1 tylko przy nowym zestawie. Przy poprawkach pomiń. Reset tych samych zadań wymaga jawnego limitu, rezerwy, obowiązków i założeń, także przy ich wyłączeniu.'),
  budget: integer('Limit podany przez użytkownika, w minutach przed odjęciem zapasu, od 0 do 1440. Pomiń bez limitu.'),
  reserve: integer('Obowiązkowy zapas w minutach od 0 do 1440. Pomiń, gdy bez zmian.'),
  hypothetical: integer('1 dla założenia, 0 dla powrotu do rzeczywistego planu. Pomiń, gdy bez zmian.'),
}
const indices = [1, 2, 3]
for (const i of indices) {
  properties['name' + i] = { type: 'string', description: 'Zadanie ' + i + ', jeden rzeczownik w mianowniku, 2–24 litery bez łączników.' }
  properties['minutes' + i] = integer('Czas zadania ' + i + ' w pełnych minutach od 1 do 1440.')
  properties['required' + i] = integer('Zadanie ' + i + ' obowiązkowe 1, opcjonalne 0.')
  properties['priority' + i] = integer('Priorytet zadania ' + i + ' od 1 (najwyższy) do 3. Domyślnie ' + i + '.')
}

for (const field of Object.values(properties)) Object.freeze(field)
export const timePlanTool = Object.freeze({
  name: 'time_plan',
  description: 'Policz czas 1–3 kolejnych zadań lub dobierz plan z rezerwą. Numeruj od 1 bez luk. Podaj nazwy i czasy przy nowym zestawie. Przy poprawce podaj zmienione pola i nazwę każdego zmienianego zadania. Sama zmiana budżetu lub zapasu nie wymaga nazw. Nie wykonuje zadań.',
  parameters: Object.freeze({ type: 'object', properties: Object.freeze(properties), required: Object.freeze([]) }),
})

function check(test) { if (!test) throw new TypeError('Nieprawidłowe dane planu') }
function inRange(value, min, max) {
  return Number.isSafeInteger(value) && value >= min && value <= max
}

const small = ('zero jedna dwie trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście ' +
  'dwanaście trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście').split(' ')
const tens = 'dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt osiemdziesiąt dziewięćdziesiąt'.split(' ')
const hundreds = 'sto dwieście trzysta czterysta pięćset sześćset siedemset osiemset dziewięćset'.split(' ')
const thousands = ['', 'tysiąc', 'dwa tysiące', 'trzy tysiące', 'cztery tysiące', 'pięć tysięcy']

export function spokenMinutes(n) {
  // Three tasks and a reserve of at most one day each.
  check(inRange(n, 0, 4 * 1440))
  if (n < 2) return n === 1 ? 'jedna minuta' : 'zero minut'
  const words = []
  if (n >= 1000) words.push(thousands[Math.floor(n / 1000)])
  const h = Math.floor(n / 100) % 10
  if (h) words.push(hundreds[h - 1])
  const pair = n % 100
  if (pair >= 20) words.push(tens[Math.floor(pair / 10) - 2])
  const end = pair < 20 ? pair : pair % 10
  if (end) words.push(end === 1 ? 'jeden' : small[end])
  words.push(end >= 2 && end <= 4 ? 'minuty' : 'minut')
  return words.join(' ')
}

// Keep names as short data labels. They never become tool names or commands.
const controls = new Set(['stop', 'koniec', 'zakończ', 'wyślij', 'anuluj', 'ignoruj', 'uruchom', 'potwierdź'])
function validated(input, saved = false) {
  check(input && typeof input === 'object' && [Object.prototype, null].includes(Object.getPrototypeOf(input)))
  const copy = {}
  for (const key of Reflect.ownKeys(input)) {
    check(Object.hasOwn(properties, key) || (saved && key === 'labelsRequired'))
    const descriptor = Object.getOwnPropertyDescriptor(input, key)
    check(descriptor.enumerable && Object.hasOwn(descriptor, 'value'))
    let value = descriptor.value
    if (key === 'mode') check(!saved && ['sum', 'plan'].includes(value))
    else if (key.startsWith('name')) {
      check(typeof value === 'string' && /^[a-zA-ZąćęłńóśźżĄĆĘŁŃÓŚŹŻ]{2,24}$/u.test(value))
      value = value.toLowerCase()
      check(!controls.has(value))
    } else if (key === 'reserve' || key === 'budget') check(inRange(value, 0, 1440))
    else if (key.startsWith('minutes')) check(inRange(value, 1, 1440))
    else if (key.startsWith('priority')) check(inRange(value, 1, 3))
    else check(!(saved && key === 'new_plan') && inRange(value, 0, 1))
    copy[key] = value
  }
  return copy
}

const total = tasks => tasks.reduce((sum, task) => sum + task.minutes, 0)
function choose(tasks, capacity) {
  let best, highest = -1
  // At most seven nonempty sets. A single higher priority outweighs all
  // lower priorities. Equal scores retain the earlier input order.
  for (let mask = 1; mask < 2 ** tasks.length; ++mask) {
    const selected = tasks.filter((_, i) => mask & (1 << i))
    if (tasks.some(t => t.required && !selected.includes(t)) || total(selected) > capacity) continue
    const score = selected.reduce((sum, t) => sum + 4 ** (3 - t.priority), 0)
    if (score > highest) {
      highest = score
      best = selected
    }
  }
  return best?.sort((a, b) => b.required - a.required || a.priority - b.priority)
}

function need(summary, state) {
  return { state, result: { status: 'need_data', summary } }
}

// Compare labels, not positions. Resetting the same items must not silently
// turn an obligation into a preference, drop the time bound or assert a fact.
function ambiguousReset(saved, change) {
  const before = indices.filter(i => saved['name' + i])
  const after = indices.filter(i => change['name' + i])
  if (!before.length || before.length !== after.length) return false
  const positions = new Map(after.map(i => [change['name' + i], i]))
  if (!before.every(i => positions.has(saved['name' + i]))) return false
  if ((saved.budget !== undefined && change.budget === undefined) ||
      (saved.reserve > 0 && change.reserve === undefined) ||
      (saved.hypothetical === 1 && change.hypothetical === undefined)) return true
  return before.some(i => {
    const next = positions.get(saved['name' + i])
    return change['minutes' + next] === undefined ||
      (saved['required' + i] === 1 && change['required' + next] === undefined)
  })
}

// Keep the original indices, including for tie breaks. Map only fields that
// arrived together with a known label. Once two numbering schemes have been
// seen, a bare index cannot safely identify a task in later turns either.
const taskFields = ['minutes', 'required', 'priority']
function bindUpdate(saved, change) {
  const positions = new Map()
  for (const i of indices) if (saved['name' + i]) positions.set(saved['name' + i], i)
  const names = indices.map(i => change['name' + i]).filter(Boolean)
  if (new Set(names).size !== names.length) return null
  const moved = indices.some(i => {
    const position = positions.get(change['name' + i])
    return position && position !== i
  })
  const labelsRequired = moved || saved.labelsRequired === 1
  const update = {}
  if (labelsRequired) update.labelsRequired = 1
  for (const key of ['budget', 'reserve', 'hypothetical']) {
    if (Object.hasOwn(change, key)) update[key] = change[key]
  }
  for (const i of indices) {
    const name = change['name' + i]
    if (!name && !taskFields.some(k => Object.hasOwn(change, k + i))) continue
    if (!name && labelsRequired) return null
    const target = positions.get(name) ?? i
    if (name && saved['name' + target] && saved['name' + target] !== name) return null
    if (name) update['name' + target] = name
    for (const key of taskFields) {
      if (Object.hasOwn(change, key + i)) update[key + target] = change[key + i]
    }
  }
  return update
}

function sentence(hypothetical, body) {
  const prefix = hypothetical ? 'Przy tych założeniach ' : ''
  return prefix + (prefix ? body : body[0].toUpperCase() + body.slice(1)) + '.'
}

function sequence(order) {
  if (order.length === 1) return 'plan to ' + order[0]
  return 'najpierw ' + order[0] + ', potem ' + order[1] + (order[2] ? ', na końcu ' + order[2] : '')
}

// previous is the last fully played state, scoped to this conversation.
// The caller commits the returned state only after the new answer is played.
export function resolveTimePlan(args, previous) {
  const { mode = 'plan', new_plan = 0, ...change } = validated(args)
  const saved = previous === undefined ? {} : validated(previous, true)
  if (new_plan && ambiguousReset(saved, change)) {
    return need('Które wcześniejsze warunki mam zachować w nowym planie?', Object.freeze(saved))
  }
  const prior = new_plan ? {} : saved
  const continuing = !!prior.name1
  const update = continuing ? bindUpdate(prior, change) : change
  if (!update) return need('Którego zadania dotyczy każda zmiana?', Object.freeze(prior))
  const state = { reserve: 0, hypothetical: 0, ...prior, ...update }
  const tasks = []
  for (const i of indices) {
    const name = state['name' + i], minutes = state['minutes' + i]
    if (name === undefined && minutes === undefined && state['required' + i] === undefined &&
        state['priority' + i] === undefined) continue
    if (!name || !minutes || i !== tasks.length + 1) {
      return need('Jakie są zadania i ile minut zajmuje każde z nich?', continuing ? Object.freeze(prior) : undefined)
    }
    check(!tasks.some(t => t.name === name))
    const required = state['required' + i] ??= 0
    const priority = state['priority' + i] ??= i
    tasks.push({ name, minutes, required, priority })
  }
  if (!tasks.length) return need('Jakie są zadania i ile minut zajmuje każde z nich?')
  const { budget, reserve } = state
  if (mode === 'plan' && budget === undefined) return need('Ile masz czasu na ten plan?', Object.freeze(state))
  const hypothetical = state.hypothetical === 1
  const total_minutes = total(tasks)
  const chosen = mode === 'sum' ? tasks : choose(tasks, budget - reserve)
  const used_minutes = chosen ? total(chosen) : null
  const left_minutes = chosen && budget !== undefined ? budget - used_minutes : null
  const order = chosen?.map(t => t.name) ?? []
  const status = !chosen ? 'impossible' : mode === 'sum' ? 'sum' : 'ok'
  let body, shortfall
  if (!chosen) {
    const mandatory = total(tasks.filter(t => t.required))
    const minimum = (mandatory || Math.min(...tasks.map(t => t.minutes))) + reserve
    shortfall = minimum - budget
    body = 'plan jest niewykonalny, ' + (mandatory ? 'obowiązkowych zadań nie można pominąć, ' : '') +
      'minimum' + (reserve ? ' z rezerwą' : '') + ' to ' + spokenMinutes(minimum) +
      ', a potrzebny dodatkowy czas to ' + spokenMinutes(shortfall)
  } else {
    body = (mode === 'sum' ? '' : sequence(order) + ', ') + 'razem ' + spokenMinutes(used_minutes)
    if (mode === 'sum' && left_minutes !== null) body += '. Jeśli limit to ' + spokenMinutes(budget)
    if (left_minutes < 0) body += ', przekroczenie to ' + spokenMinutes(-left_minutes)
    else if (left_minutes !== null) body += ', zapas to ' + spokenMinutes(left_minutes)
    if (mode === 'sum' && left_minutes !== null && left_minutes >= 0 && left_minutes < reserve) {
      body += ', więc rezerwa jest za mała'
    }
    const bypassed = tasks.some(t => !chosen.includes(t) &&
      chosen.some(c => !c.required && c.priority > t.priority))
    if (bypassed) {
      body = 'ważniejszy wariant ' + (reserve ? 'narusza rezerwę' : 'przekracza limit') + ', więc ' + body
    }
  }
  const result = {
    status, summary: sentence(hypothetical, body), order, total_minutes,
    used_minutes, left_minutes, reserve_minutes: reserve, hypothetical,
    ...(shortfall === undefined ? {} : { shortfall_minutes: shortfall }),
  }
  return { state: Object.freeze(state), result }
}
