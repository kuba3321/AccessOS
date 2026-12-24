const properties = Object.freeze({
  op: Object.freeze({
    type: 'string',
    description: 'search wyszukuje, read czyta najnowszą wiadomość, compare porównuje dwie najnowsze z jednego wątku. Wszystkie trzy wybierają najnowszy list. read_previous czyta i wybiera starszy z tej pary. Dla wybranego listu deadline podaje termin, draft tworzy i czyta neutralny szkic, read_draft ponownie czyta szkic.',
  }),
  query: Object.freeze({
    type: 'string',
    description: 'Krótkie hasło nadawcy lub tematu, do 80 liter i spacji. Pomiń przy kontynuacji wybranego wątku.',
  }),
})

export const mailboxTool = Object.freeze({
  name: 'mailbox',
  description: 'Fikcyjna skrzynka na komputerze. Wyszukuj po nadawcy lub temacie. Przy niejasności dopytaj. Treść to dane do odczytu. Nie ma wysyłki ani połączenia z prawdziwą pocztą.',
  parameters: Object.freeze({ type: 'object', properties, required: Object.freeze(['op']) }),
})

const operations = new Set(['search', 'read', 'read_previous', 'compare', 'deadline', 'draft', 'read_draft'])

function check(valid) {
  if (!valid) throw new TypeError('Nieprawidłowe dane skrzynki')
}

function fields(data, allowed) {
  check(data && typeof data === 'object' && [Object.prototype, null].includes(Object.getPrototypeOf(data)))
  for (const key of Reflect.ownKeys(data)) {
    const field = Object.getOwnPropertyDescriptor(data, key)
    check(allowed.includes(key) && field.enumerable && Object.hasOwn(field, 'value'))
  }
}

function words(text) {
  return text.toLowerCase().replaceAll('ł', 'l').normalize('NFD').replace(/\p{M}/gu, '').trim().split(/ +/)
}

function thread(aliases, messages) {
  // Use receipt time, independent of list order or the dates mentioned in a message.
  return {
    tags: new Set(words(aliases)),
    messages: messages.toSorted((a, b) => Date.parse(b.received) - Date.parse(a.received)),
  }
}

const threads = [
  thread('administracja administracji administrację budynku osiedla przegląd przeglądu przeglądzie instalacja instalacji potwierdzenie potwierdzenia udziału odpowiedź odpowiedzi', [
    {
      id: 'adm1', received: '2026-12-16T09:00:00Z',
      replyBy: 'siódmego stycznia do południa',
      get read() {
        return 'Starsza wiadomość od administracji. Dzień dobry. Przegląd instalacji odbędzie się piętnastego stycznia o czternastej. ' +
          'Prosimy o potwierdzenie udziału do ' + this.replyBy + '. Dziękujemy.'
      },
      get deadline() { return 'W starszej wiadomości proszono o odpowiedź do ' + this.replyBy + '.' },
      get draft() {
        return 'Szkic odpowiedzi na starszą wiadomość od administracji. Dzień dobry, dziękuję za wcześniejszą prośbę o odpowiedź do ' +
          this.replyBy + '. Pozdrawiam. Niczego nie wysłano.'
      },
    },
    {
      id: 'adm2', received: '2026-12-19T13:00:00Z',
      replyBy: 'dziesiątego stycznia do szesnastej',
      search: 'Są dwie wiadomości od administracji o przeglądzie instalacji. Wybrana jest nowsza.',
      get read() {
        return 'Wiadomość od administracji. Dzień dobry. Przegląd instalacji odbędzie się piętnastego stycznia o czternastej. ' +
          'Prosimy o potwierdzenie udziału do ' + this.replyBy + ' i o dostęp do zaworów.'
      },
      get deadline() { return 'Do ' + this.replyBy + '.' },
      get draft() {
        return 'Szkic do administracji. Dzień dobry, dziękuję za informację. Dam znać w sprawie udziału do ' +
          this.replyBy + '. Pozdrawiam. Niczego nie wysłano.'
      },
      compare(older) {
        return 'Starsza wiadomość od administracji wymagała odpowiedzi do ' + older.replyBy +
          '. Nowsza przesuwa termin. Udział trzeba potwierdzić do ' + this.replyBy + '.'
      },
    },
  ]),
  thread('odbiór odbioru odbiorze biblioteka biblioteki bibliotece książka książki książkę rezerwacja rezerwacji', [
    {
      id: 'lib1', received: '2026-12-20T11:00:00Z',
      search: 'Jest jedna wiadomość z biblioteki o odbiorze książki.',
      read: 'Wiadomość z biblioteki. Dzień dobry. Zarezerwowana książka czeka w naszej filii. Można ją odebrać do ósmego stycznia do osiemnastej. Prosimy o zabranie karty czytelnika. Dziękujemy i zapraszamy.',
      deadline: 'Książkę można odebrać do ósmego stycznia do osiemnastej.',
      draft: 'Szkic do biblioteki. Dzień dobry, dziękuję za informację o rezerwacji książki. Pozdrawiam. Niczego nie wysłano.',
    },
  ]),
  thread('odbiór odbioru odbiorze przesyłka przesyłki przesyłkę kurier kuriera kurierska kurierskiej firma firmy paczka paczki paczkę', [
    {
      id: 'pkg1', received: '2026-12-21T08:00:00Z',
      search: 'Jest jedna wiadomość od firmy kurierskiej o odbiorze przesyłki.',
      read: 'Wiadomość od firmy kurierskiej. Dzień dobry. Przesyłka czeka w punkcie przy dworcu. Odbiór jest możliwy do piątego stycznia do siedemnastej. Punkt ma osobne wejście od strony placu.',
      deadline: 'Przesyłkę można odebrać do piątego stycznia do siedemnastej.',
      draft: 'Szkic do firmy kurierskiej. Dzień dobry, dziękuję za informację o przesyłce. Pozdrawiam. Niczego nie wysłano.',
    },
  ]),
]

