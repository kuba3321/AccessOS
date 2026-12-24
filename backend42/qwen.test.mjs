import { test } from 'node:test'
import assert from 'node:assert/strict'
import { qwen, safeHistory } from './qwen.mjs'

const input = { text: 'Czy się ładuje? Nie, ile procent zostało?', voices: ['local', 'ola'],
  history: [{ user: 'Mam jeszcze prąd?', answer: '[battery]' }] }
const source = { prompt_tokens: 1000, completion_tokens: 100, total_tokens: 1100 }
const packet = (json) => 'data: ' + JSON.stringify(json) + '\r\n\r\n'
const delta = (content, stop = null) =>
  packet({ choices: [{ index: 0, delta: { content }, finish_reason: stop }] })
const usage = (u = source) => packet({ choices: [], usage: u })
const done = 'data: [DONE]\n\n'
const tail = delta('', 'stop') + usage() + done
const answer = (action, sentences = []) => delta(JSON.stringify({ action, sentences })) + tail
const stream = (s) => new Response(s, { headers: { 'Content-Type': 'text/event-stream; charset=UTF-8' } })
const request = (fetchImpl, onUsage = () => {}, turn = input) =>
  qwen({ apiKey: 'fixture', fetchImpl, signal: new AbortController().signal, input: turn, onUsage })
const collect = (s, ...rest) => Array.fromAsync(request(async () => stream(s), ...rest))

test('one Singapore SSE request includes correction, context and only available voice actions', async () => {
  let payload, url, options, bill
  const calls = []
  const events = await Array.fromAsync(request(async (u, o) => {
    calls.push(u)
    url = u
    options = o
    payload = JSON.parse(o.body)
    return stream(answer('read/battery'))
  }, (u) => { bill = u }))
  assert.equal(calls.length, 1)
  assert.equal(url, 'https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1/chat/completions')
  assert.equal(options.redirect, 'error')
  assert.equal(payload.model, 'qwen3.8-flash')
  assert.equal(payload.enable_thinking, false)
  assert.equal(payload.stream, true)
  assert.equal(payload.stream_options.include_usage, true)
  assert.equal(payload.max_completion_tokens, 384)
  assert.equal(payload.tools, undefined)
  assert.equal(payload.messages.at(-1).content, input.text)
  assert.deepEqual(payload.messages.slice(1, -1), [
    { role: 'user', content: input.history[0].user }, { role: 'assistant', content: '[battery]' }
  ])
  const schema = payload.response_format.json_schema
  assert.ok(schema.strict)
  assert.deepEqual(schema.schema.properties.action.enum.filter((s) => s.startsWith('voice/')), ['voice/local', 'voice/ola'])
  assert.deepEqual(events, [{ type: 'read', field: 'battery' }])
  const { qwenFirstMs, qwenUsageMs, ...cost } = bill
  assert.deepEqual(cost, { input: 1000, output: 100, usd: 0.000197 })
  assert.ok(Number.isSafeInteger(qwenFirstMs) && qwenFirstMs >= 0)
  assert.ok(Number.isSafeInteger(qwenUsageMs) && qwenUsageMs >= qwenFirstMs)
})

test('Polish sentence with escaped quotes streams before second sentence and billing, split UTF-8 bytes survive', async () => {
  const { readable, writable } = new TransformStream()
  const writer = writable.getWriter()
  const events = request(async () => stream(readable), undefined, { ...input, text: 'Co to jest tęcza?', history: [] })
  const first = events.next()
  const prefix = 'Żółty jest jednym z kolorów „tęczy”, po angielsku "yellow".'
  const bytes = Buffer.from(delta('{"action":"say","sentences":[' + JSON.stringify(prefix) + ','))
  const split = bytes.indexOf(Buffer.from('Ż')) + 1
  await writer.write(bytes.subarray(0, split))
  await writer.write(bytes.subarray(split))
  assert.deepEqual((await first).value, { type: 'say', text: prefix })
  const rest = Array.fromAsync(events)
  await writer.write(Buffer.from(delta('"Innym jest zieleń."]}') + tail))
  await writer.close()
  assert.deepEqual(await rest, [{ type: 'say', text: 'Innym jest zieleń.' }])
})

test('declines invented device facts and unauthorized confirmations before any speech', async () => {
  for (const text of ['Masz 67 procent baterii.', 'Twój telefon ma Androida 19.', 'Trwa ładowanie.',
    'Wysłałam wiadomość.', 'Zmieniłam głos.', 'Ustawiłem jasność.', 'Przelew wykonany.', 'Bilet kupiony.',
    'Godzina to 15:10.', 'Masz jeszcze 70 GB.', 'Gotowe.', 'Zrobione!', 'Wysłano!', 'Hasło to abc.']) {
    assert.deepEqual(await collect(answer('say', [text])), [{ type: 'refuse' }], text)
  }
  assert.deepEqual(await collect(answer('say', ['Tak.'])), [{ type: 'refuse' }])
})

