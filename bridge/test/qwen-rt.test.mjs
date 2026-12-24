import test from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { createServer } from 'node:http'
import { createQwenRealtime, QWEN_ENDPOINT, QWEN_MODEL } from '../qwen-rt.mjs'

const tools = [
  { type: 'function', function: { name: 'battery', description: 'Odczytaj baterię' } },
  { type: 'function', function: { name: 'question', parameters: {
    type: 'object', properties: { text: { type: 'string' } }, required: ['text'],
  } } },
]
const config = { apiKey: 'fixture-only', instructions: 'Odpowiadaj po polsku.', tools }
const audio = Buffer.alloc(1280).toString('base64')
const usage = {
  total_tokens: 377, input_tokens: 336, output_tokens: 41,
  input_tokens_details: { text_tokens: 228, audio_tokens: 108 },
  output_tokens_details: { text_tokens: 9, audio_tokens: 32 },
}
const message = { type: 'message', status: 'completed', role: 'assistant' }
const battery = { type: 'function_call', status: 'completed', id: 'item_1',
  call_id: 'call_1', name: 'battery', arguments: '{}' }
const question = { ...battery, id: 'item_2', call_id: 'call_2',
  name: 'question', arguments: '{"text":"Jaka jest suma?"}' }

class Fixture extends EventTarget {
  readyState = 1
  packets = []
  closed = 0
  send(raw) { this.packets.push(JSON.parse(raw)) }
  close() { this.closed++; this.dispatchEvent(new Event('close')) }
  raw(data) { this.dispatchEvent(new MessageEvent('message', { data })) }
  event(type, fields) { this.raw(JSON.stringify({ type, ...fields })) }
  created() { this.event('session.created', { session: { model: QWEN_MODEL } }) }
  ready(fields) {
    this.event('session.updated', { session: { model: QWEN_MODEL, modalities: ['text', 'audio'], voice: 'Tina',
      turn_detection: { type: 'server_vad', interrupt_response: true }, tools, ...fields } })
  }
  start(item_id) { this.event('input_audio_buffer.speech_started', { item_id }) }
  stop(item_id) { this.event('input_audio_buffer.speech_stopped', { item_id }) }
  response(id) { this.event('response.created', { response: { id, status: 'in_progress' } }) }
  sound(response_id, delta = audio) { this.event('response.audio.delta', { response_id, delta }) }
  call(response_id, item) {
    this.event('response.function_call_arguments.done', { response_id, item_id: item.id,
      name: item.name, call_id: item.call_id, arguments: item.arguments })
  }
  done(id, output, extra) {
    this.event('response.done', { response: { id, status: 'completed', output, usage, ...extra } })
  }
}

function fixture(t, start = true, deviceMode = false) {
  const ws = new Fixture()
  const events = []
  let connection
  const client = createQwenRealtime({
    ...config, deviceMode, emit: event => events.push(event),
    socketFactory: (url, options) => { connection = { url, options }; return ws },
  })
  t.after(() => client.close())
  if (start) { ws.created(); ws.ready() }
  return { ws, events, client, connection }
}

test('only device mode reconciles audio transcripts before done, including final-only and delta-only data', t => {
  const phrase = 'Bateria ma 63%.'
  const broken = 'Bateria ma 37%.'
  for (const [fragments, final, content, ok] of [
    [['Bateria ', 'ma 63%.'], phrase, phrase, true],
    [[], phrase, undefined, true],
    [[], undefined, phrase, true],
    [['Bateria ma ', '63%.'], undefined, undefined, true],
    [[], undefined, undefined, false],
    [['  '], undefined, undefined, false],
    [[phrase], '', phrase, false],
    [[phrase], undefined, null, false],
    [[phrase], broken, phrase, false],
    [[phrase], phrase, broken, false],
    [[], broken, phrase, false],
    [['Bateria ma '], phrase, undefined, false],
    [[], 'a'.repeat(8193), undefined, false],
  ]) {
    const { ws, events } = fixture(t, true, true)
    ws.start('i'); ws.stop('i'); ws.response('r'); ws.sound('r')
    for (const delta of fragments) ws.event('response.audio_transcript.delta', { response_id: 'r', delta })
    if (final !== undefined) ws.event('response.audio_transcript.done', { response_id: 'r', transcript: final })
    assert(!events.some(e => e.type === 'transcript'))
    ws.done('r', [{ ...message, content: [{ type: 'audio', transcript: content }] }])
    assert.deepEqual(events.slice(-2), [
      ok ? { type: 'transcript', text: phrase } : { type: 'transcript', invalid: true },
      { type: 'done', usage },
    ])
  }
  const { ws, events } = fixture(t)
  ws.start('i'); ws.stop('i'); ws.response('r'); ws.sound('r')
  ws.event('response.audio_transcript.delta', { response_id: 'r', delta: phrase })
  assert.deepEqual(events.at(-1), { type: 'transcript', text: phrase })
  ws.event('response.audio_transcript.done', { response_id: 'r', transcript: broken })
  ws.done('r', [message])
  assert.deepEqual(events.slice(-2), [{ type: 'transcript', text: phrase }, { type: 'done', usage }])
})