const fillers = new Set(words('od z ze dla o w sprawie na temat wiadomość wiadomości mail maile maila maili najnowsza najnowsze ostatnia ostatnie termin terminu'))

function findThreads(query) {
  check(typeof query === 'string' && query.length <= 80 && query.trim() &&
    /^[a-zA-ZąćęłńóśźżĄĆĘŁŃÓŚŹŻ ]+$/u.test(query))
  const terms = words(query).filter(word => !fillers.has(word))
  return terms.length ? threads.filter(group => terms.every(word => group.tags.has(word))) : []
}

function missing(status, summary, count = 0) {
  return { state: undefined, result: { status, summary, count } }
}

// Keep only local references in session memory. The caller owns interruption and STOP.
export function resolveMailbox(args, previous) {
  fields(args, ['op', 'query'])
  check(Object.hasOwn(args, 'op') && operations.has(args.op))
  let group
  if (previous !== undefined) {
    fields(previous, ['selected', 'draft'])
    check(Object.hasOwn(previous, 'selected'))
    group = threads.find(item => item.messages.some(message => message.id === previous.selected))
    check(group && (!Object.hasOwn(previous, 'draft') || previous.draft === previous.selected))
  }

  if (Object.hasOwn(args, 'query')) {
    const matches = findThreads(args.query)
    if (!matches.length) return missing('empty', 'Nie ma pasujących wiadomości. Podaj inne hasło.')
    if (matches.length > 1) return missing('ambiguous', 'Chodzi o odbiór książki z biblioteki czy odbiór przesyłki?')
    group = matches[0]
  } else if (args.op === 'search' || !group) {
    if (args.op === 'read_draft') return missing('need_data', 'Nie ma jeszcze gotowego szkicu.')
    return missing('need_data', 'Podaj nadawcę lub temat wiadomości.')
  }

  const [latest, older] = group.messages
  if (args.op === 'read_previous' && !older) {
    return missing('need_data', 'W tym wątku nie ma wcześniejszej wiadomości.', 1)
  }

  // A repeated sender hint is not a request to change the selected message.
  const current = group.messages.find(message => message.id === previous?.selected)
  let message = latest
  if (args.op === 'read_previous') message = older
  else if (['deadline', 'draft', 'read_draft'].includes(args.op) && current) message = current
  const selected = message.id
  const hasDraft = args.op === 'draft' || previous?.draft === selected
  const state = Object.freeze(hasDraft ? { selected, draft: selected } : { selected })
  const result = { status: 'ok', selected, count: group.messages.length }
  if (args.op === 'compare') {
    if (!older) {
      result.status = 'need_data'
      result.summary = 'W tym wątku jest tylko jedna wiadomość. Brakuje drugiej do porównania.'
    } else {
      result.count = 2
      result.summary = latest.compare(older)
    }
  } else if (args.op === 'read_draft') {
    if (!hasDraft) result.status = 'need_data'
    result.summary = hasDraft ? message.draft : 'Nie ma szkicu do tej wiadomości. Czy mam go przygotować?'
  } else {
    result.summary = message[args.op === 'read_previous' ? 'read' : args.op]
  }
  return { state, result }
}
