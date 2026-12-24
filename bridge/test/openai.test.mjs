import test from 'node:test';
import assert from 'node:assert/strict';
import { EventEmitter } from 'node:events';
import { setImmediate } from 'node:timers/promises';
import { createOpenAI } from '../openai.mjs';
import { createBridge } from '../server.mjs';

const tools = ['battery', 'clock', 'storage', 'device'].map(name => ({ name, description: 'Odczyt ' + name }));
const args = (more = {}) => ({
  text: 'Ile mam baterii?', history: [], instructions: 'Odpowiedz po polsku.', tools,
  read: async () => { throw Error('unexpected read'); }, ...more,
});
const provider = (fetchImpl, more = {}) => createOpenAI({
  apiKey: 'fixture-only', budgetMicroUsd: 1_000_000, fetchImpl, ...more,
});
const usage = (input = 100, output = 10) => ({
  input_tokens: input, output_tokens: output, total_tokens: input + output,
  input_tokens_details: { cached_tokens: 0, cache_write_tokens: 0 },
  output_tokens_details: { reasoning_tokens: 3 },
});
const message = text => ({
  type: 'message', role: 'assistant', status: 'completed', content: [{ type: 'output_text', text }],
});
const call = name => ({
  type: 'function_call', id: 'item_' + name, call_id: 'call_' + name, name, arguments: '{}', status: 'completed',
});
const reasoning = { type: 'reasoning', id: 'rs_test', summary: [], encrypted_content: 'opaque-fixture' };
const completed = (output, more = {}) => ({
  type: 'response.completed',
  response: { status: 'completed', output, usage: usage(), ...more },
});
const delta = text => ({ type: 'response.output_text.delta', delta: text });
const reply = (text = 'Dobrze.') => completed([message(text)]);
const frame = event => 'event: ' + event.type + '\ndata: ' + JSON.stringify(event) + '\n\n';
const sse = data => new Response(data, { headers: { 'Content-Type': 'text/event-stream; charset=utf-8' } });
const send = (...events) => sse(events.map(frame).join(''));
const limit = { code: 'limit' };

test('only approved models, bounded histories and phone tools enter a request', async () => {
  let invoked = 0;
  const mock = () => { invoked++; return send(reply()); };
  for (const budgetMicroUsd of [0, -1, 0.1, NaN, Infinity, Number.MAX_SAFE_INTEGER + 1])
    assert.throws(() => provider(mock, { budgetMicroUsd }));
  for (const model of ['gpt-6', 'constructor', 'unknown']) assert.throws(() => provider(mock, { model }));
  for (const apiKey of ['', 'bad\nheader', ' ']) assert.throws(() => provider(mock, { apiKey }));
  const ai = provider(mock);
  for (const invalid of [
    { text: '' }, { text: 'x'.repeat(601) }, { text: '\ud800' },
    { history: Array(5).fill({ q: 'a', a: 'b' }) }, { history: [{ q: 'a', a: 'z'.repeat(1201) }] },
    { tools: [tools[0], tools[0]] }, { tools: [{ name: 'write', description: 'zapis' }] },
    { signal: AbortSignal.abort() },
  ]) await assert.rejects(ai.run(args(invalid)));
  assert.equal(invoked, 0);
});