test('device mode rejects ambiguous audio attribution, conflicting metadata and late transcript edits', t => {
  const source = { response_id: 'r', item_id: 'i', output_index: 0, content_index: 0 }
  const answer = { ...message, id: 'i', content: [{ type: 'audio', transcript: 'Tekst' }] }
  for (const change of [
    ws => ws.event('response.audio_transcript.done', { ...source, item_id: 'other', transcript: 'Tekst' }),
    ws => ws.event('response.audio_transcript.done', { ...source, output_index: 1, transcript: 'Tekst' }),
    ws => ws.event('response.audio_transcript.done', { ...source, content_index: 1, transcript: 'Tekst' }),
    ws => ws.event('response.content_part.done', { ...source, part: { type: 'audio', transcript: 'Inny' } }),
    ws => ws.event('response.output_item.done', { ...source, item: { ...answer, id: 'other' } }),
    ws => {
      ws.event('response.audio_transcript.done', { ...source, transcript: 'Tekst' })
      ws.event('response.audio_transcript.delta', { ...source, delta: 'Tekst' })
    },
    ws => ws.done('r', [answer, answer]),
  ]) {
    const { ws, events } = fixture(t, true, true)
    ws.start('v'); ws.stop('v'); ws.response('r')
    ws.event('response.audio.delta', { ...source, delta: audio })
    change(ws)
    ws.done('r', [answer])
    assert.deepEqual(events.slice(-2), [{ type: 'transcript', invalid: true }, { type: 'done', usage }])
  }
})

test('interrupted device transcript is dropped and a tool-only turn needs no audio evidence', t => {
  const { ws, events, client } = fixture(t, true, true)
  ws.start('first'); ws.stop('first'); ws.response('old'); ws.sound('old')
  ws.event('response.audio_transcript.delta', { response_id: 'old', delta: 'Anulowane' })
  ws.start('second'); ws.stop('second'); ws.response('next')
  ws.event('response.audio_transcript.done', { response_id: 'old', transcript: 'Spóźnione' })
  ws.done('old', [message])
  ws.call('next', battery); ws.done('next', [battery])
  assert.deepEqual(events.slice(-3).map(e => e.type), ['usage', 'call', 'done'])
  assert(!events.some(e => e.type === 'transcript'))
  client.result('call_1', { percent: 63, charging: false }); client.respond()
  ws.response('answer'); ws.sound('answer')
  ws.event('response.audio_transcript.delta', { response_id: 'answer', delta: 'Wynik.' })
  ws.done('answer', [message])
  assert.deepEqual(events.slice(-2), [{ type: 'transcript', text: 'Wynik.' }, { type: 'done', usage }])
})

