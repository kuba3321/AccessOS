import { LIMIT, check, bound, string, events, cloudTurn } from './cloud.mjs'

// Gemini Developer API, standard text only. No account, endpoint or key from Android.
export const GEMINI_MODEL = 'gemini-3.8-flash'
const endpoint = 'https://generativelanguage.googleapis.com/v1beta/models/' + GEMINI_MODEL + ':streamGenerateContent?alt=sse'
const phone = new Set(['battery', 'clock', 'device', 'storage'])
const outputLimit = 1024
const maximumParts = 1024
const regularFrom = Date.UTC(2027, 0, 1)
const record = value => value !== null && typeof value === 'object' && !Array.isArray(value)

function request({ text, instructions, tools, history }) {
  check(Array.isArray(history) && Array.isArray(tools))
  bound(history.length, 4)
  bound(tools.length, phone.size)
  const contents = []
  function add(role, line) {
    contents.push({ role, parts: [{ text: string(line, role === 'user' ? 600 : 1200) }] })
  }
  for (const { q, a } of history) {
    add('user', q)
    add('model', a)
  }
  add('user', text)
  const names = new Set()
  const functionDeclarations = tools.map(({ name, description }) => {
    check(phone.has(name) && !names.has(name))
    names.add(name)
    // Google recommends omitting parameters for a no-argument function.
    return { name, description: string(description, 512) }
  })
  check(names.size > 0)
  return {
    contents, systemInstruction: { parts: [{ text: string(instructions, 8192) }] },
    tools: [{ functionDeclarations }], toolConfig: { functionCallingConfig: { mode: 'AUTO' } },
    generationConfig: { maxOutputTokens: outputLimit, thinkingConfig: { thinkingLevel: 'LOW' } },
  }
}

// Standard text price in nano-USD per token, including thinking in output.
// Always reserve at the higher announced price. A free project may actually pay zero.
function price(input, output, cached, regular) {
  const nano = (input - cached) * 750 + cached * 75 + output * 3750
  return Math.ceil(nano * (regular ? 2 : 1) / 1000)
}

function budgetFor(budget) {
  let left = budget
  let locked = false
  function quote(body) {
    const bytes = Buffer.byteLength(body)
    bound(bytes, 64 * 1024)
    const limit = bytes + 2048
    const held = price(limit, outputLimit, 0, true)
    if (locked || left < held) throw LIMIT
    return { limit, held }
  }
  function reserve(body) {
    const { limit, held } = quote(body)
    left -= held
    const observed = new Map()
    // A blocked or truncated response can still incur a charge. Notice an
    // overrun even when no successful terminal event will follow.
    function observe(usage) {
      check(record(usage))
      const { promptTokenCount: prompt = 0, candidatesTokenCount: candidates = 0,
        thoughtsTokenCount: thoughts = 0, toolUsePromptTokenCount: tools = 0, totalTokenCount: total = 0 } = usage
      if (prompt + tools > limit || candidates + thoughts > outputLimit || total > limit + outputLimit ||
          ![undefined, 'unspecified', 'UNSPECIFIED', 'standard', 'STANDARD'].includes(usage.serviceTier)) {
        locked = true
        throw LIMIT
      }
      for (const key of ['promptTokenCount', 'cachedContentTokenCount', 'toolUsePromptTokenCount',
        'candidatesTokenCount', 'thoughtsTokenCount', 'totalTokenCount']) {
        if (usage[key] === undefined) continue
        check(Number.isSafeInteger(usage[key]) && usage[key] >= (observed.get(key) ?? 0))
        observed.set(key, usage[key])
      }
    }
    function settle(usage) {
      const { promptTokenCount: prompt, candidatesTokenCount: candidates, cachedContentTokenCount: cached = 0,
        thoughtsTokenCount: thoughts = 0, toolUsePromptTokenCount: tools = 0, totalTokenCount: total } = usage
      for (const [key, count] of observed) check((usage[key] ?? 0) === count)
      const input = prompt + tools
      const output = candidates + thoughts
      check(prompt > 0 && candidates > 0 && cached <= prompt && total === input + output)
      const cost = price(input, output, cached, Date.now() >= regularFrom)
      left += held - cost
      return { input, output, cost }
    }
    return { observe, settle }
  }
  return { quote, reserve }
}

function validatePart(part) {
  check(record(part) && Object.keys(part).every(key =>
    ['text', 'thought', 'functionCall', 'thoughtSignature'].includes(key)))
  if (part.thoughtSignature !== undefined) {
    check(/^[A-Za-z0-9+/_-]+={0,2}$/.test(string(part.thoughtSignature, 48 * 1024)))
  }
  if (part.thought !== undefined) check(typeof part.thought === 'boolean')
  if (Object.hasOwn(part, 'functionCall')) {
    check(!part.thought && !Object.hasOwn(part, 'text'))
    const call = part.functionCall
    check(record(call) && Object.keys(call).every(key => ['id', 'name', 'args'].includes(key)))
    check(typeof call.id === 'string' && /^[\x21-\x7e]{1,256}$/.test(call.id))
    check(call.args === undefined || (record(call.args) && !Object.keys(call.args).length))
  } else {
    // A terminal signature may arrive in a part with empty text.
    check(typeof part.text === 'string' || (part.text === undefined && part.thoughtSignature))
  }
}