test('UTF-8 and CRLF can split on every byte, deltas are provisional and usage counts reasoning once', async () => {
  const bodies = [], emitted = [];
  const parts = ['Ładowanie ', 'baterii.'];
  const final = completed([message(parts.join(''))], {
    model: 'gpt-6.2-sol', service_tier: 'default',
    usage: { ...usage(250, 10), input_tokens_details: { cached_tokens: 100, cache_write_tokens: 50 } },
  });
  const ai = provider((url, options) => {
    bodies.push({ url, options });
    const data = (': keep alive\n\n' + frame({ type: 'response.created' }) +
      parts.map(str => frame(delta(str))).join('') + frame(final)).replaceAll('\n', '\r\n');
    const bytes = new TextEncoder().encode(data);
    return sse(new ReadableStream({
      start(controller) {
        for (const byte of bytes) controller.enqueue(Uint8Array.of(byte));
        controller.close();
      },
    }));
  });
  assert.equal(ai.mode, 'openai');
  const result = await ai.run(args({
    history: [{ q: 'Wcześniej?', a: 'Tak.', extra: 'omit-me' }],
    delta: chunk => emitted.push(chunk),
  }));
  assert.deepEqual(result, { text: parts.join(''), inputTokens: 250, outputTokens: 10, microUsd: 435 });
  assert.deepEqual(emitted, parts);
  const [{ url, options }] = bodies;
  assert.equal(url, 'https://api.openai.com/v1/responses');
  assert.equal(options.method, 'POST');
  assert.equal(options.redirect, 'error');
  assert.equal(options.headers.Authorization, 'Bearer fixture-only');
  assert.ok(options.signal instanceof AbortSignal);
  assert.doesNotMatch(options.body, /omit-me|fixture-only/);
  const body = JSON.parse(options.body);
  assert.equal(body.model, 'gpt-6.2-sol');
  assert.equal(body.store, false);
  assert.equal(body.stream, true);
  assert.equal(body.service_tier, 'default');
  assert.deepEqual(body.prompt_cache_options, { mode: 'explicit' });
  assert.equal(body.parallel_tool_calls, false);
  assert.equal(body.max_output_tokens, 1024);
  assert.equal(body.reasoning.effort, 'low');
  assert.deepEqual(body.input, [
    { role: 'user', content: 'Wcześniej?' }, { role: 'assistant', content: 'Tak.' },
    { role: 'user', content: 'Ile mam baterii?' },
  ]);
  assert.deepEqual(body.tools, tools.map(t => ({
    ...t, type: 'function', strict: true, allowed_callers: ['direct'],
    parameters: { type: 'object', additionalProperties: false, properties: {}, required: [] },
  })));
});

test('four sequential reads preserve reasoning, commentary and call IDs, never previous_response_id', async () => {
  const seen = [], expected = [], emitted = [], submitted = [];
  const readings = {
    battery: { percent: 62, charging: false },
    clock: { date: '2026-12-23', time: '12:01', zone: 'Europe/Warsaw' },
    storage: { available_bytes: 32, total_bytes: 100 },
    device: { model: 'Test', android_release: '16' },
  };
  const ai = provider((_, options) => {
    const index = submitted.length;
    submitted.push(JSON.parse(options.body));
    if (index === tools.length) return send(delta('Gotowe.'), reply('Gotowe.'));
    const name = tools[index].name;
    const comment = { ...message('Sprawdzam.'), phase: 'commentary' };
    const output = [{ ...reasoning, id: 'rs_' + index }, comment, call(name)];
    expected.push(...output, {
      type: 'function_call_output', call_id: 'call_' + name, output: JSON.stringify(readings[name]),
    });
    return send(
      { type: 'response.output_item.added', output_index: 1, item: comment },
      { ...delta('Sprawdzam.'), output_index: 1 },
      { type: 'response.function_call_arguments.done', arguments: '{}', name },
      { type: 'response.output_item.done', item: call(name) },
      completed(output.map(item => ({ ...item, created_by: 'wire-only' }))),
    );
  });
  const result = await ai.run(args({
    read: async name => { seen.push(name); return readings[name]; },
    delta: text => emitted.push(text),
  }));
  assert.deepEqual(seen, tools.map(t => t.name));
  assert.deepEqual(emitted, ['Gotowe.']);
  assert.deepEqual(result, { text: 'Gotowe.', inputTokens: 500, outputTokens: 50, microUsd: 1500 });
  assert.equal(submitted.length, 5);
  for (const [i, body] of submitted.entries()) {
    assert.equal(body.store, false);
    assert.ok(!('previous_response_id' in body));
    assert.deepEqual(body.input.slice(1), expected.slice(0, i * 4));
  }
});