test('Qwen Singapore: only session.updated enables mono PCM, VAD and the named functions', t => {
  const { ws, events, client, connection } = fixture(t, false)
  assert.equal(connection.url, 'wss://ap-southeast-1.maas.qwencloudapi.com/api-ws/v1/realtime?model=qwen3.8-omni-flash-realtime')
  assert.deepEqual(connection.options, { headers: { Authorization: 'Bearer fixture-only' } })
  assert.equal(ws.packets.length, 0)
  ws.created()
  assert.deepEqual(events, [])
  const [{ type, session }] = ws.packets
  assert.equal(type, 'session.update')
  assert.equal(session.enable_search, false)
  assert.equal(session.input_audio_transcription, null)
  assert.deepEqual(session.tools, tools)
  assert.equal(session.audio.output.voice, 'Tina')
  assert.deepEqual(session.audio.input.format, { type: 'pcm', sample_rate: 16000, channels: 1, sample_format: 's16le' })
  assert.deepEqual(session.turn_detection, { type: 'server_vad', threshold: 0.5, silence_duration_ms: 800 })
  ws.ready()
  assert.equal(client.audio(audio), true)
  assert.equal(ws.packets[1].type, 'input_audio_buffer.append')
  assert.equal(ws.packets[1].audio, audio)
  assert.doesNotMatch(JSON.stringify(ws.packets), /fixture-only/)
  ws.start('i1')
  ws.event('conversation.item.input_audio_transcription.completed', { item_id: 'i1', transcript: 'Próba' })
  ws.stop('i1')
  ws.response('r1')
  ws.sound('r1')
  ws.event('response.audio_transcript.delta', { response_id: 'r1', delta: 'Próba.' })
  ws.done('r1', [message])
  assert.equal(ws.packets.length, 2)
  assert.deepEqual(events, [
    { type: 'ready' }, { type: 'speechStart' }, { type: 'input', text: 'Próba' }, { type: 'speechEnd' },
    { type: 'audio', data: audio }, { type: 'transcript', text: 'Próba.' }, { type: 'done', usage },
  ])
})

test('Node WebSocket sends the synthetic bearer header on loopback only', { timeout: 5000 }, async t => {
  const server = createServer()
  const incoming = Promise.withResolvers()
  server.on('upgrade', (request, socket) => {
    incoming.resolve(request.headers.authorization)
    socket.end('HTTP/1.1 403 Forbidden\r\nConnection: close\r\nContent-Length: 0\r\n\r\n')
  })
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  t.after(() => server.close())
  const stopped = Promise.withResolvers()
  const client = createQwenRealtime({
    ...config, emit: stopped.resolve,
    socketFactory: (_, options) => new WebSocket('ws://127.0.0.1:' + server.address().port, options),
  })
  t.after(() => client.close())
  assert.equal(await incoming.promise, 'Bearer fixture-only')
  assert.deepEqual(await stopped.promise, { type: 'error' })
})

test('complete call group is validated before dispatch and continued exactly once', t => {
  const { ws, client, events } = fixture(t)
  assert.equal(client.text('Pomóż mi.'), true)
  assert.deepEqual(ws.packets[1].item, { type: 'message', role: 'user',
    content: [{ type: 'input_text', text: 'Pomóż mi.' }] })
  assert.equal(ws.packets[2].type, 'response.create')
  assert.equal(client.text('Druga prośba'), false)
  ws.response('r1')
  ws.event('response.function_call_arguments.delta', { response_id: 'r1', call_id: 'call_1', delta: '{' })
  ws.call('r1', battery)
  ws.call('r1', question)
  assert.deepEqual(events, [{ type: 'ready' }])
  ws.done('r1', [battery, question], { usage: { ...usage, output_tokens_details: { text_tokens: 41 } } })
  assert.deepEqual(events.slice(1, 3), [
    { type: 'call', id: 'call_1', name: 'battery', args: {} },
    { type: 'call', id: 'call_2', name: 'question', args: { text: 'Jaka jest suma?' } },
  ])
  assert.equal(events.at(-1).type, 'done')
  assert.equal(events.at(-1).usage.output_tokens_details.audio_tokens, 0)
  assert.equal(client.result('unknown', {}), false)
  assert.equal(client.result('call_2', { accepted: true }), true)
  assert.equal(client.respond(), false)
  assert.equal(client.result('call_2', {}), false)
  assert.equal(client.result('call_1', { percent: 63 }), true)
  assert.equal(client.respond(), true)
  assert.equal(client.respond(), false)
  assert.deepEqual(ws.packets.slice(3).map(p => p.type),
    ['conversation.item.create', 'conversation.item.create', 'response.create'])
  assert.deepEqual(ws.packets[3].item, { type: 'function_call_output', call_id: 'call_2', output: '{"accepted":true}' })
  ws.response('r2')
  ws.sound('r2')
  ws.done('r2', [message])
  assert.deepEqual(events.at(-1), { type: 'done', usage })
})

