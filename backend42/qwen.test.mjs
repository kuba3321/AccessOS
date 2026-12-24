import { test } from 'node:test'
import assert from 'node:assert/strict'
import { qwen } from './qwen.mjs'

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
  assert.deepEqual(bill, { input: 1000, output: 100, usd: 0.000197 })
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

test('valid read, voice, end, refuse actions stay distinct', async () => {
  for (const field of ['battery', 'charging', 'time', 'date', 'android', 'model', 'storage']) {
    assert.deepEqual(await collect(answer('read/' + field)), [{ type: 'read', field }])
  }
  assert.deepEqual(await collect(answer('voice/ola')), [{ type: 'voice', id: 'ola' }])
  for (const type of ['end', 'refuse']) assert.deepEqual(await collect(answer(type)), [{ type }])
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

test('normal Polish conversation can include facts and arithmetic', async () => {
  for (const [q,s] of [
    ['Ile to dwa razy osiem?', 'To 16.'], ['Co oznacza doba?', 'Doba ma 24 godziny.'],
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