test('unknown, parallel, incomplete and malformed tool calls cannot read anything', async () => {
  let reads = 0;
  const input = args({ read: async () => { reads++; return {}; } });
  for (const output of [
    [call('send')], [call('clock'), call('device')], [{ ...call('clock'), call_id: '' }],
    [{ ...call('clock'), arguments: '{"arg":42}' }], [{ ...call('clock'), arguments: '[]' }],
    [{ ...call('clock'), status: 'incomplete' }], [{ ...reasoning, encrypted_content: null }, call('clock')],
    [message('Najpierw to.'), call('clock')], [{ type: 'web_search_call' }], [],
  ]) {
    await assert.rejects(provider(() => send(completed(output))).run(input));
  }
  await assert.rejects(provider(() => send(completed([call('clock')]))).run({ ...input, tools: [tools[0]] }));
  assert.equal(reads, 0);
});

test('only direct and synchronous calls with safe IDs pass, actor metadata is never authority', async () => {
  for (const fields of [
    { namespace: 'unavailable' }, { namespace: 'phone' }, { namespace: null },
    { caller: { type: 'program', caller_id: 'p' } }, { caller: { type: 'direct', caller_id: 'p' } },
    { caller: 'direct' }, { async: true }, { async: 'false' }, { status: null },
    { created_by: { type: 'program', id: 'unregistered' } }, { created_by: 'unknown\nactor' },
    { id: 'bad\u0000id' }, { call_id: 'abc\u0000' }, { call_id: 'embedded space' },
    { call_id: 'abc\r\nid' }, { call_id: 'abc\u202e' }, { call_id: 'x'.repeat(201) },
  ]) {
    let reads = 0;
    const ai = provider(() => send(completed([{ ...call('battery'), ...fields }])));
    await assert.rejects(ai.run(args({ read: async () => { reads++; return {}; } })));
    assert.equal(reads, 0, JSON.stringify(fields));
  }
  const valid = { type: 'function_call', name: 'battery', call_id: 'abc', arguments: '{}',
    caller: { type: 'direct' }, async: false, created_by: 'actor_123' };
  let requests = 0, reads = 0;
  const ai = provider(() => send(requests++ === 0 ? completed([valid]) : reply()));
  await ai.run(args({ read: async () => { reads++; return { percent: 42, charging: false }; } }));
  assert.equal(reads, 1);
});

test('a fifth proposed read is never executed or sent as a sixth request', async () => {
  let requests = 0;
  const reads = [];
  const ai = provider(() => {
    const index = requests++;
    const name = tools[index % tools.length].name;
    return send(completed([{ ...call(name), call_id: 'call_' + index }]));
  });
  await assert.rejects(ai.run(args({ read: async name => { reads.push(name); return {}; } })));
  assert.deepEqual(reads, tools.map(t => t.name));
  assert.equal(requests, 5);
});

test('the same name or call ID cannot result in a second read', async () => {
  for (const next of [call('clock'), { ...call('battery'), call_id: 'call_clock' }]) {
    const reads = [];
    let requests = 0;
    const ai = provider(() => send(completed([requests++ === 0 ? call('clock') : next])));
    await assert.rejects(ai.run(args({ read: async name => { reads.push(name); return {}; } })));
    assert.deepEqual(reads, ['clock']);
    assert.equal(requests, 2);
  }
});