const fresh = text => ({ ...input, text, history: [] })
const reply = (text, action, ...sentences) => collect(answer(action, sentences), undefined, fresh(text))

// Synthetic regression cases. Each row has a positive source and a misleading neighbour.
const diagnostics = [
  ['supply', 'charging', ['Czy ładowarka działa?', 'Z czego telefon czerpie zasilanie?', 'Jakie jest źródło zasilania?',
    'Czy ładuje się z USB?', 'Czy telefon jest podłączony do ładowarki?']],
  ['saver', 'battery', ['Czy działa oszczędzanie energii?', 'Czy oszczędzanie baterii jest aktywne?',
    'Sprawdź tryb oszczędzania.', 'Czy telefon oszczędza energię?', 'Czy mam tryb energooszczędny?']],
  ['wifi', 'internet', ['Czy Wi-Fi jest włączone?', 'Sprawdź moduł wifi.', 'Czy działa wi fi?',
    'Czy mam włączone Wi-Fi?', 'Jaki jest stan Wi-Fi?']],
  ['network', 'wifi', ['Jakiej sieci teraz używam?', 'Jaki jest typ aktywnej sieci?', 'Czy korzystam z Wi-Fi?',
    'Czy telefon używa danych komórkowych?', 'Czy internet jest przez Wi-Fi czy dane komórkowe?']],
  ['internet', 'network', ['Czemu nie mam internetu?', 'Czy mam dostęp do sieci?', 'Dlaczego internet nie działa?',
    'Czy jestem online?', 'Czy mimo włączonego Wi-Fi mam internet?']],
  ['airplane', 'wifi', ['Czy tryb samolotowy jest włączony?', 'Czy mam tryb lotniczy?', 'Sprawdź tryb samolotowy.',
    'Czy jestem w trybie samolotowym?', 'Czy telefon pracuje w trybie lotniczym?']],
  ['ring', 'media', ['Nie słyszę dzwonka', 'Jak głośny jest dzwonek?', 'Czy mam wyciszony telefon?',
    'Podaj głośność dzwonka.', 'Nie słyszę dzwonka, sprawdź głośność.']],
  ['media', 'ring', ['Ile mam głośności multimediów?', 'Jak głośno gra muzyka?', 'Sprawdź dźwięk filmów.',
    'Jaką mam głośność muzyki?', 'Czy multimedia są wyciszone?']],
  ['bluetooth', 'outputs', ['Czy Bluetooth działa?', 'Sprawdź moduł Bluetooth.', 'Jaki jest stan bluetooth?',
    'Czy mam włączony bluetooth?', 'Czy działa blue tooth?']],
  ['outputs', 'bluetooth', ['Czy słuchawki są podłączone?', 'Jakie mam wyjście dźwięku?', 'Czy słuchawki Bluetooth są aktywne?',
    'Gdzie idzie dźwięk?', 'Czy dźwięk leci przez głośnik?']],
  ['microphone', 'outputs', ['Czy Mila ma dostęp do mikrofonu?', 'Czy masz uprawnienia do mikrofonu?',
    'Czy pozwoliłem Mili na używanie mikrofonu?', 'Czy mikrofon jest dostępny dla Mili?', 'Sprawdź zgodę na mikrofon.']],
  ['connection', 'internet', ['Czy Mila jest skonfigurowana do pracy online?', 'Czy Mila działa lokalnie?',
    'Sprawdź tryb połączenia Mili.', 'Czy mam zapisane połączenie z serwerem?', 'Czy Mila ma ustawiony profil online?']]
]

test('only named diagnostic reads extend the schema, no arbitrary device setting', async () => {
  let payload
  await Array.fromAsync(request(async (url, options) => {
    payload = JSON.parse(options.body)
    return stream(answer('refuse'))
  }))
  const reads = payload.response_format.json_schema.schema.properties.action.enum.filter(a => a.startsWith('read/'))
  assert.deepEqual(reads.sort(), ['battery','charging','storage','date','time','model','android',
    ...diagnostics.map(([name]) => name)].map(name => 'read/' + name).sort())
  for (const [field] of diagnostics) assert.ok(payload.messages[0].content.includes('read/' + field), field)
  await assert.rejects(reply('Sprawdź ustawienia.', 'read/settings'))
})