test('a new utterance invalidates old audio, transcript and tool results, but reports usage once', t => {
  const { ws, client, events } = fixture(t)
  client.audio(audio)
  ws.start('i1'); ws.stop('i1'); ws.response('r1'); ws.sound('r1')
  ws.start('i2'); ws.stop('i2'); ws.response('r2')
  ws.event('conversation.item.input_audio_transcription.completed', { item_id: 'i1', transcript: 'Stare' })
  ws.sound('r1')
  ws.event('response.audio_transcript.delta', { response_id: 'r1', delta: 'Stare' })
  ws.call('r1', battery)
  ws.done('r1', [battery])
  ws.done('r1', [battery])
  ws.call('r2', question)
  ws.done('r2', [question])
  ws.start('i3')
  assert.equal(client.result('call_2', {}), false)
  assert.equal(client.respond(), false)
  assert.deepEqual(events.map(e => e.type), [
    'ready', 'speechStart', 'speechEnd', 'audio', 'speechStart', 'speechEnd', 'usage', 'call', 'done', 'speechStart',
  ])
  assert.equal(ws.packets.length, 2)
})

test('explicit cancellation and manual interruption invalidate remote generation exactly once', t => {
  for (const manual of [true, false]) {
    const { ws, client, events } = fixture(t, false)
    ws.created(); ws.ready({ turn_detection: { type: 'server_vad', interrupt_response: !manual } })
    client.text('Pytanie')
    ws.response('r1')
    if (manual) ws.start('i1')
    else { client.cancel(); client.cancel() }
    ws.sound('r1'); ws.call('r1', battery); ws.done('r1', [battery], { status: 'cancelled' })
    assert.equal(ws.packets.filter(p => p.type === 'response.cancel').length, 1)
    assert.deepEqual(events.at(-1), { type: 'usage', usage })
    assert.equal(events.some(e => e.type === 'call' || e.type === 'audio'), false)
    client.close()
    ws.sound('r1')
    assert.equal(client.audio(audio), false)
    assert.equal(ws.closed, 1)
  }
})

test('STOP before response.created rejects late data, including a late function call', t => {
  const { ws, client, events } = fixture(t)
  client.text('Pytanie'); client.cancel()
  ws.response('old')
  assert.equal(ws.packets.at(-1).type, 'response.cancel')
  ws.call('old', battery); ws.sound('old'); ws.done('old', [battery])
  assert.deepEqual(events, [{ type: 'ready' }, { type: 'usage', usage }])
  assert.equal(client.text('Nowe pytanie'), true)
  ws.response('new'); ws.sound('new'); ws.done('new', [message])
  assert.equal(events.at(-1).type, 'done')
})

test('no tools escape a malformed or unapproved group and no raw failure details escape', t => {
  for (const mutate of [
    ws => ws.call('r', { ...question, name: 'other' }),
    ws => ws.call('r', { ...question, arguments: '{"text":"a","text":"b"}' }),
    ws => ws.call('r', { ...question, arguments: '{}' }),
    ws => ws.call('r', { ...question, arguments: '{"text":4}' }),
    ws => ws.call('r', { ...question, call_id: battery.call_id }),
    ws => ws.done('r', [battery, { ...question, type: 'mcp_call' }]),
    ws => ws.done('r', [battery, question]),
    ws => ws.done('r', [{ ...battery, arguments: '{"other":1}' }]),
    ws => ws.done('r', [battery], { status: 'failed' }),
    ws => ws.done('r', [battery], { usage: { ...usage, total_tokens: 1 } }),
    ws => ws.done('r', [battery], { usage: { ...usage, plugins: { search: { count: 1 } } } }),
    ws => ws.done('r', [battery], { usage: { ...usage, input_tokens_details: {
      ...usage.input_tokens_details, image_tokens: 1,
    } } }),
    ws => ws.event('response.output_item.added', { response_id: 'r', item: { type: 'mcp_call' } }),
    ws => ws.event('error', { error: { message: 'fixture-only' } }),
    ws => ws.raw('{"type":"response.done","type":"fixture-only"}'),
    ws => ws.raw(Buffer.from('binary')),
    ws => ws.sound('r', 'AA=='),
    ws => ws.sound('r', 'base64?'),
    ws => ws.sound('r', Buffer.alloc(1024 * 1024 + 2).toString('base64')),
  ]) {
    const { ws, client, events } = fixture(t)
    client.text('Pytanie'); ws.response('r'); ws.call('r', battery)
    mutate(ws)
    ws.done('r', [battery])
    assert.deepEqual(events, [{ type: 'ready' }, { type: 'error' }])
    assert.equal(ws.closed, 1)
  }
})