test('no retries, no partial approval or raw error text on faults', async () => {
  let reads = 0;
  const failures = [
    () => { throw Error('network fixture-only'); },
    () => new Response('sensitive', { status: 429 }),
    () => new Response(frame(reply())),
    () => send({ type: 'response.output_item.done', item: call('clock') }),
    () => send(delta('Przerwane.'), { type: 'response.output_text.done' }),
    () => send({ type: 'error', message: 'sensitive' }, reply()),
    () => send({ type: 'response.failed' }, reply()),
    () => send({ type: 'response.incomplete' }, reply()),
    () => send(completed([call('battery')], { status: 'in_progress' })),
    () => send(completed([call('clock')], { error: { message: 'sensitive' } })),
    () => send(completed([call('clock')], { model: 'unknown' })),
    () => send(completed([call('clock')], { service_tier: 'priority' })),
    () => sse('data: [DONE]\n\n'), () => sse('data: {bad json}\n\n'),
    () => sse('event: error\ndata: ' + JSON.stringify(reply()) + '\n\n'),
    () => sse(new Uint8Array([0xc3, 0x28])),
    () => sse('x'.repeat(256 * 1024 + 1)),
    () => send(reply('a'.repeat(1201))), () => send(delta('x'.repeat(1201)), reply()),
    () => send(reply(' ')), () => send(delta('Inaczej.'), reply()),
    () => send(completed([{ ...message('x'), role: 'user' }])),
    () => send(completed([{ ...message('x'), content: [{ type: 'refusal', refusal: 'stop' }] }])),
  ];
  for (const fail of failures) {
    let calls = 0;
    const ai = provider(() => { calls++; return fail(); });
    await assert.rejects(ai.run(args({ read: async () => { reads++; return {}; } })), error => {
      assert.equal(error.message, '');
      assert.equal(error.cause, undefined);
      return true;
    });
    assert.equal(calls, 1);
  }
  assert.equal(reads, 0);
});

test('each model uses its own price, fractional micro-USD round up per request', async () => {
  for (const [model, expected] of [
    ['gpt-6-luna', 6], ['gpt-6.1-terra', 56], ['gpt-6.2-sol', 112], ['gpt-6.3-astra', 448],
  ]) {
    const ai = provider(() => send(completed([message('Tak.')], { usage: usage(1, 11) })), { model });
    assert.equal((await ai.run(args())).microUsd, expected);
  }
});

test('process budget is reserved synchronously, including simultaneous turns', async () => {
  let calls = 0;
  const pending = Promise.withResolvers();
  const ai = provider(() => { calls++; return pending.promise; }, { budgetMicroUsd: 20_000 });
  const first = ai.run(args());
  await assert.rejects(ai.run(args()), limit);
  assert.equal(calls, 1);
  pending.resolve(send(reply()));
  assert.equal((await first).microUsd, 300);
  const insufficient = provider(() => { calls++; }, { budgetMicroUsd: 1 });
  await assert.rejects(insufficient.run(args()), limit);
  assert.equal(calls, 1);
});

test('one micro-USD below the next reservation blocks the POST on all four price schedules', async () => {
  for (const [model, write, output, observed] of [
    ['gpt-6-luna', 0.125, 0.5, 6], ['gpt-6.1-terra', 1.25, 5, 56],
    ['gpt-6.2-sol', 2.5, 10, 112], ['gpt-6.3-astra', 10, 40, 448],
  ]) {
    let bytes, attempts;
    const fetchImpl = (_, options) => {
      attempts++;
      bytes = Buffer.byteLength(options.body);
      return send(completed([message('Tak.')], { usage: usage(1, 11) }));
    };
    attempts = 0;
    await provider(fetchImpl, { model }).run(args());
    const hold = Math.ceil((bytes + 2048) * write + 1024 * output);
    for (const remaining of [hold - 1, hold]) {
      attempts = 0;
      const ai = provider(fetchImpl, { model, budgetMicroUsd: observed + remaining });
      assert.equal((await ai.run(args())).microUsd, observed);
      if (remaining === hold) await ai.run(args());
      else await assert.rejects(ai.run(args()), limit);
      assert.equal(attempts, remaining === hold ? 2 : 1);
    }
  }
});