async function stream(response, signal, observe, delta) {
  const parts = []
  let ended = false, usage, version, responseId, answer = '', called = false
  for await (const { name, event } of events(response, signal)) {
    signal.throwIfAborted()
    check((!name || name === 'message') && record(event))
    if (event.usageMetadata !== undefined) observe(event.usageMetadata)
    check(!event.error && !event.promptFeedback?.blockReason)
    if (event.modelVersion !== undefined) {
      check(event.modelVersion === GEMINI_MODEL)
      version = event.modelVersion
    }
    if (event.responseId !== undefined) {
      check(!responseId || responseId === event.responseId)
      responseId = string(event.responseId, 512)
    }
    if (!event.candidates?.length) {
      // Only a single trailing accounting event is allowed, never more content.
      check(ended && !usage && record(event.usageMetadata) &&
        (event.candidates === undefined || Array.isArray(event.candidates)))
      usage = event.usageMetadata
      continue
    }
    check(!ended && Array.isArray(event.candidates) && event.candidates.length === 1)
    const candidate = event.candidates[0]
    check(record(candidate) && (candidate.index === undefined || candidate.index === 0))
    check(!candidate.safetyRatings?.some(r => r.blocked))
    if (candidate.finishReason !== undefined) {
      check(candidate.finishReason === 'STOP')
      ended = true
      usage = event.usageMetadata
    }
    if (candidate.content === undefined || (record(candidate.content) && !Object.keys(candidate.content).length)) {
      check(ended)
      continue
    }
    const { role, parts: next } = candidate.content
    check(role === 'model' && Array.isArray(next))
    bound(parts.length + next.length, maximumParts)
    for (const part of next) {
      signal.throwIfAborted()
      validatePart(part)
      parts.push(part)
      if (part.functionCall) called = true
      // Progress only. The client never displays or speaks fragments. A
      // preliminary tool preamble is discarded from the eventual answer.
      if (!called && !part.thought && part.text) {
        answer += part.text
        bound(answer.length, 1200)
        delta?.(part.text)
      }
    }
  }
  signal.throwIfAborted()
  check(ended && version === GEMINI_MODEL && record(usage) && parts.length)
  return { parts, usage, answer }
}

export function createGemini({ apiKey, budgetMicroUsd, model = GEMINI_MODEL, fetchImpl = fetch }) {
  check(model === GEMINI_MODEL && typeof apiKey === 'string' && /^[\x21-\x7e]{1,512}$/.test(apiKey))
  check(Number.isSafeInteger(budgetMicroUsd) && budgetMicroUsd > 0 && typeof fetchImpl === 'function')
  const budget = budgetFor(budgetMicroUsd)

  async function turn(args, signal) {
    const body = request(args)
    const allowed = new Set(body.tools[0].functionDeclarations.map(t => t.name))
    const ids = new Set()
    const totals = { inputTokens: 0, outputTokens: 0, microUsd: 0 }
    let emitted = 0
    // Each non-final step consumes at least one of the four read capabilities.
    for (let step = 0; step <= args.tools.length; step++) {
      const json = JSON.stringify(body)
      signal.throwIfAborted()
      const { observe, settle } = budget.reserve(json)
      const response = await fetchImpl(endpoint, {
        method: 'POST', redirect: 'error', body: json, signal,
        headers: { 'x-goog-api-key': apiKey, 'Content-Type': 'application/json', Accept: 'text/event-stream' },
      })
      signal.throwIfAborted()
      const { parts, usage, answer } = await stream(response, signal, observe, chunk => {
        // Tool preambles may span several steps. Keep the entire turn's
        // progress within the phone's limit even if the answer is longer.
        emitted += chunk.length
        if (emitted <= 1200) args.delta?.(chunk)
      })
      const { input, output, cost } = settle(usage)
      totals.inputTokens += input
      totals.outputTokens += output
      totals.microUsd += cost
      const calls = parts.filter(p => p.functionCall)
      if (!calls.length) return { text: string(answer, 1200).trim(), ...totals }

      // Validate the full parallel batch before the first read. Keep signatures
      // on their original parts, send one ordered group of matching responses.
      check(calls[0].thoughtSignature)
      const results = calls.map(({ functionCall: { id, name } }) => {
        check(allowed.delete(name) && !ids.has(id))
        ids.add(id)
        return { functionResponse: { name, id, response: {} } }
      })
      body.contents.push({ role: 'model', parts }, { role: 'user', parts: results })
      for (const { functionResponse } of results) {
        budget.quote(JSON.stringify(body))
        signal.throwIfAborted()
        const value = await args.read(functionResponse.name)
        signal.throwIfAborted()
        // The bridge validates the full schema for each of the four readings.
        check(record(value))
        bound(Buffer.byteLength(JSON.stringify(value)), 2048)
        functionResponse.response = value
      }
    }
    throw new Error()
  }

  return { mode: 'gemini', run: cloudTurn(turn) }
}