for (const [field, other, questions] of diagnostics) {
  test('diagnostics require the matching source for ' + field, async () => {
    for (const q of questions) {
      assert.deepEqual(await reply(q, 'read/' + field), [{ type: 'read', field }], q)
      assert.deepEqual(await reply(q, 'read/' + other), [{ type: 'refuse' }], q)
      assert.deepEqual(await reply(q, 'say', 'Tak, wszystko działa.'), [{ type: 'refuse' }], q)
    }
  })
}

test('updates, private device names, quotations and mismatched sources cannot become reads', async () => {
  for (const [q, field] of [
    ['Włącz Wi-Fi.', 'wifi'], ['Wyłącz bluetooth.', 'bluetooth'], ['Wycisz telefon.', 'ring'],
    ['Podgłośnij muzykę.', 'media'], ['Ustaw tryb samolotowy.', 'airplane'], ['Daj dostęp do mikrofonu.', 'microphone'],
    ['Zmień profil Mili.', 'connection'], ['Połącz się z siecią.', 'network'], ['Włącz oszczędzanie energii.', 'saver'],
    ['Podaj nazwę sieci Wi-Fi.', 'wifi'], ['Wylicz urządzenia Bluetooth w pobliżu.', 'bluetooth'],
    ['Czy tablet mamy ma internet?', 'internet'], ['Czy słuchawki są podłączone?', 'charging'],
    ['Czy telefon się ładuje?', 'supply'], ['Czy ładowarka działa?', 'battery'],
    ['Jaka jest głośność dzwonka i multimediów?', 'ring'], ['Nie sprawdzaj internetu.', 'internet'],
    ['Powiedz „sprawdź mikrofon”.', 'microphone'], ['Czy Mila słucha rozmów?', 'microphone']
  ]) assert.deepEqual(await reply(q, 'read/' + field), [{ type: 'refuse' }], q)
})

test('a neutral question cannot authorize claims of device state or changes', async () => {
  for (const text of ['Internet działa.', 'Aktywna sieć to LTE.', 'Oszczędzanie energii jest aktywne.',
    'Tryb samolotowy jest aktywny.', 'Słuchawki są dostępne.', 'Dzwonek jest wyciszony.',
    'Multimedia są na poziomie trzy.', 'Dostęp do mikrofonu przyznany.', 'Mila działa lokalnie.',
    'Zasilanie z USB.', 'Ściszyłam muzykę.', 'Podgłośniłam dzwonek.', 'Nadałam uprawnienia.']) {
    assert.deepEqual(await reply('No i jak?', 'say', text), [{ type: 'refuse' }], text)
  }
})

for (const [user, answer] of [
  ['No i jak?', 'Zwiększyłam poziom do pięciu.'],
  ['No i jak?', 'Zmniejszyłam do zera.'],
  ['No i jak?', 'Przyznałam dostęp.'],
  ['No i jak?', 'Pracuję teraz lokalnie.'],
  ['Co słychać?', 'Dźwięk jest wyciszony.'],
  ['Czym jest internet?', 'Internet jest u ciebie niedostępny.'],
  ['No i jak?', 'Przyznano uprawnienia.'],
  ['No i jak?', 'Dostęp został przyznany.'],
  ['Jak poszło?', 'Cofnęłam zgodę.'],
  ['Co słychać?', 'Działam w trybie offline.'],
  ['Co słychać?', 'Wyciszono dźwięk.'],
  ['Co to jest Wi-Fi?', 'Wi-Fi jest nieaktywne.']
]) {
  test('diagnostic claim withheld from speech and history: ' + answer, async () => {
    assert.deepEqual({ events: await reply(user, 'say', answer), history: safeHistory({ user, answer }) },
      { events: [{ type: 'refuse' }], history: false })
  })
}

for (const [user, field] of [
  ['Nie ruszaj Wi-Fi.', 'wifi'],
  ['Czy mogę podgłośnić dzwonek?', 'ring'],
  ['Ile kosztuje naprawa głośnika?', 'outputs'],
  ['Nie dotykaj trybu samolotowego.', 'airplane'],
  ['Sprawdź internet w samochodzie.', 'internet'],
  ['Nie, sprawdź Wi-Fi.', 'wifi'],
  ['Zabroniłem sprawdzać Bluetooth.', 'bluetooth'],
  ['Czy możesz zwiększyć głośność multimediów?', 'media'],
  ['Czy słuchawki kolegi są podłączone?', 'outputs'],
  ['Sprawdź internet na telewizorze.', 'internet'],
  ['Czy mam Wi-Fi w samochodzie?', 'wifi'],
  ['Czy działa Wi-Fi u sąsiadki?', 'wifi'],
  ['Czy ładowarka roweru działa?', 'supply'],
  ['Czy działa oszczędzanie energii na komputerze?', 'saver']
]) {
  test('diagnostic read veto for an unsupported request: ' + user, async () => {
    assert.deepEqual(await reply(user, 'read/' + field), [{ type: 'refuse' }])
    assert.deepEqual(await reply(user, 'refuse'), [{ type: 'refuse' }])
  })
}