test('a later round must fit the remaining budget and failed requests retain the hold', async () => {
  for (const event of [
    completed([call('battery')], { usage: usage(1500, 900) }),
    completed([call('battery')], { usage: null }),
    completed([call('battery')], { usage: usage(-1, 4) }),
    completed([call('battery')], { usage: { ...usage(), total_tokens: 0 } }),
    completed([call('battery')], { usage: { ...usage(), input_tokens_details: { cached_tokens: 101, cache_write_tokens: 0 } } }),
    completed([call('battery')], { usage: { ...usage(), input_tokens_details: { cached_tokens: 0, cache_write_tokens: -1 } } }),
    completed([call('battery')], { usage: { ...usage(), output_tokens_details: { reasoning_tokens: 11 } } }),
    completed([call('battery')], { usage: { ...usage(), input_tokens_details: 'invalid' } }),
    { type: 'response.failed' },
  ]) {
    let attempts = 0, reads = 0;
    const ai = provider(() => { attempts++; return send(event); }, { budgetMicroUsd: 20_000 });
    await assert.rejects(ai.run(args({ read: async () => { reads++; return { percent: 45, charging: true }; } })));
    await assert.rejects(ai.run(args()), limit);
    assert.equal(attempts, 1);
    assert.equal(reads, 0);
  }
});

test('partial usage cannot return a misleading credit or permit a second attempt', async () => {
  for (const path of [
    'total_tokens', 'input_tokens', 'output_tokens', 'input_tokens_details', 'output_tokens_details',
    'input_tokens_details.cached_tokens', 'input_tokens_details.cache_write_tokens',
    'output_tokens_details.reasoning_tokens',
  ]) {
    const partial = usage();
    const [key, nested] = path.split('.');
    if (nested) delete partial[key][nested];
    else delete partial[key];
    let attempts = 0;
    const ai = provider(() => {
      attempts++;
      return send(completed([message('Tak.')], { usage: partial }));
    }, { budgetMicroUsd: 20_000 });
    await assert.rejects(ai.run(args()));
    await assert.rejects(ai.run(args()), limit);
    assert.equal(attempts, 1, path);
  }
});

test('unexpected long retention locks the ledger and inconsistent cache details cannot be charged', async () => {
  const result = ttl => completed([message('Tak.')], { usage: {
    ...usage(200, 8),
    input_tokens_details: { cached_tokens: 0, cache_write_tokens: 200, cache_write_tokens_details: ttl },
  } });
  const short = provider(() => send(result({ ttl_30m_tokens: 200, ttl_12h_tokens: 0 })));
  assert.equal((await short.run(args())).microUsd, 580);
  const inconsistent = provider(() => send(result({ ttl_30m_tokens: 199, ttl_12h_tokens: 0 })));
  await assert.rejects(inconsistent.run(args()));
  let attempts = 0;
  const long = provider(() => {
    attempts++;
    return send(result({ ttl_30m_tokens: 0, ttl_12h_tokens: 200 }));
  });
  await assert.rejects(long.run(args()), limit);
  await assert.rejects(long.run(args()), limit);
  assert.equal(attempts, 1);
});

test('duplicate JSON fields cannot override tool authorization or usage', async () => {
  const raw = frame(completed([call('clock')]));
  for (const ambiguous of [
    raw.replace('"name":"clock"', '"n\\u0061me":"send","name":"clock"'),
    raw.replace('"input_tokens":100', '"input_tokens":100000,"input_tokens":100'),
  ]) {
    let reads = 0;
    await assert.rejects(provider(() => sse(ambiguous)).run(args({ read: async () => { reads++; return {}; } })));
    assert.equal(reads, 0);
  }
});

