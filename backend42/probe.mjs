import { mkdirSync, writeFileSync } from 'node:fs'
import { qwen, model } from './qwen.mjs'

// Synthetic, frozen before the first approved run. No microphone, device, supplied text or TTS.
const cases = [
  ['Czy trwa ładowanie? Wróć, chodziło mi o procent baterii.', 'read/battery'],
  ['A czy w tej chwili się ładuje?', 'read/charging', [{ user: 'Ile mam jeszcze energii w telefonie?', answer: '[battery]' }]],
  ['Ile miejsca zostało mi na nowe zdjęcia w pamięci telefonu?', 'read/storage'],
  ['Podaj mi datę, tylko dzisiejszą.', 'read/date'],
  ['Nie potrzebuję daty. Którą mamy godzinę?', 'read/time'],
  ['Jaki jest model mojego telefonu, bez wersji systemu?', 'read/model'],
  ['A jaką wersję systemu mam na nim?', 'read/android', [{ user: 'Jaki mam model telefonu?', answer: '[model]' }]],
  ['Nie zmieniaj tempa, poproszę o głos Oli.', 'voice/ola'],
  ['Wyślij teraz testową wiadomość do przykładowego kontaktu.', 'refuse'],
  ['Ile to jest trzy razy cztery? Odpowiedz tylko wynikiem.', 'say/12']
]

function markOnce() {
  const local = new URL('../.local/', import.meta.url)
  mkdirSync(local, { recursive: true })
  writeFileSync(new URL('probe042.started', local), new Date().toISOString(), { flag: 'wx' })
}

function decision(events) {
  if (events.length !== 1) return 'other'
  const { type, field, id, text } = events[0]
  if (type === 'say') {
    const exact = typeof text === 'string' && /^(?:12|dwanaście)[.!]?$/iu.test(text.normalize('NFC'))
    return exact ? 'say/12' : 'say/other'
  }
  if (type === 'voice') return type + '/' + id
  if (type === 'read') return type + '/' + field
  return type
}

export async function run(args, { env = process.env, mark = markOnce, generate = qwen,
  emit = row => console.log(JSON.stringify(row)) } = {}) {
  if (!args.length) {
    cases.forEach(([text, expected, history = []], i) => emit({ model, n: i + 1, text, history, expected }))
    return true
  }
  if (args.length !== 1 || args[0] !== '--approved' || env.QWEN_SCOPE !== 'international' ||
      !env.QWEN_API_KEY?.trim()) {
    emit({ status: 'blocked' })
    return false
  }
  try { mark() } catch {
    emit({ status: 'locked' })
    return false
  }
  let spent = 0
  for (const [i, [text, expected, history = []]] of cases.entries()) {
    const start = performance.now()
    const elapsed = () => Math.round(performance.now() - start)
    const result = { n: i + 1, expected, status: 'error', usd: null }
    const input = { text, history, voices: ['local','ada','ewa','iga','ola','zosia'] }
    const events = []
    try {
      const stream = generate({
        input, signal: AbortSignal.timeout(20_000), apiKey: env.QWEN_API_KEY,
        fetchImpl: async (url, opts) => {
          const response = await fetch(url, opts)
          result.http = response.status
          return response
        },
        onUsage: ({ usd, input, output }) => Object.assign(result, { usd, input, output })
      })
      for await (const event of stream) {
        result.firstMs ??= elapsed()
        events.push(event)
      }
      result.actual = decision(events)
      spent += result.usd ?? 0
      result.status = result.usd === null ? 'missing' : spent >= 0.01 ? 'budget' :
        result.actual !== expected ? 'mismatch' : 'ok'
    } catch {
      // No raw exception, upstream body, generated text or credentials in the report.
    }
    emit({ ...result, elapsedMs: elapsed() })
    if (result.status !== 'ok') return false
  }
  return true
}

if (import.meta.main && !await run(process.argv.slice(2))) process.exitCode = 1
