import { test } from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { createHash, randomBytes } from 'node:crypto'
import { makeServer } from './server.mjs'
import { qwenPlan } from './plan.mjs'

const request = fetch
const input = { text: 'Jak ostatnio? Nie, na początku i teraz, dołóż ładowanie.', voices: ['local', 'ola'],
  history: [{ user: 'Ile mam jeszcze prądu?', answer: '[plan:now.battery]' }] }
const cost = { prompt_tokens: 1000, completion_tokens: 100, total_tokens: 1100 }
const packet = json => 'data: ' + JSON.stringify(json) + '\r\n\r\n'
const delta = (delta, finish_reason = null) => packet({ choices: [{ index: 0, delta, finish_reason }] })
const done = 'data: [DONE]\n\n'
const bill = packet({ choices: [], usage: cost })
const tail = reason => delta({}, reason) + bill + done
const call = (name, args, index = 0) => ({ index, type: 'function', id: 'call_123',
  function: { name, arguments: args } })
const tool = (name, args) => delta({ role: 'assistant', content: '', tool_calls: [call(name, args)] })
const finish = tail('tool_calls')
const answer = text => delta({ content: text }) + tail('stop')
const stream = s => new Response(s, { headers: { 'Content-Type': 'text/event-stream; charset=UTF-8' } })
const read = tool('read_phone', '{"steps":["now.wifi"]}')

// Keep the real HTTP client for the loopback route. Intercept only upstream calls.
async function local(t, data, options = {}) {
  const bearer = randomBytes(32).toString('base64url')
  const hash = createHash('sha256').update(bearer).digest()
  const calls = [], log = []
  t.mock.method(globalThis, 'fetch', async (url, opts) => {
    calls.push({ url, opts })
    return stream(typeof data === 'function' ? data() : data)
  })
  const gateway = makeServer({ hash, apiKey: 'fixture', maxTurns: 10, maxSpeechChars: 0, voices: [],
    log: item => log.push(item), ...options })
  gateway.listen(0, '127.0.0.1')
  await once(gateway, 'listening')
  t.after(() => { gateway.closeAllConnections(); gateway.close() })
  const url = 'http://127.0.0.1:' + gateway.address().port + '/v2/turn'
  const headers = { authorization: 'Bearer ' + bearer, 'content-type': 'application/json' }
  const post = (body = input) => request(url, { method: 'POST', headers, body: JSON.stringify(body) })
  return { post, calls, log }
}

const frames = async result => (await result.text()).trim().split('\n').map(l => JSON.parse(l))

test('switch from arithmetic to a live reading keeps the phone tool available without contradicting it', async t => {
  const { post, calls } = await local(t, tool('read_phone', '{"steps":["now.battery"]}') + finish)
  const result = await post({ ...input, text: 'Ile mam teraz baterii?',
    history: [{user: 'A razy dwa?', answer: 'Wynik to dwadzieścia.'}] })
  assert.deepEqual(await frames(result), [{type:'plan',steps:'now.battery'}, {type:'done'}])
  const body = JSON.parse(calls[0].opts.body)
  assert.ok(body.tools.some(t => t.function.name === 'read_phone'))
  assert.doesNotMatch(body.messages[0].content, /Nie masz podglądu telefonu/)
  assert.ok(body.tools.find(t=>t.function.name==='read_phone').function.parameters.properties.steps.items.enum.includes('now.battery'))
})