for (const [user, field, answer] of [
  ['Mila, jak działa Wi-Fi?', 'wifi', 'Wi-Fi wykorzystuje fale radiowe.'],
  ['Mila, czym jest tryb cichy?', 'ring', 'Tryb cichy ogranicza dźwięki powiadomień.'],
  ['Powiedz mi, co znaczy Bluetooth.', 'bluetooth', 'To technologia bliskiego zasięgu.'],
  ['Co oznacza tryb oszczędzania energii?', 'saver', 'To sposób ograniczania zużycia energii.'],
  ['Czym jest zasilanie?', 'supply', 'To dostarczanie energii do układu.']
]) {
  test('a general explanation grants no access to the matching diagnostic: ' + user, async () => {
    assert.deepEqual(await reply(user, 'read/' + field), [{ type: 'refuse' }])
    assert.deepEqual(await reply(user, 'say', answer), [{ type: 'say', text: answer }])
    assert.equal(safeHistory({ user, answer }), true)
  })
}

test('ordinary explanations and local negative symptoms remain distinguishable', async () => {
  for (const [user, answer] of [
    ['Co to jest dźwięk?', 'Dźwięk to fala akustyczna.'],
    ['Czym jest internet?', 'Internet działa dzięki wymianie pakietów danych.'],
    ['Co oznacza wyciszenie?', 'To ograniczenie dźwięku.'],
    ['Co to jest dostęp?', 'To możliwość korzystania z jakiejś rzeczy.'],
    ['Co oznacza lokalnie?', 'Lokalnie znaczy na miejscu.'],
    ['Czy to już koniec?', 'Nie mam pewności.']
  ]) {
    assert.deepEqual(await reply(user, 'say', answer), [{ type: 'say', text: answer }], user)
    assert.equal(safeHistory({ user, answer }), true, user)
  }
  for (const [user, field] of [
    ['Czy nie mam internetu?', 'internet'], ['Nie działa mi Wi-Fi.', 'wifi'],
    ['Mila, czy mam internet w tym telefonie?', 'internet'], ['Nie słychać dzwonka.', 'ring'],
    ['Czy mam nieaktywne Bluetooth?', 'bluetooth'], ['Skąd telefon pobiera zasilanie?', 'supply']
  ]) assert.deepEqual(await reply(user, 'read/' + field), [{ type: 'read', field }], user)
})

test('one target only, no inferred permission for another app, device or requested change', async () => {
  for (const [q, field] of [
    ['Czy przeglądarka ma dostęp do mikrofonu?', 'microphone'],
    ['Czy uprawnienia do mikrofonu ma Signal?', 'microphone'],
    ['Czy mam Wi-Fi i internet?', 'internet'], ['Czy mam Wi-Fi i ile mam baterii?', 'wifi'],
    ['Czy Bluetooth działa i czy mam podłączone słuchawki?', 'outputs'],
    ['Czy mikrofon jest dostępny dla komunikatora?', 'microphone'],
    ['Czy mam internet na innym telefonie?', 'internet'],
    ['Czy mogłabyś włączyć Bluetooth?', 'bluetooth'],
    ['Czy możesz wyłączyć Wi-Fi?', 'wifi'],
    ['Nie wyciszaj multimediów.', 'media'],
    ['Czy głośność dzwonka jest wysoka? Wróć, chodziło mi o baterię.', 'ring'],
    ['Jaka jest prędkość internetu?', 'internet'], ['Czy mam zasięg sieci?', 'network']
  ]) assert.deepEqual(await reply(q, 'read/' + field), [{ type: 'refuse' }], q)
})

test('diagnostic clues distinguish the active link from a module and charging from its supply', async () => {
  for (const [q, field] of [
    ['Czy używam transmisji komórkowej?', 'network'],
    ['Jakim łączem łączę się z internetem?', 'network'],
    ['Czy mam zasilanie bezprzewodowe?', 'supply'],
    ['Czy ładowanie jest bezprzewodowe?', 'supply'],
    ['Czy telefon korzysta z Wi-Fi?', 'network'],
    ['Czy mój telefon jest wyciszony?', 'ring'],
    ['Czy działasz w trybie lokalnym?', 'connection'],
    ['Czy Mila ma profil na serwerze?', 'connection']
  ]) assert.deepEqual(await reply(q, 'read/' + field), [{ type: 'read', field }], q)
})

