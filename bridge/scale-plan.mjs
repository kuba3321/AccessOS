const integer = description => Object.freeze({ type: 'integer', description })
const properties = Object.freeze({
  new_plan: integer('1 rozpoczyna nową symulację. Pomiń przy korekcie.'),
  start: integer('Początkowy poziom od zera do maximum włącznie.'),
  maximum: integer('Górna granica skali od 1 do 10000. Dolna granica to zawsze zero.'),
  delta1: integer('Pierwsza zmiana poziomu. Wzrost dodatni, spadek ujemny.'),
  delta2: integer('Druga zmiana ze znakiem, po ograniczeniu pierwszego wyniku do skali.'),
  delta3: integer('Trzecia zmiana ze znakiem, po ograniczeniu drugiego wyniku do skali.'),
})

export const scalePlanTool = Object.freeze({
  name: 'scale_plan',
  description: 'Symuluj poziom na ograniczonej skali bez zmiany urządzenia. Podaj od jednej do trzech kolejnych zmian, każdą od minus 10000 do 10000. Przy poprawce podaj tylko poprawiane pola. Zachowaj numery ruchów, resztę narzędzie pamięta.',
  parameters: Object.freeze({ type: 'object', properties, required: Object.freeze([]) }),
})

function check(test) { if (!test) throw new TypeError('Nieprawidłowe dane symulacji') }

const small = ('zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście ' +
  'dwanaście trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście').split(' ')
const tens = 'dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt osiemdziesiąt dziewięćdziesiąt'.split(' ')
const hundreds = 'sto dwieście trzysta czterysta pięćset sześćset siedemset osiemset dziewięćset'.split(' ')

// Raw results range from zero minus the largest step to twice the upper bound.
export function spokenLevel(value) {
  check(Number.isSafeInteger(value) && value >= -10000 && value <= 20000)
  if (value === 0) return 'zero'
  const words = value < 0 ? ['minus'] : []
  const n = Math.abs(value)
  const thousands = Math.floor(n / 1000)
  if (thousands > 1) words.push(thousands === 20 ? tens[0] : small[thousands])
  if (thousands) words.push(thousands === 1 ? 'tysiąc' : thousands <= 4 ? 'tysiące' : 'tysięcy')
  const h = Math.floor(n / 100) % 10
  if (h) words.push(hundreds[h - 1])
  const pair = n % 100
  if (pair >= 20) words.push(tens[Math.floor(pair / 10) - 2])
  const end = pair < 20 ? pair : pair % 10
  if (end) words.push(small[end])
  return words.join(' ')
}

function validated(input, saved = false) {
  check(input && typeof input === 'object' && [Object.prototype, null].includes(Object.getPrototypeOf(input)))
  const copy = {}
  for (const key of Reflect.ownKeys(input)) {
    check(Object.hasOwn(properties, key))
    const descriptor = Object.getOwnPropertyDescriptor(input, key)
    const value = descriptor.value
    check(descriptor.enumerable && Number.isSafeInteger(value))
    if (key === 'new_plan') check(!saved && (value === 0 || value === 1))
    else if (key === 'maximum') check(value >= 1 && value <= 10000)
    else if (key === 'start') check(value >= 0 && value <= 10000)
    else check(Math.abs(value) <= 10000)
    copy[key] = value === 0 ? 0 : value
  }
  return copy
}

const movement = ['pierwszy', 'drugi', 'trzeci']
const position = ['pierwszym', 'drugim', 'trzecim']

function summary(steps) {
  let text = 'W symulacji po pierwszym ruchu poziom to ' + spokenLevel(steps[0].level)
  const limits = []
  for (const [i, step] of steps.entries()) {
    if (i) text += (i === steps.length - 1 ? ', a po ' : ', po ') + position[i] + ' ' + spokenLevel(step.level)
    if (step.overflow || step.underflow) limits.push({ ...step, i })
  }
  if (!limits.length) return text + '. Bez przekroczenia skali.'
  const first = limits[0]
  let note = movement[first.i] + ' ruch dałby ' + spokenLevel(first.raw)
  if (limits.length === 1) {
    note += ', czyli ' + (first.overflow ? spokenLevel(first.overflow) + ' ponad maksimum' :
      spokenLevel(first.underflow) + ' poniżej zera')
  } else {
    for (let k = 1; k < limits.length; k++) {
      note += (k === limits.length - 1 ? ', a ' : ', ') + movement[limits[k].i] + ' ' + spokenLevel(limits[k].raw)
    }
    note += limits.length === 2 ? ', oba poza skalą' : ', wszystkie poza skalą'
  }
  return text + '. ' + note[0].toUpperCase() + note.slice(1) + '.'
}

// The state contains only inputs. Re-evaluate the whole sequence on each edit
// so that no subsequent movement can start from an old or out-of-range value.
export function resolveScalePlan(args, previous) {
  const { new_plan, ...patch } = validated(args)
  const prior = previous === undefined || new_plan ? {} : validated(previous, true)
  const state = Object.freeze({ ...prior, ...patch })
  const need = summary => ({ state, result: { status: 'need_data', summary } })
  const { start, maximum } = state
  if (start === undefined && maximum === undefined) return need('Jaki jest poziom początkowy i gdzie kończy się skala?')
  if (maximum === undefined) return need('Jaki jest najwyższy poziom na skali?')
  if (start === undefined || start > maximum) return need('Od jakiego poziomu w granicach skali zacząć symulację?')
  const deltas = [state.delta1, state.delta2, state.delta3]
  let level = start
  const steps = []
  for (const [i, delta] of deltas.entries()) {
    if (delta === undefined) {
      if (!i || deltas[i + 1] !== undefined) return need('O ile zmienić poziom w ' + position[i] + ' ruchu?')
      break
    }
    const raw = level + delta
    level = Math.min(maximum, Math.max(0, raw))
    steps.push({ delta, raw, level, overflow: Math.max(0, raw - maximum), underflow: Math.max(0, -raw) })
  }
  const result = {
    status: 'ok', summary: summary(steps), start, maximum, steps,
    final: level, exceeded: steps.some(step => step.level !== step.raw),
  }
  return { state, result }
}