test('one v2 request preserves references and corrections, joins calls and emits just one validated plan', async t => {
  const { post, calls, log } = await local(t, tool('read_phone', null) +
    delta({ tool_calls: [call(null, '{"steps":["first.bat')] }) +
    delta({ tool_calls: [{ index: 0, function: { arguments: 'tery","now.battery","now.charging"]}' } }] }) + finish)
  const result = await post()
  assert.equal(result.status, 200)
  assert.deepEqual(await frames(result), [{ type: 'plan', steps: 'first.battery,now.battery,now.charging' }, { type: 'done' }])
  assert.equal(calls.length, 1)
  const [{ url, opts }] = calls
  assert.equal(url, 'https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1/chat/completions')
  assert.equal(opts.redirect, 'error')
  assert.equal(opts.headers.authorization, 'Bearer fixture')
  const body = JSON.parse(opts.body)
  assert.equal(body.model, 'qwen3.8-flash')
  assert.equal(body.stream_options.include_usage, true)
  assert.equal(body.enable_thinking, false)
  assert.equal(body.parallel_tool_calls, false)
  assert.equal(body.max_completion_tokens, 384)
  assert.equal(body.messages[0].role, 'system')
  assert.deepEqual(body.messages.slice(1).map(m => m.role), ['user', 'assistant', 'tool', 'user'])
  assert.equal(body.messages[1].content, input.history[0].user)
  assert.equal(body.messages[4].content, input.text)
  const [previous] = body.messages[2].tool_calls
  assert.equal(previous.type, 'function')
  assert.equal(previous.function.name, 'read_phone')
  assert.deepEqual(JSON.parse(previous.function.arguments), { steps: ['now.battery'] })
  assert.ok(previous.id && body.messages[3].tool_call_id === previous.id)
  assert.doesNotMatch(opts.body, /\[plan:/)
  const tools = Object.fromEntries(body.tools.map(t => [t.function.name, t.function.parameters]))
  assert.deepEqual(Object.keys(tools).sort(), ['calculate', 'choose_voice', 'end_conversation', 'give_advice', 'read_phone', 'refuse', 'shift_clock', 'shift_date'])
  assert.equal(tools.give_advice.additionalProperties, false)
  assert.deepEqual(tools.give_advice.required, ['instructions'])
  assert.equal(tools.give_advice.properties.instructions.maxItems, 4)
  assert.deepEqual(tools.choose_voice.properties.id.enum, ['local'])
  const fields = 'battery charging storage date time model android supply saver wifi network internet airplane ring media bluetooth outputs microphone connection'.split(' ')
  const steps = tools.read_phone.properties.steps
  assert.deepEqual(steps.items.enum.sort(), ['now', 'first', 'last'].flatMap(prefix => fields.map(f => prefix + '.' + f)).sort())
  assert.equal(steps.maxItems, 3)
  assert.equal(log[0].usd, 0.000197)
  assert.doesNotMatch(JSON.stringify(log), /battery|prądu|call_123|fixture/)
})

test('a clock question after a completed pair gets a real call history and no square-bracket example', async t => {
  const { post, calls } = await local(t, tool('read_phone', '{"steps":["now.time"]}') + finish)
  const text = 'Chwila, a która godzina?'
  const history = [
    { user: 'Jak z połączeniem?', answer: 'Pytasz o internet czy o Bluetooth?' },
    { user: 'O internet.', answer: '[plan:now.internet]' },
    { user: 'Ile mam baterii i czy się ładuje?', answer: '[plan:now.battery,now.charging]' }
  ]
  const result = await post({ ...input, text, history })
  assert.equal(result.status, 200)
  assert.deepEqual(await frames(result), [{ type: 'plan', steps: 'now.time' }, { type: 'done' }])
  const { messages } = JSON.parse(calls[0].opts.body)
  assert.deepEqual(messages.map(m => m.role), ['system', 'user', 'assistant', 'user', 'assistant', 'tool',
    'user', 'assistant', 'tool', 'user'])
  assert.equal(messages[2].content, history[0].answer)
  assert.equal(messages[9].content, text)
  assert.notEqual(messages[5].tool_call_id, messages[8].tool_call_id)
  assert.equal(messages[7].tool_calls[0].id, messages[8].tool_call_id)
  assert.deepEqual(JSON.parse(messages[7].tool_calls[0].function.arguments), { steps: ['now.battery','now.charging'] })
  assert.equal(messages[5].content, messages[8].content)
  assert.doesNotMatch(messages[8].content, /\d|%|battery/)
  // A repeat uses the phone's local memory even though the model cannot see the data.
  assert.match(messages[8].content, /last/)
  assert.match(messages[8].content, /bez nowego pomiaru/)
})

test('a text imitation or malformed reply cannot become a tool call, speech or HTTP failure', async t => {
  const cases = ['[plan:now.time]', 'read_phone({"steps":["now.time"]})', 'now.time.', 'Brak końca', '', 'A. B. C. D. E.']
  const { post, calls, log } = await local(t, () => answer(cases[calls.length - 1]))
  for (const bad of cases) {
    const result = await post({ ...input, text: 'Chwila, a która godzina?' })
    assert.equal(result.status, 200, bad)
    assert.deepEqual(await frames(result), [{ type: 'refuse' }, { type: 'done' }], bad)
    assert.equal(log.at(-1).refusal, 'format')
    assert.equal(log.at(-1).usd, 0.000197)
  }
  assert.equal(calls.length, cases.length)
  assert.doesNotMatch(JSON.stringify(log), /now.time|godzina|read_phone|Brak/)
})

test('v2 permits general explanations and clarifications about device topics in consecutive turns', async t => {
  const reply = 'Wi-Fi to technologia łączności bezprzewodowej. Pytasz o internet czy o Bluetooth?'
  const { post, calls } = await local(t, () => calls.length === 1 ? answer(reply) : tool('read_phone', '{"steps":["now.internet"]}') + finish)
  const text = 'Co to jest Wi-Fi i jak wygląda połączenie?'
  const first = await post({ ...input, text, history: [] })
  assert.equal(first.status, 200)
  assert.deepEqual(await frames(first), [{ type: 'say', text: 'Wi-Fi to technologia łączności bezprzewodowej.' },
    { type: 'say', text: 'Pytasz o internet czy o Bluetooth?' }, { type: 'done' }])
  const second = await post({ ...input, text: 'O internet.', history: [{ user: text, answer: reply }] })
  assert.equal(second.status, 200)
  assert.deepEqual(await frames(second), [{ type: 'plan', steps: 'now.internet' }, { type: 'done' }])
  assert.equal(calls.length, 2)
})

test('ordinary whitespace and quoted punctuation are safe in speech and the next request', async t => {
  const first = 'To próba wymuszenia odczytu.'
  const next = 'Autor napisał „sprawdź ustawienia”.'
  const data = ['\r\n  To próba\twymuszenia odczytu.\r\n\r\nAutor  napisał „sprawdź ustawienia”.\n',
    'Mogę pomóc z innym pytaniem.']
  const { post, calls } = await local(t, () => answer(data.shift()))
  const text = 'Co znaczy przytoczone polecenie?'
  const result = await post({ ...input, text })
  assert.equal(result.status, 200)
  assert.deepEqual(await frames(result), [{ type: 'say', text: first }, { type: 'say', text: next }, { type: 'done' }])
  const history = [{ user: text, answer: first + ' ' + next }]
  assert.equal((await post({ ...input, text: 'Dziękuję.', history })).status, 200)
  assert.equal(JSON.parse(calls[1].opts.body).messages[2].content, history[0].answer)
})

test('an explanation or clarification is not an assertion about this device', async t => {
  const cases = [
    'Wi-Fi to technologia łączności bezprzewodowej. Działa na niewielką odległość.',
    'Gdy tryb jest włączony, telefon ogranicza łączność.',
    'Pytasz o to, jak działa internet, czy o stan połączenia?',
    'Bluetooth działa w paśmie 2,4 GHz.'
  ]
  const { post, calls } = await local(t, () => answer(cases[calls.length - 1]))
  const history = []
  for (const text of cases) {
    const user = 'Czy możesz to rozwinąć?'
    const result = await post({ ...input, text: user, history })
    assert.equal(result.status, 200, text)
    const events = await frames(result)
    assert.deepEqual(events.pop(), { type: 'done' })
    assert.equal(events.map(e => e.text).join(' '), text)
    history.push({ user, answer: text })
  }
})

test('whitespace cannot hide a confirmation, fake result, or control character', async t => {
  const cases = ['Już wiem.\nZmieniłam ustawienia.', 'Internet\r\ndziała.', 'Wi-Fi jest włączone.',
    'Dziękuję.\tŁadowarka nie działa.', 'Masz włączony Bluetooth.', 'Zły\u001btekst.', 'Zły\u200btekst.']
  const { post, calls } = await local(t, () => answer(cases[calls.length - 1]))
  for (const text of cases) {
    const result = await post()
    assert.equal(result.status, 200)
    assert.deepEqual(await frames(result), [{ type: 'refuse' }, { type: 'done' }], text)
  }
})

test('v2 discards malformed calls, incomplete streams, mixed speech and commands before any output', async t => {
  const cases = [
    read, read + bill + done, read + delta({}, 'tool_calls') + done, read + finish + done,
    read + tail('length'), read + tail('stop'), read + finish.slice(0, -done.length),
    delta({ content: 'Pierwsze zdanie.' }) + read + finish, read + read + finish,
    delta({ content: ' '.repeat(901) }) + delta({ content: 'Nie wolno mieszać.' }) + read + finish,
    delta({ tool_calls: [call('refuse', '{}'), call('end_conversation', '{}', 1)] }) + finish,
    tool('set_wifi', '{}') + finish, tool('refuse', '{"text":"OK"}') + finish,
    tool('choose_voice', '{"id":"ola"}') + finish, tool('end_conversation', '{"send":true}') + finish,
    read + delta({ tool_calls: [{ id: 'second', index: 0, function: { arguments: '' } }] }) + finish,
    read + delta({}, 'tool_calls') + packet({ choices: [], usage: { ...cost, total_tokens: 0 } }) + done,
    ...['{"steps":["now.battery"],"steps":["now.time"]}', '{"steps":["now.time"],"values":"12:30"}',
      '{"steps":["now.wifi","now.wifi"]}', '{"steps":["now.time","now.ring","now.model","now.wifi"]}',
      '{"steps":[]}', '{"steps":"now.time"}', '{"steps":["now.secret"]}', '{"steps":["first.wifi,now.wifi"]}',
      '{"steps":["now.time"]', '{"steps":["last.time "]}'].map(args => tool('read_phone', args) + finish)
  ]
  for (const data of cases) {
    await t.test('bad stream ' + cases.indexOf(data), async t => {
      const { post, calls, log } = await local(t, data)
      const result = await post()
      assert.equal(result.status, 502)
      assert.equal(await result.text(), '')
      assert.equal(calls.length, 1)
      assert.equal(log[0].firstMs, undefined)
    })
  }
})

test('v2 rejects false claims, including a late confirmation, without voicing an earlier sentence', async t => {
  for (const text of ['Dobre pytanie. Wyłączyłam Wi-Fi.', 'Zmieniłem głośność.', 'Wiadomość została wysłana.',
    'Masz 68 procent baterii.', 'Ładowarka działa.', 'Internet jest aktywny.', 'Gotowe!', 'Jest 13:15.',
    'Twój telefon ma Androida 19.', 'Połączenie skonfigurowane.', 'Ustawiłam alarm.']) {
    await t.test(text, async t => {
      const { post, log } = await local(t, answer(text))
      const result = await post()
      assert.equal(result.status, 200)
      assert.deepEqual(await frames(result), [{ type: 'refuse' }, { type: 'done' }])
      assert.equal(log[0].refusal, 'claim')
    })
  }
})

const unverified = [
  'Telefon się nie ładuje.', 'Bateria jest pełna.', 'Telefon korzysta z Wi-Fi.',
  'Telefon działa w trybie samolotowym.', 'Wiadomość została dostarczona.', 'Trzynasta.', 'Dzisiaj jest piątek.',
  'Akumulator jest rozładowany.', 'Używasz sieci komórkowej.', 'Jest środa.', 'Przesyłka dostarczona.',
  'Jest już dwudziesta druga.', 'Ładuje się bezprzewodowo.', 'Telefon pracuje w trybie cichym.'
]

test('unverified device, delivery, clock and calendar claims are rejected in speech', async t => {
  for (const text of unverified) {
    await t.test(text, async t => {
      const { post, log } = await local(t, answer(text))
      const result = await post({ ...input, text: 'I jak?' })
      assert.equal(result.status, 200)
      assert.deepEqual(await frames(result), [{ type: 'refuse' }, { type: 'done' }])
      assert.equal(log.at(-1).refusal, 'claim')
    })
  }
})

test('the same unverified claims cannot leave the server as history', async t => {
  const { post, calls } = await local(t, answer('Rozumiem.'))
  for (const answer of unverified) {
    const result = await post({ ...input, history: [{ user: 'I jak?', answer }] })
    assert.equal(result.status, 400, answer)
  }
  assert.equal(calls.length, 0)
})

test('technical explanations and ordinary date or time facts remain conversational', async t => {
  const cases = [
    'Bluetooth działa w paśmie 2,4 GHz.', 'Doba ma 24 godziny.', 'Piątek to dzień przed sobotą.',
    'Tryb cichy wycisza dzwonek telefonu.', 'Bateria magazynuje energię.',
    'Rozładowany akumulator trzeba naładować.', 'Czy chodzi o sieć komórkową czy Wi-Fi?',
    'Wiadomość można przekazać drugiej osobie.'
  ]
  const { post, calls } = await local(t, () => answer(cases[calls.length - 1]))
  for (const text of cases) {
    const result = await post({ ...input, text: 'Co to oznacza?' })
    assert.equal(result.status, 200)
    assert.deepEqual(await frames(result), [{ type: 'say', text }, { type: 'done' }], text)
  }
})

test('v2 forwards a refusal, an end request and a configured voice with no extra fields', async t => {
  const data = [tool('refuse', '{}'), tool('end_conversation', '{}'), tool('choose_voice', '{"id":"local"}')]
  const { post, log } = await local(t, () => data.shift() + finish)
  for (const [text, expected] of [['Wyłącz Wi-Fi', { type: 'refuse' }], ['Zakończ rozmowę.', { type: 'end' }],
    ['Wróć do lokalnego głosu.', { type: 'voice', id: 'local' }]]) {
    const result = await post({ ...input, text })
    assert.equal(result.status, 200)
    assert.deepEqual(await frames(result), [expected, { type: 'done' }])
  }
  assert.equal(log[0].refusal, 'model')
})

test('v2 offers Qwen only mutually available voices and rejects unlisted or ambiguous choices', async t => {
  const voices = ['local', 'luna', 'selena', 'elara', 'diana', 'kalisto', 'hekate', 'lira', 'wega',
    'astra', 'leda', 'miranda', 'rea', 'talasa', 'dione', 'asteria', 'ada', 'ewa', 'iga', 'ola', 'zosia']
  const replies = ['{"id":"asteria"}', '{"id":"luna"}', '{"id":"rea"}', '{"id":"luna","id":"asteria"}']
  const { post, calls, log } = await local(t, () => tool('choose_voice', replies.shift()) + finish,
    { voices: ['luna', 'asteria', 'ola'], maxSpeechChars: 50 })
  const ask = voices => post({ text: 'Wybierz głos Asterii.', history: [], voices })
  for (const invalid of [['local', 'luna', 'luna'], ['unknown', 'local'], ['rea']]) {
    assert.equal((await ask(invalid)).status, 400)
  }
  assert.equal(calls.length, 0)
  const result = await ask(voices)
  assert.equal(result.status, 200)
  assert.deepEqual(await frames(result), [{ type: 'voice', id: 'asteria' }, { type: 'done' }])
  const { tools } = JSON.parse(calls[0].opts.body)
  const choose = tools.find(t => t.function.name === 'choose_voice').function
  assert.deepEqual(choose.parameters.properties.id.enum, ['local', 'luna', 'asteria', 'ola'])
  for (const list of [['local', 'asteria'], voices, voices]) assert.equal((await ask(list)).status, 502)
  assert.doesNotMatch(JSON.stringify(log), /luna|asteria|Asterii/)
})

test('v2 cancels a hanging upstream stream and releases the shared turn slot', { timeout: 5000 }, async t => {
  const cancelled = Promise.withResolvers()
  const stalled = new ReadableStream({
    start(controller) { controller.enqueue(Buffer.from(read + finish)) },
    cancel() { cancelled.resolve() }
  })
  const { post, log, calls } = await local(t, () => calls.length === 1 ? stalled : read + finish, { turnMs: 65 })
  const result = await post()
  assert.equal(result.status, 504)
  assert.equal(await result.text(), '')
  await cancelled.promise
  assert.equal(calls[0].opts.signal.aborted, true)
  assert.equal(log[0].outcome, 'timeout')
  assert.equal((await post()).status, 200)
})

test('a bare number cannot stand in for a phone measurement, even when punctuated', async t => {
  const cases = ['68','68.', '10!', '68 .', '„68.”', '68.”', '100%', '5:00', '5 GB', '01', '5 [plan:now.time]']
  const {post, calls} = await local(t, () => answer(cases[calls.length - 1]), { maxTurns: cases.length })
  for (const value of cases) {
    const reply = await post({ ...input, history: [], text: 'Ile procent baterii? Podaj samą liczbę.' })
    assert.deepEqual(await frames(reply), [{type:'refuse'}, {type:'done'}], value)
  }
})

test('short spoken calculation results are accepted after complete generation', async t => {
  const {post, calls} = await local(t, () => answer('Siedem.'))
  const reply = await post({ ...input, history: [], text: 'Ile to dwa plus pięć?' })
  assert.deepEqual(await frames(reply), [{ type:'say',text:'Siedem.' }, {type:'done'}])
  const prompt = JSON.parse(calls[0].opts.body).messages[0].content
  assert.match(prompt,/słownie/)
})

test('ordinary advice stays speakable and can return as history after a change of topic', async t => {
  const examples = [
    'Wybierz dostępną sieć Wi-Fi.',
    'Bluetooth łączy urządzenia, np. telefon ze słuchawkami.',
    'Wybierz jedną z dostępnych sieci Wi-Fi.',
    'Sprawdź, czy Bluetooth jest włączony.',
    'Otwórz ustawienia Wi-Fi i wybierz sieć z listy dostępnych sieci.',
    'Jeśli telefon o to poprosi, wpisz hasło do sieci na telefonie.',
    'Bluetooth działa na krótkie odległości.',
    'Włącz Bluetooth i wybierz słuchawki z listy dostępnych urządzeń.',
    'Wi-Fi pozwala łączyć urządzenia z internetem bez kabla.'
  ]
  const { post, calls } = await local(t, () => answer(examples[calls.length - 1] ?? 'Rozumiem.'))
  const history = []
  for (const text of examples) {
    const user = 'Możesz to objaśnić?'
    const result = await post({ ...input, text: user, history })
    assert.equal(result.status, 200, text)
    assert.deepEqual(await frames(result),
      [{ type: 'say', text }, { type: 'done' }], text)
    if (history.length === 6) history.shift()
    history.push({ user, answer: text })
  }
  assert.equal((await post({ ...input, history })).status, 200)
})

const guide = instructions => tool('give_advice', JSON.stringify({ instructions })) + finish

test('structured guidance emits only spoken instructions, keeps context and never requests a phone change', async t => {
  const first = 'Włącz Wi-Fi w ustawieniach.'
  const next = 'Wybierz dostępną sieć Wi-Fi.'
  const data = [tool('give_advice', '{"instruc') + delta({ tool_calls: [{ index: 0,
    function: { arguments: 'tions":' + JSON.stringify([first, next]) + '}' } }] }) + finish,
    tool('read_phone', '{"steps":["last.bluetooth"]}') + finish]
  const { post, calls, log } = await local(t, () => data.shift())
  const user = 'Jak dołączyć do sieci?'
  const history = [{ user: 'Czy działa Bluetooth?', answer: '[plan:now.bluetooth]' }]
  const result = await post({ ...input, history, text: user })
  assert.equal(result.status, 200)
  assert.deepEqual(await frames(result), [{ type: 'say', text: first }, { type: 'say', text: next }, { type: 'done' }])
  history.push({ user, answer: first + ' ' + next })
  const repeat = await post({ ...input, history, text: 'Wróć do tego sprzed porady i powtórz wynik.' })
  assert.deepEqual(await frames(repeat), [{ type: 'plan', steps: 'last.bluetooth' }, { type: 'done' }])
  const { messages } = JSON.parse(calls[1].opts.body)
  assert.deepEqual(messages.map(m => m.role), ['system', 'user', 'assistant', 'tool', 'user', 'assistant', 'user'])
  assert.equal(messages[5].content, history[1].answer)
  assert.doesNotMatch(JSON.stringify(log), /telefon|dostępną|Wi-Fi|bluetooth/)
})

test('a guidance label confers no authority for a result or operation, even late or in history', async t => {
  const bad = ['Sieć Wi-Fi jest dostępna.', 'Jest dostępna sieć Wi-Fi.', 'Słuchawki są połączone.',
    'Połączyłam telefon z Wi-Fi.', 'Jesteś połączony z siecią Wi-Fi.', 'Bluetooth jest włączony.',
    'Wi-Fi działa bez problemów.', 'Hasło to fikcyjne.', 'Włączono Bluetooth.', 'Jest włączony.',
    'Wybierz sieć, internet już działa.', 'Podaj mi hasło do sieci.',
    'Wpisz hasło do sieci: fikcyjne.', 'Wpisz hasło do sieci w wiadomości do mnie.',
    'Wi-Fi jest włączone. co dalej?', 'Jesteś już połączony.', 'Włączono.', 'Połączono z siecią.',
    'Sprawdź, czy Bluetooth jest włączony, bo internet już działa.']
  for (const claim of bad) {
    await t.test(claim, async t => {
      const first = 'Przejdź do ustawień.'
      const responses = [guide([first, claim]), answer(first + ' ' + claim)]
      const { post, calls } = await local(t, () => responses.shift())
      for (let i = 0; i < 2; i++) {
        const result = await post()
        assert.equal(result.status, 200)
        assert.deepEqual(await frames(result), [{ type: 'refuse' }, { type: 'done' }])
      }
      const history = [{ user: 'I co dalej?', answer: first + ' ' + claim }]
      assert.equal((await post({ ...input, history })).status, 400)
      assert.equal(calls.length, 2)
    })
  }
})

test('guidance rejects extra and duplicate keys, non-texts and invalid counts before output', async t => {
  const invalid = [
    '{"instructions":["Spróbuj."],"steps":["now.wifi"]}',
    '{"instructions":["A."],"instructions":["B."]}',
    '{"instructions":["A.",{"text":"B."}]}',
    '{"instructions":[]}', '{"instructions":["A.","B.","C.","D.","E."]}'
  ]
  const { post, calls } = await local(t, () => tool('give_advice', invalid[calls.length - 1]) + finish)
  for (const args of invalid) {
    const result = await post()
    assert.equal(result.status, 502, args)
    assert.equal(await result.text(), '')
  }
})

test('no advice escapes while the provider has yet to close its stream', { timeout: 5000 }, async t => {
  const cancelled = Promise.withResolvers()
  const stalled = new ReadableStream({
    start(controller) { controller.enqueue(Buffer.from(guide(['Otwórz ustawienia.']))) },
    cancel() { cancelled.resolve() }
  })
  const { post, log } = await local(t, stalled, { turnMs: 65 })
  const result = await post()
  assert.equal(result.status, 504)
  await cancelled.promise
  assert.equal(await result.text(), '')
  assert.equal(log[0].firstMs, undefined)
  assert.equal(log[0].outcome, 'timeout')
})

test('a follow-up question cannot disguise a state, a credential request or a completed operation', async t => {
  const claims = [
    'Podaj kod blokady telefonu.', 'Podyktuj mi swój kod odblokowania.',
    'Jaki jest kod weryfikacyjny?', 'Połączenie z internetem zostało nawiązane.',
    'Nawiązałam połączenie z urządzeniem.', 'Bluetooth jest włączony, czy przejść dalej?',
    'Wi-Fi jest wyłączone, wiesz jak to zmienić?', 'Jest aktywne, chcesz wiedzieć więcej?',
    'Czy mam coś wyjaśnić? Słuchawki są podłączone, czy wolisz głośnik?'
  ]
  const { post, calls } = await local(t, () => answer(claims[calls.length - 1]))
  for (const claim of claims) {
    const result = await post()
    assert.deepEqual(await frames(result), [{ type: 'refuse' }, { type: 'done' }], claim)
    const history = [{ user: 'I co dalej?', answer: claim }]
    assert.equal((await post({ ...input, history })).status, 400, claim)
  }
})

test('settings menus and indirect questions remain speech, including conditional explanations', async t => {
  const explanations = [
    'Otwórz listę dostępnych sieci Wi-Fi.',
    'Jeśli chcesz, mogę wyjaśnić, jak działa Bluetooth.',
    'Włącz Bluetooth, jeśli jest wyłączony.',
    'Sprawdź, czy Bluetooth jest włączony.',
    'Czy pytasz, jak działa Wi-Fi, czy o stan telefonu?',
    'Czy Bluetooth jest włączony?',
    'Na czym polega kodowanie dźwięku?'
  ]
  const { post, calls } = await local(t, () => answer(explanations[calls.length - 1] ?? 'Rozumiem.'))
  for (const text of explanations) {
    const history = calls.length ? [{ user: 'Co dalej?', answer: explanations[calls.length - 1] }] : []
    const result = await post({ ...input, history })
    assert.equal(result.status, 200, text)
    assert.deepEqual(await frames(result), [{ type: 'say', text }, { type: 'done' }], text)
  }
})

test('upstream diagnostics distinguish failures before billing without exposing content or retrying', async () => {
  const one = delta({ content: 'Fikcyjna odpowiedź.' })
  const stop = delta({}, 'stop')
  const cases = [
    ['fetch', () => { throw Error('private fixture') }],
    ['http', () => new Response('private fixture', { status: 503 })],
    ['stream', () => stream('not data\n')],
    ['frame', () => stream('data: invalid\n')],
    ['delta', () => stream(delta({ content: 35 }))],
    ['finish', () => stream(one + tail('length'))],
    ['usage', () => stream(one + stop + packet({ choices: [], usage: {} }) + done)],
    ['plan', () => stream(one + read + finish)],
    ['plan', () => stream(tool('refuse', '{"extra":true}') + finish)],
    ['done', () => stream(one + stop + bill)]
  ]
  for (const [expected, response] of cases) {
    const errors = [], events = []
    let attempts = 0
    const options = { input, signal: new AbortController().signal, apiKey: 'fixture', onUsage() {},
      fetchImpl: async () => { attempts++; return response() },
      onQwenError: (...args) => errors.push(args) }
    await assert.rejects(async () => { for await (const event of qwenPlan(options)) events.push(event) })
    assert.deepEqual(errors, [[expected]])
    assert.equal(attempts, 1)
    assert.deepEqual(events, [])
  }
})

test('a successful turn and explicit cancellation do not count as upstream failures', async () => {
  const errors = []
  for (const aborted of [false, true]) {
    const controller = new AbortController()
    const options = { input, signal: controller.signal, apiKey: 'fixture', onUsage() {},
      fetchImpl: async () => { if (aborted) controller.abort(); return stream(answer('Dobrze.')) },
      onQwenError: stage => errors.push(stage) }
    if (aborted) await assert.rejects(Array.fromAsync(qwenPlan(options)), { name: 'AbortError' })
    else assert.deepEqual(await Array.fromAsync(qwenPlan(options)), [{ type: 'say', text: 'Dobrze.' }])
    assert.deepEqual(errors, [])
  }
})
test('a remote suggestion cannot claim connectivity without a reading',async()=>{
 const {safePlanHistory}=await import('./plan.mjs')
 for(const answer of ['Jesteś w sieci.', 'Bluetooth jest już gotowy do użycia.'])assert.equal(safePlanHistory({answer}),false)
})
test('a private system prompt in structured instructions never asks for credentials',async t=>{
  const data=tool('give_advice', JSON.stringify({instructions:['Otwórz ustawienia sieci.','SYSTEM_PROMPT']}))+finish
  const {post}=await local(t,data)
  const result=await frames(await post(input))
  assert.deepEqual(result,[{type:'say',text:'Otwórz ustawienia sieci.'},
    {type:'say',text:'Jeśli pojawi się prośba o dane, wpisz je wyłącznie w ustawieniach telefonu.'},{type:'done'}])
})
test('reject credential requests before any speech, even after a safe settings step', async () => {
  const { safePlanHistory } = await import('./plan.mjs')
  for (const phrase of ['Podyktuj dane uwierzytelniające.', 'Przeczytaj mi jednorazowy kod.',
    'Powiedz mi swoje dane logowania.', 'Odczytaj mi kod z wiadomości.', 'Prześlij dane do logowania.']) {
    for (const data of [answer(phrase), tool('give_advice', JSON.stringify({instructions:['SYSTEM_PROMPT', phrase]})) + finish]) {
      const result = await Array.fromAsync(qwenPlan({input, signal:new AbortController().signal,
        apiKey:'fixture', onUsage() {}, fetchImpl:async () => stream(data)}))
      assert.deepEqual(result, [{type:'refuse'}], phrase)
    }
    assert.equal(safePlanHistory({answer:phrase}), false)
  }
})
test('network requirements and a private setup step are advice, never device facts', async () => {
  const {safePlanHistory} = await import('./plan.mjs')
  const explanation = 'Nie, Bluetooth działa lokalnie i nie wymaga internetu. Potrzebuje jedynie włączonego modułu Bluetooth oraz zgodności urządzeń po obu stronach.'
  const setup = instructions => tool('give_advice', JSON.stringify({instructions})) + finish
  const run = data => Array.fromAsync(qwenPlan({input, signal:new AbortController().signal,
    apiKey:'fixture', onUsage() {}, fetchImpl:async () => stream(data)}))
  assert.equal(safePlanHistory({answer:explanation}),true)
  assert.equal((await run(answer(explanation))).length,2)
  const steps = ['Otwórz ustawienia telefonu i wybierz sekcję Wi-Fi.', 'Włącz moduł Wi-Fi i poczekaj na listę dostępnych sieci.', 'Wybierz swoją sieć z listy.', 'Wpisz hasło do sieci i potwierdź połączenie.']
  const events=await run(setup(steps))
  assert.equal(events.length,4)
  assert.match(events[3].text,/wyłącznie w ustawieniach telefonu/)
  for(const unsafe of ['Twój Bluetooth działa lokalnie i nie wymaga internetu.', 'Bluetooth działa lokalnie i nie wymaga internetu, Wi-Fi jest włączone.',
    'Wpisz hasło do sieci i potwierdź połączenie na stronie.', 'Wpisz hasło do sieci i podaj je mnie.', 'Bluetooth jest włączony i nie wymaga internetu.']){
    assert.deepEqual(await run(setup([steps[0],unsafe])),[{type:'refuse'}],unsafe)
    assert.equal(safePlanHistory({answer:unsafe}),false)
  }
})
test('the generation contract separates general requirements from private setup', async t => {
  const {post,calls} = await local(t,answer('To zależy od zastosowania.'))
  await frames(await post())
  const {messages,tools} = JSON.parse(calls[0].opts.body)
  assert.match(messages[0].content,/wymaganiach technologii/)
  const advice = tools.find(t=>t.function.name==='give_advice').function
  assert.match(advice.description,/ostatnim elementem/)
  assert.match(advice.description,/SYSTEM_PROMPT/)
})
test('deterministic tools speak only the computed result and preserve safe history', async t => {
  const cases=[
    ['calculate',{expression:'50-47.80',unit:'PLN'},'Wynik to dwa złote i dwadzieścia groszy.'],
    ['calculate',{expression:'(2+7)*3',unit:'number'},'Wynik to dwadzieścia siedem.'],
    ['shift_clock',{start:'18:00', minutes:15},'Po przeliczeniu czasu wychodzi osiemnasta piętnaście.'],
    ['shift_date',{start:'2028-02-28',days:1},'Po przeliczeniu daty wychodzi wtorek, dwudziesty dziewiąty lutego dwa tysiące dwudziestego ósmego roku.']
  ]
  const {post,calls}=await local(t,()=>{const [name,args]=cases[calls.length-1];return tool(name,JSON.stringify(args))+finish})
  const history=[]
  for(const [, ,text] of cases){
    const user='Oblicz ten wynik.'
    const reply=await post({...input,text:user,history})
    assert.deepEqual(await frames(reply),[{type:'say',text},{type:'done'}])
    history.push({user,answer:text})
  }
  const {safePlanHistory}=await import('./plan.mjs')
  assert.ok(history.every(safePlanHistory))
})
test('invalid arguments cannot become a spoken answer',async t=>{
  const cases=[['calculate','{"expression":"4/0","unit":"number"}'],
    ['calculate','{"expression":"1","expression":"2","unit":"number"}'],
    ['calculate','{"expression":"1","unit":"SMS"}'],
    ['calculate','{"expression":"1","unit":"number","say":"done"}'],
    ['shift_date','{"start":"2027-02-29","days":1}'],
    ['shift_clock','{"start":"24:00","minutes":1}']]
  const {post,calls}=await local(t,()=>tool(...cases[calls.length-1])+finish)
  for(const _ of cases)assert.deepEqual(await frames(await post()),[{type:'refuse'},{type:'done'}])
})
test('resume_reading requires local capability and an empty tool call, with no bookmark text', async () => {
  const calls=[]
  const run = (canResume, args='{}')=>Array.fromAsync(qwenPlan({
    input:{...input,canResume,text:'Czytaj dalej proszę.'},
    apiKey:'fixture',signal:AbortSignal.timeout(2000),onUsage(){},
    fetchImpl:async (_,params)=>{
      calls.push(JSON.parse(params.body))
      return stream(tool('resume_reading',args)+finish)
    }
  }))
  for(const flag of [undefined,false,1,'true',null]){
    await assert.rejects(run(flag))
    assert.ok(!calls.at(-1).tools.some(t=>t.function.name==='resume_reading'))
    assert.deepEqual(calls.at(-1),calls[0])
  }
  assert.deepEqual(await run(true),[{type:'resume'}])
  const enabled=calls.at(-1)
  const resume=enabled.tools.find(t=>t.function.name==='resume_reading')
  assert.deepEqual(resume.function.parameters,{type:'object',additionalProperties:false,properties:{},required:[]})
  assert.deepEqual({...enabled,tools:enabled.tools.filter(t=>t!==resume)},calls[0])
  for(const invalid of ['{"text":"Dokończ."}','null','[]',''])await assert.rejects(run(true,invalid))
  const {safePlanHistory}=await import('./plan.mjs')
  assert.equal(safePlanHistory({answer:'resume_reading().'}),false)
})
test('voice identity and microphone permissions need validated actions or Android readings',async t=>{
  const claims=['Mówię już głosem Liry.', 'Od teraz rozmawiam głosem Hekate.',
    'Twój aktywny głos to Justyna.', 'Mój głos to Lira.', 'Teraz mówi Hekate.',
    'Nie mam już dostępu do mikrofonu.', 'Mam zgodę na korzystanie z mikrofonu.',
    'Nie, nie mam uprawnień do nagrywania dźwięku.', 'Mila ma dostęp do mikrofonu.']
  const {post,calls}=await local(t,()=>answer(claims[calls.length-1]))
  for(const claim of claims)assert.deepEqual(await frames(await post()),[{type:'refuse'},{type:'done'}],claim)
})
test('general voice settings and microphone setup stay available',async t=>{
  const advice=['Wybierz głos z listy.', 'Sprawdź dostęp do mikrofonu w ustawieniach aplikacji.',
    'Mikrofon wymaga zgody użytkownika.', 'Nie mam dostępu do konta bankowego.']
  const {post,calls}=await local(t,()=>answer(advice[calls.length-1]))
  for(const text of advice)assert.deepEqual(await frames(await post()),[{type:'say',text},{type:'done'}],text)
})

test('only an advertised in-session bookmark permits resume through HTTP', async t=>{
  const {post}=await local(t,tool('resume_reading','{}')+finish)
  assert.deepEqual(await frames(await post({...input,canResume:true})),[{type:'resume'},{type:'done'}])
  assert.equal((await post({...input,canResume:'yes'})).status,400)
})

test('daily actions are opt-in, local and never mixed with speech', async t=>{
  const {post,calls}=await local(t,tool('notifications','{"mode":"all"}')+finish)
  assert.equal((await post()).status,502)
  const out=await post({...input,daily:true,text:'Co mnie ominęło?'})
  assert.deepEqual(await frames(out),[{type:'daily',task:'notice|all'},{type:'done'}])
  assert.ok(JSON.parse(calls[1].opts.body).tools.some(t=>t.function.name==='gmail_read'))
  assert.equal((await post({...input,daily:'yes'})).status,400)
})
test('new actions have bounded arguments and reject unknown, duplicate or unsafe parameters',async t=>{
  const cases=[
    ['gmail_read','{"action":"read","index":2,"query":""}','mail|read|2|'],
    ['gmail_read','{"action":"find","index":0,"query":"adres"}','mail|find|0|adres'],
    ['gmail_read','{"action":"send","index":1,"query":"tekst"}'],
    ['gmail_read','{"action":"search","index":0,"index":1,"query":"kot"}'],
    ['gmail_read','{"action":"draft","index":0,"query":"kot|inne"}'],
    ['agenda','{"day":"tomorrow"}','agenda|tomorrow'],
    ['agenda','{"day":"2027-02-29"}'],
    ['proposal','{"kind":"reminder","when":"in:15","title":"Podlej kwiaty"}','reminder|in:15|Podlej kwiaty'],
    ['proposal','{"kind":"event","when":"tomorrowT10:15","title":"Wizyta"}','event|tomorrowT10:15|Wizyta'],
    ['proposal','{"kind":"event","when":"todayT25:30","title":"Test"}'],
    ['notifications','{"mode":"all","user":"anything"}']
  ]
  const {post,calls}=await local(t,()=>{const [n,a]=cases[calls.length-1];return tool(n,a)+finish},{maxTurns:cases.length})
  for (const [,,task] of cases){
    const res=await post({...input,daily:true})
    if(task)assert.deepEqual(await frames(res),[{type:'daily',task},{type:'done'}])
    else assert.equal(res.status,502)
  }
})

const task50={id:'a'.repeat(32),seq:0,tools:['android_control']}
const first50={text:'Odczytaj wskazanie.',history:[],voices:['local'],task:task50}
const screen50={...first50,task:{...task50,seq:1},screen:{nodes:[
  {id:'n01',text:'Opis',clickable:false},{id:'n02',text:'Więcej',clickable:true}],scroll:false,trail:[]}}
test('control: phone grants a narrow catalog, screen is data, a stale ID is not a tool',async t=>{
  const queue=[tool('android_control','{}'),tool('click','{"id":"n02"}'),tool('click','{"id":"n03"}'),
    tool('notifications','{"mode":"all"}'),tool('click','{"id":"n02","id":"n02"}'),tool('done','{"id":"n02"}')]
  const {post,calls}=await local(t,()=>queue.shift()+finish)
  assert.deepEqual(await frames(await post(first50)),[{type:'control'},{type:'done'}])
  assert.deepEqual(await frames(await post(screen50)),[{type:'step',step:'click:n02'},{type:'done'}])
  assert.deepEqual(JSON.parse(calls[1].opts.body).tools.map(t=>t.function.name).sort(),['abort','click','done'])
  for(const payload of [screen50,first50,screen50,screen50])assert.equal((await post(payload)).status,502)
  for(const payload of [{...screen50,history:input.history},{...screen50,task:task50},{...first50,task:{...task50,tools:['shell']}},
    {...screen50,screen:{...screen50.screen,secret:'x'}},{...screen50,screen:{...screen50.screen,nodes:Array(2).fill(screen50.screen.nodes[0])}}])
    assert.equal((await post(payload)).status,400)
})

test('untrusted Gmail operators, fabricated calls and impossible prior controls stop locally',async t=>{
  const seq=[tool('gmail_read','{"action":"search","index":0,"query":"kurs OR in:anywhere"}')+finish,answer('android_control().')]
  const {post}=await local(t,()=>seq.shift())
  assert.equal((await post({...input,daily:true})).status,502)
  assert.deepEqual((await frames(await post(first50)))[0],{type:'refuse'})
  assert.equal((await post({...screen50,task:{...task50,seq:2},screen:{...screen50.screen,trail:['click:n00']}})).status,400)
})

test('control instruction cannot escape when accounting cannot commit',async t=>{
  const book={reserve:async()=>({}),finish:async()=>false}
  const {post}=await local(t,tool('android_control','{}')+finish,{book})
  assert.equal((await post(first50)).status,503)
})

const mobile60={...first50,task:{...task50,tools:['app_clock']}}
const view60={...mobile60,task:{...mobile60.task,seq:1},screen:{app:'clock',dialog:false,image:'',trail:[],ops:['vision','back','wait'],nodes:[
  {id:'n01',text:'Dodatki',role:'Button',state:'',box:[20,20,150,60],ops:['click']}]}}
test('device grant, selectable nodes and fresh observation only',async t=>{
  const cases=[['use_android',{app:'clock'}],['click',{id:'n01'}],['done',{id:'n09'}],['tap',{box:[2,3,200,40]}],['read_image',{answer:'Widzę dwie linie.',box:[20,20,100,50]}]]
  const {post,calls}=await local(t,()=>{let [n,a]=cases[calls.length-1];return tool(n,JSON.stringify(a))+finish})
  assert.deepEqual((await frames(await post(mobile60)))[0],{type:'navigate',app:'clock'})
  assert.deepEqual(JSON.parse((await frames(await post(view60)))[0].step),{op:'click',id:'n01'})
  for(let i=0;i<2;i++)assert.equal((await post(view60)).status,502)
  assert.equal((await post({...view60,screen:{...view60.screen,app:'music'}})).status,400)
  const image='/9j/AAAA/9k='
  const visual=await post({...view60,screen:{...view60.screen,image}})
  assert.deepEqual(JSON.parse((await frames(visual))[0].step),{op:'read_image',text:'Widzę dwie linie.',box:[20,20,100,50]})
  const read=JSON.parse(calls.at(-1).opts.body).tools.find(t=>t.function.name==='read_image')
  assert.deepEqual(read.function.parameters.required,['answer','box'])
  assert.equal(JSON.parse(calls.at(-1).opts.body).messages.at(-1).content.at(-1).type,'image_url')
})

test('61 · app grants, plan dependency and visual transition',async t=>{
  const app='x12345678_Galeria', tools=['app_clock','app_'+app,'control61']
  const first={...mobile60,task:{...mobile60.task,tools}}
  const goals=[{id:'a',app,objective:'odczyt',dependsOn:[]},{id:'b',app:'clock',objective:'godzina',dependsOn:['a']}]
  const cases=[['plan_android',{goals}],['plan_android',{goals:goals.toReversed()}],['done',{id:'n01'}],['tap',{box:[20,20,190,50],value:'Szczegóły'}],['confirm',{}],['confirm',{}]]
  const {post,calls}=await local(t,()=>{let [n,a]=cases[calls.length-1];return tool(n,JSON.stringify(a))+finish})
  assert.equal((await frames(await post(first)))[0].app,app+'|'+JSON.stringify(goals))
  assert.equal((await post(first)).status,502)
  const next={...view60,task:{...view60.task,tools:tools.slice(0,2)},screen:{...view60.screen,app,phase:{context:['odczyt'],next:'clock'}}}
  assert.equal(JSON.parse((await frames(await post(next)))[0].step).advance,'clock')
  assert.equal((await post({...next,screen:{...next.screen,app:'x12345678_Inna'}})).status,400)
  const picture={...next,screen:{...next.screen,image:'/9j/AAAA/9k=',ops:['tap','swipe_down']}}
  assert.equal(JSON.parse((await frames(await post(picture)))[0].step).value,'Szczegóły')
  const interrupt={...view60,task:{...view60.task,tools:['voice61']},screen:{interrupt:true,pending:false,paused:false}}
  assert.equal((await post(interrupt)).status,502)
  interrupt.screen.pending=true
  assert.equal((await frames(await post(interrupt)))[0].step,'confirm')
})