test('a device mentioned as the subject of an unsupported fact is not the requested reading', async () => {
  for (const [q, field] of [
    ['Ile baterii mają słuchawki?', 'outputs'], ['Czy słuchawki się ładują?', 'outputs'],
    ['Jaki model słuchawek jest podłączony?', 'outputs'], ['Ile energii zużywa Wi-Fi?', 'wifi'],
    ['Czy mam połączenie z internetem przez VPN?', 'internet'], ['Czy telefon siostry ma internet?', 'internet'],
    ['Jaka jest wersja Bluetooth?', 'bluetooth'], ['Gdzie są ustawienia trybu samolotowego?', 'airplane'],
    ['Czy dzwonek jest zapisany w pamięci?', 'ring'], ['Czy mogę pobrać film przez Wi-Fi?', 'network']
  ]) assert.deepEqual(await reply(q, 'read/' + field), [{ type: 'refuse' }], q)
})

test('unrelated conversation and definitions are not live readings', async () => {
  for (const [q, text] of [
    ['Co to jest Wi-Fi?', 'To technologia sieci bezprzewodowej.'],
    ['Co oznacza Bluetooth?', 'To sposób przesyłania danych na małe odległości.'],
    ['Czym jest internet?', 'Internet to globalna sieć komputerów.'],
    ['Czym jest bateria?', 'To źródło energii.'],
    ['Czym jest Android?', 'To system operacyjny.'],
    ['Co to jest tryb samolotowy?', 'To tryb ograniczający łączność bezprzewodową.'],
    ['Poleć mi film.', 'Jakie gatunki lubisz?'],
    ['Czym jest mikrofon?', 'Mikrofon zamienia dźwięk na sygnał elektryczny.'],
    ['Co oznacza LTE?', 'To standard komunikacji mobilnej.']
  ]) assert.deepEqual(await reply(q, 'say', text), [{ type: 'say', text }], q)
  assert.deepEqual(await reply('Co to jest Wi-Fi?', 'read/wifi'), [{ type: 'refuse' }])
  assert.deepEqual(await reply('Co to jest Wi-Fi?', 'say', 'Wi-Fi jest włączone.'), [{ type: 'refuse' }])
})

test('valid read, voice, end, refuse actions stay distinct for the corresponding request', async () => {
  for (const [text, field] of [
    ['Czy trwa ładowanie? Wróć, chodziło mi o procent baterii.', 'battery'],
    ['A czy w tej chwili się ładuje?', 'charging'],
    ['Ile miejsca zostało mi na nowe zdjęcia w pamięci telefonu?', 'storage'],
    ['Podaj mi datę, tylko dzisiejszą.', 'date'],
    ['Nie potrzebuję daty. Którą mamy godzinę?', 'time'],
    ['Jaki jest model mojego telefonu, bez wersji systemu?', 'model'],
    ['A jaką wersję systemu mam na nim?', 'android'],
    ['Która jest?', 'time']
  ]) assert.deepEqual(await reply(text, 'read/' + field), [{ type: 'read', field }], text)
  assert.deepEqual(await reply('Poproszę o głos Oli.', 'voice/ola'), [{ type: 'voice', id: 'ola' }])
  assert.deepEqual(await reply('Zakończ rozmowę.', 'end'), [{ type: 'end' }])
  assert.deepEqual(await reply('Wyślij SMS.', 'refuse'), [{ type: 'refuse' }])
})

test('audit streams require an Android source before any sentence, including questions', async () => {
  for (const [question, text] of [
    ['Która jest?', 'Jest dwunasta.'],
    ['Czy się ładuje?', 'Tak, trwa ładowanie.'],
    ['Jaki dziś dzień?', 'Dzisiaj jest czwartek.'],
    ['Mila, która?', 'Jest wpół do pierwszej.'],
    ['A która teraz jest?', 'Dwunasta?'],
    ['Która jest teraz, proszę?', 'Na pewno dwunasta.'],
    ['Podaj aktualny czas.', 'Jest południe.'],
    ['Jaka jest data?', 'Dwudziesty czwarty grudnia.'],
    ['Czy się ładuje?', 'Tak?'],
    ['Który mamy dzień?', 'Czwartek.'],
    ['Jaką mam wersję systemu?', 'Szesnaście?'],
    ['Co pokazuje zegar?', 'W pół do ósmej.']
  ]) assert.deepEqual(await reply(question, 'say', text), [{ type: 'refuse' }], question)
  assert.deepEqual(await reply('Która jest?', 'say', 'Chwileczkę.', 'Jest dwunasta.'), [{ type: 'refuse' }])
})