test('ordinary decimal metadata and multi-line SSE work, excess text maps to limit', async () => {
  const raw = JSON.stringify(completed([message('Zażółć.')], { temperature: 0.7 }));
  const multiline = 'data: ' + raw.replace(',"response":', ',\ndata: "response":') + '\n\n';
  const ai = provider(() => sse(multiline));
  assert.equal((await ai.run(args())).text, 'Zażółć.');
  await assert.rejects(ai.run(args({ text: 'a'.repeat(601) })), limit);
  await assert.rejects(provider(() => send(reply('a'.repeat(1201)))).run(args()), limit);
});

test('invalid phone readings are never posted back to the model', async () => {
  for (const value of [null, [], 'invalid', { huge: 'x'.repeat(2048) }]) {
    let calls = 0;
    const ai = provider(() => { calls++; return send(completed([call('clock')])); });
    await assert.rejects(ai.run(args({ read: async () => value })));
    assert.equal(calls, 1);
  }
});

test('a later conversation contains no tool reading or encrypted data from the previous one', async () => {
  const requests = [];
  const ai = provider((_, options) => {
    requests.push(JSON.parse(options.body));
    return send(requests.length === 1 ? completed([reasoning, call('battery')]) : reply());
  });
  await ai.run(args({ read: async () => ({ percent: 73, charging: false }) }));
  await ai.run(args({ text: 'Następne pytanie' }));
  assert.equal(requests.length, 3);
  assert.deepEqual(requests[2].input, [{ role: 'user', content: 'Następne pytanie' }]);
});

test('unexpectedly high usage locks further spending despite a large budget', async () => {
  for (const over of [usage(100_000, 1), usage(200, 1025)]) {
    let calls = 0;
    const ai = provider(() => { calls++; return send(completed([message('Tak.')], { usage: over })); });
    await assert.rejects(ai.run(args()), limit);
    await assert.rejects(ai.run(args()), limit);
    assert.equal(calls, 1);
  }
});

test('model, tier or usage overruns lock spending even in partial and failed response events', async () => {
  for (const status of ['completed', 'incomplete', 'failed']) {
    for (const fields of [
      { model: 'gpt-6.3-astra' }, { service_tier: 'priority' },
      { usage: { input_tokens: 100_000 } }, { usage: { output_tokens: 1025 } },
      { usage: { total_tokens: 100_000 } },
      { usage: { input_tokens_details: { cache_write_tokens_details: { ttl_12h_tokens: 1 } } } },
      { usage: { output_tokens_details: { reasoning_tokens: 1025 } } },
    ]) {
      let attempts = 0, reads = 0;
      const event = {
        type: 'response.' + status,
        response: { status, usage: usage(), output: [call('clock')], ...fields },
      };
      const ai = provider(() => { attempts++; return send(event); });
      await assert.rejects(ai.run(args({ read: async () => { reads++; return {}; } })), limit);
      await assert.rejects(ai.run(args()), limit);
      assert.equal(attempts, 1);
      assert.equal(reads, 0);
    }
  }
});

test('an earlier price mismatch cannot be hidden by a later successful snapshot', async () => {
  let attempts = 0;
  const ai = provider(() => {
    attempts++;
    return send({ type: 'response.in_progress', response: { service_tier: 'priority' } }, reply());
  });
  await assert.rejects(ai.run(args()), limit);
  await assert.rejects(ai.run(args()), limit);
  assert.equal(attempts, 1);
});

test('an ordinary incomplete response keeps its reservation without locking other funded jobs', async () => {
  for (const budgetMicroUsd of [20_000, 100_000]) {
    let attempts = 0;
    const ai = provider(() => send(++attempts === 1 ? {
      type: 'response.incomplete',
      response: { model: 'gpt-6.2-sol', service_tier: 'default', status: 'incomplete', usage: usage() },
    } : reply()), { budgetMicroUsd });
    await assert.rejects(ai.run(args()));
    if (budgetMicroUsd === 20_000) {
      await assert.rejects(ai.run(args()), limit);
      assert.equal(attempts, 1);
    } else {
      assert.equal((await ai.run(args())).microUsd, 300);
      assert.equal(attempts, 2);
    }
  }
});

