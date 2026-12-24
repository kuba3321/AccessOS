import { test } from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { createHash, randomBytes } from 'node:crypto'
import { makeServer } from './server.mjs'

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
  assert.deepEqual(Object.keys(tools).sort(), ['choose_voice', 'end_conversation', 'read_phone', 'refuse'])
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