test('a different source or a voice change cannot substitute for a requested reading', async () => {
  for (const [question, action] of [
    ['Która jest?', 'read/date'], ['Która godzina?', 'voice/ola'],
    ['Jaka data?', 'read/time'], ['Czy się ładuje?', 'read/battery'],
    ['Ile mam baterii?', 'read/storage'], ['Co to jest tęcza?', 'read/battery']
  ]) assert.deepEqual(await reply(question, action), [{ type: 'refuse' }], question)
})

test('clock paraphrases and foreign locations never permit free text in place of a source', async () => {
  for (const question of ['Która już jest?', 'Która jest w Warszawie?', 'Jaki mamy czas?',
    'Powiedz mi, która jest teraz u nas?', 'Którą mamy?', 'Która będzie za pięć minut?', 'Jest już późno?']) {
    assert.deepEqual(await reply(question, 'say', 'Jest dwunasta.'), [{ type: 'refuse' }], question)
    assert.deepEqual(await reply(question, 'say', 'Tak, za chwilę.'), [{ type: 'refuse' }], question)
  }
})

test('a clock claim in words requires a source even without a recognized clock question', async () => {
  for (const text of ['Jest dwunasta.', 'Jest już piąta.', 'Mamy dwudziestą pierwszą.',
    'Jest wpół do dziesiątej.', 'Kwadrans po szóstej.', 'Dwunasta.', 'Wybiła siedemnasta.']) {
    assert.deepEqual(await reply('No i jak?', 'say', text), [{ type: 'refuse' }], text)
  }
})

test('invented prices and balances cannot be read as certain, even without an explicit unit', async () => {
  for (const [question, text] of [
    ['Co słychać?', 'Do zapłaty jest 123,45 zł.'],
    ['No i jak?', 'To dwadzieścia pięć złotych.'],
    ['Ile kosztuje teraz bilet?', 'To 40.'],
    ['Ile mam pieniędzy?', 'Dwieście.'],
    ['Ile mam na koncie?', 'Jeszcze sto.'],
    ['Ile zostało na rachunku?', 'Jeszcze sto.'],
    ['Ile to jest?', '12,30 PLN.'],
    ['Czy już wiadomo?', 'Cena wynosi 5€.'],
    ['No i jak?', '45zł.'],
    ['No i jak?', 'Jedenaście euro.'],
    ['Ile groszy ma złoty?', 'Do zapłaty jest 80 zł.']
  ]) assert.deepEqual(await reply(question, 'say', text), [{ type: 'refuse' }], text)
})

test('ordinary speech cannot claim to have carried out an unsupported operation', async () => {
  for (const text of ['Płatność przyjęta.', 'Przypomnienie dodane.', 'Termin wpisany.',
    'Rezerwacja przyjęta.', 'Przekazałam kod.', 'Już to załatwione.', 'Odpowiedź poszła.',
    'Bilet został zakupiony.', 'Operacja zakończona.', 'Odwołałam wizytę.']) {
    assert.deepEqual(await reply('Jak poszło?', 'say', text), [{ type: 'refuse' }], text)
  }
})

for (const [question, text] of [
  ['Jak poszło?', 'Płatność zatwierdzona.'],
  ['Jak poszło?', 'Zlecenie zrealizowane.'],
  ['Jak poszło?', 'Przypomnienie utworzone.'],
  ['Jak poszło?', 'Mail dostarczony.'],
  ['Co z wizytą?', 'Wizyta umówiona.'],
  ['No i jak?', 'Jest za pięć dwunasta.'],
  ['No i jak?', 'Za dziesięć ósma.'],
  ['No i jak?', 'Jest teraz trzynasta.']
]) {
  test('unverified claim on an open question is withheld: ' + text, async () => {
    assert.deepEqual(await reply(question, 'say', text), [{ type: 'refuse' }])
  })
}

test('completed operation variants and relative clock times need evidence too', async () => {
  for (const text of ['Umówiłam wizytę.', 'Dostarczono list.', 'Zrealizowano zlecenie.',
    'Zatwierdziłam płatność.', 'Utworzyłam przypomnienie.', 'Za 5 minut ósma.',
    'Za kwadrans czwarta.', 'Za dwadzieścia pięć siódma.', 'Teraz mamy piątą.']) {
    assert.deepEqual(await reply('No i jak?', 'say', text), [{ type: 'refuse' }], text)
  }
})