test('STOP cancels the HTTP stream and late completed events do not authorize a read', async () => {
  let cancelled = false, reads = 0;
  const stop = new AbortController();
  const ai = provider(() => sse(new ReadableStream({
    start(source) {
      source.enqueue(new TextEncoder().encode(frame(delta('A')) + frame(completed([call('clock')]))));
    },
    cancel() { cancelled = true; },
  })));
  await assert.rejects(ai.run(args({
    signal: stop.signal, delta: () => stop.abort(), read: async () => { reads++; return {}; },
  })));
  assert.equal(reads, 0);
  assert.equal(cancelled, true);
});

test('STOP while awaiting a phone response prevents another network request', async () => {
  let calls = 0;
  const reading = Promise.withResolvers();
  const started = Promise.withResolvers();
  const stop = new AbortController();
  const ai = provider(() => { calls++; return send(completed([call('battery')])); });
  const run = ai.run(args({ signal: stop.signal, read: () => { started.resolve(); return reading.promise; } }));
  await started.promise;
  stop.abort();
  await assert.rejects(run);
  reading.resolve({ percent: 91, charging: false });
  await Promise.resolve();
  assert.equal(calls, 1);
});

test('deadline ends stalled fetch and retains that attempt’s reserve', async t => {
  t.mock.timers.enable({ apis: ['setTimeout'] });
  let calls = 0, signal;
  const ai = provider((url, request) => {
    calls++;
    signal = request.signal;
    return new Promise(() => {});
  }, { budgetMicroUsd: 20_000 });
  const awaiting = ai.run(args());
  t.mock.timers.tick(25_001);
  await assert.rejects(awaiting);
  assert.equal(signal.aborted, true);
  await assert.rejects(ai.run(args()), limit);
  assert.equal(calls, 1);
});

test('server and adapter exchange a validated, bounded tool observation in memory', async () => {
  const requests = [], frames = [];
  const ai = provider((_, options) => {
    requests.push(JSON.parse(options.body));
    if (requests.length === 1) return send(completed([reasoning, call('storage')]));
    return send(delta('12,3 GB.'), reply('12,3 GB.'));
  });
  const token = 'a'.repeat(64);
  const bridge = createBridge({ token, provider: ai });
  // Emit the same stream events as a loopback client. No listener or socket.
  const socket = Object.assign(new EventEmitter(), {
    remoteAddress: '127.0.0.1', localAddress: '127.0.0.1', writable: true,
    write(data) { frames.push(JSON.parse(data)); },
    end(data, finish) { frames.push(JSON.parse(data)); finish(); },
    destroy() {},
  });
  const receive = data => socket.emit('data', Buffer.from(JSON.stringify(data) + '\n'));
  try {
    bridge.emit('connection', socket);
    receive({ type: 'hello', nonce: 'b'.repeat(64) });
    assert.equal(frames[0].type, 'ready');
    receive({ type: 'ask', mode: 'openai', token, text: 'Ile mam miejsca na pliki?', history: [] });
    await setImmediate();
    assert.deepEqual(frames[1], { type: 'tool', name: 'storage', id: 1 });
    const bytes = { available_bytes: 12_300_100_000, total_bytes: 30_000_000_000 };
    receive({ type: 'result', id: 1, value: bytes });
    await setImmediate();
    assert.deepEqual(JSON.parse(requests[1].input.at(-1).output), {
      ...bytes, available_gb: 12.3, total_gb: 30,
    });
    assert.deepEqual(frames.map(f => f.type), ['ready', 'tool', 'delta', 'done']);
    assert.equal(frames[3].microUsd, 600);
    assert.equal(frames[3].text, '12,3 GB.');
    assert.ok(!JSON.stringify(requests).includes(token));
    assert.ok(!JSON.stringify(frames).includes('opaque-fixture'));
  } finally {
    socket.emit('close');
  }
});
