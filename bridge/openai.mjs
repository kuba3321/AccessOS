import { LIMIT, check, bound, string, events, cloudTurn } from './cloud.mjs';

// Responses API, one stateless conversation per run. Only the server creates an
// adapter. Never accept a model, endpoint, API key or price from the phone.
const ENDPOINT = 'https://api.openai.com/v1/responses';
const PHONE = new Set(['battery', 'storage', 'clock', 'device']);
// Only direct, synchronous, top-level functions are registered. No namespaces.
const CALL_FIELDS = new Set([
  'type', 'name', 'arguments', 'call_id', 'id', 'status', 'async', 'caller', 'created_by',
]);
const OUTPUT = 1024;
const MAX_TEXT = 1200;

// Standard short-context price in nano-USD per token, 23 Dec 2026.
// [input, cache read, 30 min cache write, output including reasoning]
const RATES = new Map([
  ['gpt-6.2-sol', [2000, 100, 2500, 10000]],
  ['gpt-6.1-terra', [1000, 50, 1250, 5000]],
  ['gpt-6-luna', [100, 10, 125, 500]],
  ['gpt-6.3-astra', [8000, 400, 10000, 40000]],
]);

function requestFor(model, { text, history, instructions, tools }) {
  check(Array.isArray(history) && Array.isArray(tools));
  bound(history.length, 4);
  bound(tools.length, PHONE.size);
  const input = [];
  for (const { q, a } of history) {
    input.push({ role: 'user', content: string(q, 600) }, { role: 'assistant', content: string(a, MAX_TEXT) });
  }
  input.push({ role: 'user', content: string(text, 600) });
  const names = new Set();
  const functions = tools.map(({ name, description }) => {
    check(PHONE.has(name) && !names.has(name));
    names.add(name);
    return {
      type: 'function', name, description: string(description, 512), strict: true, allowed_callers: ['direct'],
      parameters: { type: 'object', properties: {}, required: [], additionalProperties: false },
    };
  });
  return {
    model, instructions: string(instructions, 8192), input, tools: functions,
    stream: true, store: false, service_tier: 'default', max_output_tokens: OUTPUT,
    reasoning: { effort: 'low' }, parallel_tool_calls: false,
    // No explicit breakpoints. Do not write or read cached prompt prefixes.
    prompt_cache_options: { mode: 'explicit' },
  };
}

function microUsd([input, cached, write, output], tokensIn, tokensOut, hits = 0, writes = 0) {
  return Math.ceil(((tokensIn - hits - writes) * input + hits * cached + writes * write +
    tokensOut * output) / 1000);
}

// A single ledger per adapter, shared across concurrent turns. Reserve before
// fetch, never release an uncertain charge on HTTP error, timeout or STOP.
function ledger(model, budget) {
  const rates = RATES.get(model);
  let available = budget;
  let locked = false;
  function quote(bytes) {
    bound(bytes, 64 * 1024);
    // Conservatively estimate text from UTF-8 bytes plus formatting overhead.
    // The local estimate is not a provider-side billing cap.
    const inputLimit = bytes + 2048;
    const held = microUsd(rates, inputLimit, OUTPUT, 0, inputLimit);
    if (locked || available < held) throw LIMIT;
    return { held, inputLimit };
  }
  function reserve(bytes) {
    const { held, inputLimit } = quote(bytes);
    available -= held;
    // Failed and incomplete responses can also incur costs. Detect a broken
    // price assumption even if the remaining usage fields are unavailable.
    function observe(response) {
      const { usage } = response;
      const details = usage?.input_tokens_details;
      if ((response.model != null && response.model !== model) ||
          (response.service_tier != null && response.service_tier !== 'default') ||
          usage?.input_tokens > inputLimit || usage?.output_tokens > OUTPUT ||
          usage?.total_tokens > inputLimit + OUTPUT ||
          usage?.output_tokens_details?.reasoning_tokens > OUTPUT ||
          details?.cached_tokens > inputLimit || details?.cache_write_tokens > inputLimit ||
          details?.cache_write_tokens_details?.ttl_12h_tokens > 0) {
        locked = true;
        throw LIMIT;
      }
    }
    function settle(usage) {
      const { input_tokens: input, output_tokens: output,
        input_tokens_details: details, output_tokens_details: generated } = usage;
      const ttl = details?.cache_write_tokens_details;
      const { cached_tokens: hits, cache_write_tokens: writes } = details;
      const { reasoning_tokens: reasoning } = generated;
      check([input, output, hits, writes, reasoning].every(n => Number.isSafeInteger(n) && n >= 0));
      check(ttl === undefined || (ttl?.ttl_12h_tokens === 0 && ttl.ttl_30m_tokens === writes));
      check(input > 0 && output > 0 && hits + writes <= input && reasoning <= output);
      check(usage.total_tokens === input + output);
      const cost = microUsd(rates, input, output, hits, writes);
      available += held - cost;
      return { input, output, cost };
    }
    return { observe, settle };
  }
  return { quote, reserve };
}