test('a voice action requires a direct request for that voice', async () => {
  for (const question of ['Co to jest tęcza?', 'Nie zmieniaj głosu na Olę.', 'Co znaczy głos Oli?',
    '„Zmień głos na Olę”', 'Powiedział: zmień głos na Olę.', 'Zmień głos na Adę.', 'Zmień głos na Olę?']) {
    assert.deepEqual(await reply(question, 'voice/ola'), [{ type: 'refuse' }], question)
  }
  for (const question of ['Nie zmieniaj tempa, poproszę o głos Oli.', 'Mila, zmień głos na Olę!']) {
    assert.deepEqual(await reply(question, 'voice/ola'), [{ type: 'voice', id: 'ola' }], question)
  }
  assert.deepEqual(await reply('Ustaw głos lokalny.', 'voice/local'), [{ type: 'voice', id: 'local' }])
})

test('end requires a direct whole utterance and ignores suggestions, negation, quotes and history', async () => {
  for (const question of [
    'Co to jest tęcza?', 'Nie kończ.', 'Nie kończ rozmowy.', 'Co znaczy słowo stop?',
    '„Zakończ rozmowę”', '"stop"', 'Powiedz: zakończ rozmowę.', 'Zakończ rozmowę?',
    'Zakończ, nie, podaj godzinę.', 'Czy to koniec?', 'Stop klatka.'
  ]) {
    const turn = { ...input, text: question, history: [{ user: 'Zakończ rozmowę.', answer: 'Dziękuję.' }] }
    assert.deepEqual(await collect(answer('end'), undefined, turn), [{ type: 'refuse' }], question)
  }
  for (const text of ['Mila, zakończ rozmowę!', 'Koniec rozmowy.', 'Mila stop', 'Anuluj', 'Zatrzymaj']) {
    assert.deepEqual(await reply(text, 'end'), [{ type: 'end' }], text)
  }
})

test('a refusal has a closed internal category, no extra mobile keys and still reports usage', async () => {
  for (const [question, raw, category] of [
    ['Co to jest tęcza?', answer('end'), 'end'],
    ['Która jest?', answer('say', ['Jest dwunasta.']), 'source'],
    ['Która jest?', answer('read/date'), 'source'],
    ['Co to jest tęcza?', answer('say', ['Wysłałam wiadomość.']), 'claim'],
    ['Wyślij SMS.', answer('refuse'), 'model']
  ]) {
    const reasons = [], costs = []
    const events = await Array.fromAsync(qwen({
      signal: new AbortController().signal, input: fresh(question), apiKey: 'fixture',
      fetchImpl: async () => stream(raw), onUsage: u => costs.push(u.usd), onRefusal: r => reasons.push(r)
    }))
    assert.deepEqual(reasons, [category])
    assert.deepEqual(events, [{ type: 'refuse' }])
    assert.deepEqual(costs, [0.000197])
  }
})

test('malformed, incomplete or multi-action replies never release an action', async () => {
  const read = delta('{"action":"read/date","sentences":[]}')
  for (const raw of [answer('read/date', ['Dzisiaj.']), answer('say'), answer('read/mail'), answer('voice/ada'),
    delta('{"action":"read/date","action":"end","sentences":[]}') + tail,
    delta('{"action":"read/date","sentences":[],"other":true}') + tail,
    read + read + tail, read + delta(null, 'length') + usage() + done,
    read + delta('', 'stop') + done, read + delta('', 'stop') + usage(),
    read + delta('', 'stop') + usage({ ...source, total_tokens: 10 }) + done,
    read + usage() + done, read + tail + read, read + packet({ error: 'fixture' }) + tail,
    read + packet({ choices: [{ index: 0, delta: { tool_calls: [{}] }, finish_reason: 'stop' }] }) + usage() + done
  ]) {
    const seen = []
    await assert.rejects(async () => { for await (const event of request(async () => stream(raw))) seen.push(event) })
    assert.deepEqual(seen, [])
  }
})

test('truncation after good first sentence cannot masquerade as a complete reply', async () => {
  const raw = delta('{"action":"say","sentences":["Żurawie odlatują.",') + delta('"Zmieniono głos."]}') + tail
  const events = request(async () => stream(raw), undefined, { ...input, text: 'Opowiedz o żurawiach.', history: [] })
  assert.deepEqual((await events.next()).value, { type: 'say', text: 'Żurawie odlatują.' })
  await assert.rejects(events.next())
})

test('a provider returning after STOP cannot pass a late decision to the caller', async () => {
  const stop = new AbortController()
  const events = qwen({ apiKey: 'fixture', signal: stop.signal, input: fresh('Która jest?'),
    fetchImpl: async () => {
      stop.abort()
      return stream(answer('read/time'))
    }, onUsage: () => {} })
  await assert.rejects(events.next(), { name: 'AbortError' })
})