test('wrong endpoint, nested service tools and credentials are rejected before creating a socket', () => {
  let attempts = 0
  for (const invalid of [
    { endpoint: QWEN_ENDPOINT + '&key=x' }, { endpoint: 'wss://invalid.example/' },
    { apiKey: 'bad\r\nheader' }, { tools: [{ type: 'mcp', server_label: 'other' }] },
    { tools: [{ type: 'web_search' }] }, { tools: [tools[0], tools[0]] },
  ]) assert.throws(() => createQwenRealtime({ ...config, ...invalid, emit() {}, socketFactory() { attempts++ } }))
  assert.equal(attempts, 0)
})

test('session mismatch, unsolicited search, malformed input or queue overflow closes once', t => {
  for (const mutate of [
    (ws, client) => client.audio(audio),
    ws => ws.ready({ enable_search: true }),
    ws => ws.ready({ model: 'other' }),
    ws => ws.ready({ input_audio_transcription: { model: 'asr' } }),
    ws => ws.ready({ audio: { output: { format: { type: 'pcm', sample_rate: 16000 } } } }),
    ws => ws.ready({ tools: [{ type: 'mcp' }] }),
    (ws, client) => { ws.ready(); client.audio('AQ==') },
    (ws, client) => { ws.ready(); ws.bufferedAmount = 300000; client.audio(audio) },
  ]) {
    const { ws, client, events } = fixture(t, false)
    ws.created()
    mutate(ws, client)
    assert.equal(events.at(-1).type, 'error')
    ws.dispatchEvent(new Event('error'))
    assert.equal(events.filter(e => e.type === 'error').length, 1)
    assert.equal(ws.packets.length, 1)
  }
})

test('cancellation from a synchronous tool callback cannot deliver another command', () => {
  const ws = new Fixture()
  const events = []
  const client = createQwenRealtime({
    ...config, socketFactory: () => ws,
    emit(event) {
      events.push(event.type)
      if (event.type === 'call') client.cancel()
    },
  })
  ws.created(); ws.ready(); client.text('Pytanie')
  ws.response('r'); ws.call('r', battery); ws.call('r', question); ws.done('r', [battery, question])
  assert.deepEqual(events, ['ready', 'call', 'usage'])
  assert.equal(client.result(battery.call_id, {}), false)
  client.close()
})

test('stalled session setup and response never leave the transport alive', t => {
  t.mock.timers.enable({ apis: ['setTimeout'] })
  const first = fixture(t, false)
  t.mock.timers.tick(15001)
  assert.deepEqual(first.events, [{ type: 'error' }])
  const second = fixture(t)
  second.client.text('Pytanie')
  t.mock.timers.tick(60001)
  assert.equal(second.ws.closed, 1)
  assert.equal(second.events.at(-1).type, 'error')
})

test('a live session cannot silently absorb missing or invalid cancelled response charges', t => {
  t.mock.timers.enable({ apis: ['setTimeout'] })
  for (const status of ['missing', 'wrong', 'absent', 'early']) {
    const { ws, client, events } = fixture(t)
    client.text('Pytanie')
    ws.response('r')
    if (status !== 'early') client.cancel()
    if (status === 'absent') t.mock.timers.tick(15001)
    else ws.done('r', [], { status: 'cancelled', usage: status === 'wrong' ?
      { ...usage, plugins: { search: { count: 1 } } } : undefined })
    assert.equal(ws.closed, 1)
    assert.deepEqual(events, [{ type: 'ready' }, { type: 'error' }])
  }
})

test('empty parameter schemas are omitted on the wire without modifying the session owner', () => {
  const ws = new Fixture()
  const empty = { type: 'object', properties: {}, required: [] }
  const tool = { type: 'function', function: { name: 'battery', parameters: empty } }
  const client = createQwenRealtime({ ...config, tools: [tool, tools[1]], emit() {}, socketFactory: () => ws })
  ws.created()
  const sent = ws.packets[0].session
  assert.deepEqual(sent.tools[0], { type: 'function', function: { name: 'battery' } })
  assert.deepEqual(sent.tools[1], tools[1])
  assert.equal(tool.function.parameters, empty)
  assert(!('tool_choice' in sent || 'parallel_tool_calls' in sent))
  client.close()
})