async function stream(response, signal, observe, delta) {
  let preview = '';
  const commentary = new Set();
  for await (const { name, event } of events(response, signal)) {
    check(typeof event.type === 'string' && (!name || event.type === name));
    signal.throwIfAborted();
    if (event.response != null) observe(event.response);
    switch (event.type) {
      case 'response.output_item.added':
        if (event.item?.phase === 'commentary') commentary.add(event.output_index);
        break;
      case 'response.output_text.delta':
        if (commentary.has(event.output_index)) break;
        check(typeof event.delta === 'string');
        preview += event.delta;
        bound(preview.length, MAX_TEXT);
        if (event.delta) delta?.(event.delta);
        break;
      case 'response.completed':
        return { result: event.response, preview };
      case 'response.failed':
      case 'response.incomplete':
      case 'response.refusal.delta':
      case 'response.refusal.done':
      case 'error':
        throw new Error();
    }
  }
}

function identifier(value) {
  // Pilot IDs are bounded opaque ASCII tokens, never free text or instructions.
  check(typeof value === 'string' && /^[A-Za-z0-9._:-]{1,200}$/.test(value));
}

function directCall(item) {
  check(Object.keys(item).every(key => CALL_FIELDS.has(key)));
  check(item.async === undefined || item.async === false);
  check(item.status === undefined || item.status === 'completed');
  check(item.caller == null || (item.caller.type === 'direct' && Object.keys(item.caller).length === 1));
  check(typeof item.arguments === 'string' && /^[ \t\n\r]*\{[ \t\n\r]*\}[ \t\n\r]*$/.test(item.arguments));
  identifier(item.call_id);
  if (item.id !== undefined) identifier(item.id);
}

function interpret(output, preview) {
  check(Array.isArray(output) && output.length > 0 && output.length <= 16);
  let call, answer;
  for (const item of output) {
    check(item.status == null || item.status === 'completed');
    if (item.created_by !== undefined) identifier(item.created_by);
    switch (item.type) {
      case 'reasoning':
        break;
      case 'function_call':
        check(!call);
        directCall(item);
        call = item;
        break;
      case 'message': {
        check(item.role === 'assistant' && Array.isArray(item.content));
        const text = item.content.map(part => {
          check(part.type === 'output_text' && typeof part.text === 'string');
          return part.text;
        }).join('');
        if (item.phase === 'commentary') break;
        check(answer === undefined && (item.phase == null || item.phase === 'final_answer'));
        answer = string(text, MAX_TEXT);
        break;
      }
      default:
        throw new Error();
    }
  }
  if (call) {
    check(answer === undefined && !preview);
    for (const item of output) {
      if (item.type === 'reasoning') string(item.encrypted_content, 48 * 1024);
    }
    return { call };
  }
  check(answer !== undefined && (!preview || preview === answer));
  return { text: answer };
}

export function createOpenAI({ apiKey, model = 'gpt-6.2-sol', budgetMicroUsd, fetchImpl = fetch }) {
  check(typeof apiKey === 'string' && /^[\x21-\x7e]{1,512}$/.test(apiKey) && RATES.has(model));
  check(Number.isSafeInteger(budgetMicroUsd) && budgetMicroUsd > 0 && typeof fetchImpl === 'function');
  const budget = ledger(model, budgetMicroUsd);

  async function turn(args, signal) {
    const body = requestFor(model, args);
    const allowed = new Set(body.tools.map(t => t.name));
    const ids = new Set();
    const totals = { inputTokens: 0, outputTokens: 0, microUsd: 0 };
    // Sequential zero-argument reads. At most four calls and one final answer.
    for (let round = 0; round <= body.tools.length; round++) {
      const json = JSON.stringify(body);
      signal.throwIfAborted();
      const { observe, settle } = budget.reserve(Buffer.byteLength(json));
      const response = await fetchImpl(ENDPOINT, {
        method: 'POST', redirect: 'error', signal, body: json,
        headers: {
          Authorization: 'Bearer ' + apiKey,
          'Content-Type': 'application/json',
          Accept: 'text/event-stream',
        },
      });
      signal.throwIfAborted();
      const { result, preview } = await stream(response, signal, observe, args.delta);
      signal.throwIfAborted();
      check(result.status === 'completed' && result.error == null && result.incomplete_details == null);
      const { input, output, cost } = settle(result.usage);
      totals.inputTokens += input;
      totals.outputTokens += output;
      totals.microUsd += cost;

      const decision = interpret(result.output, preview);
      if (!decision.call) return { text: decision.text, ...totals };
      const { name, call_id } = decision.call;
      check(allowed.delete(name) && !ids.has(call_id));
      ids.add(call_id);
      // Replay every stateless output in order. created_by is response-only.
      const replay = result.output.map(({ created_by, ...item }) => item);
      const observation = { type: 'function_call_output', call_id, output: '{}' };
      body.input.push(...replay, observation);
      // Skip a needless phone read when even an empty observation cannot fit.
      // The exact body is always checked and reserved again before the POST.
      budget.quote(Buffer.byteLength(JSON.stringify(body)));
      signal.throwIfAborted();
      const observed = await args.read(name);
      signal.throwIfAborted();
      // The server validates the exact shape of the phone's reply for this name.
      check(observed && typeof observed === 'object' && !Array.isArray(observed));
      const encoded = JSON.stringify(observed);
      bound(Buffer.byteLength(encoded), 2048);
      observation.output = encoded;
    }
    throw new Error();
  }

  return {
    mode: 'openai',
    run: cloudTurn(turn),
  };
}
