// Qwen3.8-Omni-Flash-Realtime, Singapore, USD/M tokens.
// https://docs.qwencloud.com/models/qwen3-8-omni-flash-realtime
// https://docs.qwencloud.com/api-reference/real-time-multimodal/server-events
const counters = ['total_tokens', 'input_tokens', 'output_tokens', 'input_tokens_details', 'output_tokens_details']
const record = value => value !== null && typeof value === 'object' && !Array.isArray(value)
const count = n => Number.isSafeInteger(n) && n >= 0

// Hundredths of a micro-USD. A function call can omit zero audio tokens.
function charge(details, total, audioRate, textRate) {
  if (!record(details)) throw new Error()
  const keys = Object.keys(details)
  if (!keys.length || keys.some(k => k !== 'audio_tokens' && k !== 'text_tokens')) throw new Error()
  const audio = Object.hasOwn(details, 'audio_tokens') ? details.audio_tokens : 0
  const text = Object.hasOwn(details, 'text_tokens') ? details.text_tokens : 0
  if (!count(audio) || !count(text) || total !== audio + text) throw new Error()
  return BigInt(audio) * audioRate + BigInt(text) * textRate
}

function cost(usage) {
  // Neither plugin fees nor additional modalities are part of this voice pilot.
  if (!record(usage) || Object.keys(usage).length !== counters.length ||
      !counters.every(k => Object.hasOwn(usage, k))) throw new Error()
  const { input_tokens: input, output_tokens: output, total_tokens: total } = usage
  if (![input, output, total].every(count) || total === 0 || total !== input + output) throw new Error()
  const incoming = charge(usage.input_tokens_details, input, 93n, 23n)
  const outgoing = charge(usage.output_tokens_details, output, 187n, 70n)
  // Round up once per response, after counting both speech and its transcript.
  return Number((incoming + outgoing + 99n) / 100n)
}

// Call once for each response.done, including interrupted turns. This detects
// spending after the fact. The owner must end the session on a false result.
export function createRealtimeBudget(budgetMicroUsd) {
  if (!count(budgetMicroUsd) || budgetMicroUsd === 0) throw new RangeError()
  let spent = 0
  let closed = false
  return {
    get spent() { return spent },
    settle(usage) {
      if (closed) return false
      closed = true
      try {
        const next = spent + cost(usage)
        if (!count(next)) return false
        spent = next
        closed = spent > budgetMicroUsd
        return !closed
      } catch {
        // Unknown cost. Keep only the last reliable amount and stay closed.
        return false
      }
    },
  }
}