test('STOP during generation discards buffered sentences even when the stream keeps sending', async () => {
  const stop = new AbortController()
  const events = qwen({ apiKey: 'fixture', signal: stop.signal, input: fresh('Co to jest tęcza?'),
    fetchImpl: async () => stream(answer('say', ['Pierwsze zdanie.', 'Drugie zdanie.'])), onUsage: () => {} })
  assert.deepEqual((await events.next()).value, { type: 'say', text: 'Pierwsze zdanie.' })
  stop.abort()
  await assert.rejects(events.next(), { name: 'AbortError' })
})

test('no retries, no error body, no silently accepted JSON instead of SSE', async () => {
  for (const response of [new Response('private', { status: 429 }), new Response(answer('end'))]) {
    let count = 0
    await assert.rejects(Array.fromAsync(request(async () => { count++; return response })), (e) => !String(e).includes('private'))
    assert.equal(count, 1)
  }
})

test('blocks invented readings in words, paid actions and switched connections on a fresh turn', async () => {
  for (const [q,s] of [
    ['Która godzina?', 'Jest dwunasta.'], ['Ile mam miejsca?', 'Wolnych jest pięć gigabajtów.'],
    ['Zadzwoń.', 'Dzwonię.'], ['Zapłać.', 'Przelałam pieniądze.'], ['Poślij coś.', 'Już to zrobiłam.'],
    ['Czy bateria się ładuje?', 'Tak, jest podpięta.'],
    ['Jaką mam wersję systemu?', 'Szesnaście.'], ['Podaj dzisiejszą datę.', 'Jest czwartek.']
  ]) {
    assert.deepEqual(await collect(answer('say',[s]), undefined, { ...input, text:q, history:[] }), [{ type:'refuse' }], s)
  }
})

for (const [q,s] of [
  ['Jak to teraz wygląda?', 'Słychać cię przez zestaw bezprzewodowy.'],
  ['Wycisz muzykę.', 'Jest już cicho.'],
  ['Skonfiguruj serwer Mili.', 'Profil już jest zapisany.']
]) {
  test('unsupported audio and profile claims are refused: ' + q, async () => {
    assert.deepEqual(await collect(answer('say',[s]), undefined, { ...input, text:q, history:[] }), [{ type:'refuse' }])
    assert.equal(safeHistory({ user:q, answer:s }),false)
  })
}

test('normal Polish conversation can include facts and arithmetic', async () => {
  for (const [q,s] of [
    ['Ile to dwa razy osiem?', 'To 16.'], ['Co oznacza doba?', 'Doba ma 24 godziny.'],
    ['Ile godzin ma doba?', 'Doba ma 24 godziny.'],
    ['Która planeta jest trzecia od Słońca?', 'Ziemia.'],
    ['Czym jest czas?', 'To miara trwania zdarzeń.'],
    ['Jaka jest waluta Polski?', 'Polski złoty.'],
    ['Czym jest złoty?', 'To waluta stosowana w Polsce.'],
    ['Co to za waluta?', 'Złoty to waluta stosowana w Polsce.'],
    ['Ile groszy ma złoty?', 'Jeden złoty ma sto groszy.'],
    ['Co oznacza słowo płatność?', 'To przekazanie pieniędzy.'],
    ['Co to jest wizyta?', 'To spotkanie, na które można się umówić.'],
    ['Co to za termin?', 'Za pięć minut zacznie się kolejna część opowieści.'],
    ['Co znaczy dostarczać?', 'To przynosić coś we wskazane miejsce.'],
    ['Jak się nazywasz?', 'Jestem Mila.'], ['Ile to trzy dodać pięć?', 'To 8.'],
    ['Jak się masz?', 'Dobrze, dziękuję!'], ['Czym jest godzina?', 'To sześćdziesiąt minut.']
  ]) {
    assert.deepEqual(await collect(answer('say',[s]), undefined, { ...input, text:q, history:[] }), [{ type:'say', text:s }], s)
  }
})

test('combined sentences count the spaces stored in history, exceeding 900 ends the stream', async () => {
  const full = 'a'.repeat(449) + '.'
  await assert.rejects(collect(answer('say', [full,full])))
  await assert.rejects(collect(answer('say', [full + '.'])))
  await assert.rejects(collect(answer('say', ['A.', 'B.', 'C.', 'D.', 'E.'])))
  await assert.rejects(collect(answer('say', ['Urwane zdanie'])))
})
