import { createHash } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'
import { makeServer } from './server.mjs'

async function* synthetic({ input, signal }) {
  const text = input.text.toLowerCase().trim().replace(/[.?!]+$/, '')
  if (text === 'wolna próba') {
    await delay(4100, null, { signal })
    yield { type: 'say', text: 'Próba zakończona.' }
  } else if (text === 'przerwij połączenie') {
    yield { type: 'say', text: 'Odpowiedź niepełna.' }
    await delay(40, null, { signal })
    throw new Error('test network failure')
  } else if (text === 'która godzina') yield { type: 'read', field: 'time' }
  else if (text === 'czemu nie mam internetu') yield { type: 'read', field: 'internet' }
  else if (text === 'nie słyszę dzwonka') yield { type: 'read', field: 'ring' }
  else if (text === 'ile mam baterii' || text === 'ile mam procent baterii') yield { type: 'read', field: 'battery' }
  else if (text === 'a czy się ładuje' && input.history.at(-1)?.answer === '[battery]') {
    yield { type: 'read', field: 'charging' }
  } else if (text === 'zakończ rozmowę') yield { type: 'end' }
  else {
    yield { type: 'say', text: 'To lokalna próba rozmowy.' }
    await delay(350, null, { signal })
    yield { type: 'say', text: 'To jest drugie zdanie.' }
  }
}

const question = 'Pytasz o internet czy o Bluetooth?'
const plans = new Map([
  ['ile mam baterii i czy się ładuje', 'now.battery,now.charging'],
  ['a czy się ładuje', 'now.charging'],
  ['czy ładowarka działa', 'now.supply'],
  ['czy mam włączone wifi', 'now.wifi'],
  ['jednak tylko godzina', 'now.time']
])

async function* syntheticPlan(options) {
  const { text, history } = options.input
  const q = text.toLowerCase().trim().replace(/[.?!]+$/, '').replaceAll('wi-fi', 'wifi')
  const answer = history.at(-1)?.answer
  if (plans.has(q)) yield { type: 'plan', steps: plans.get(q) }
  else if (q === 'a ile było na początku' && answer?.startsWith('[plan:now.battery')) {
    yield { type: 'plan', steps: 'first.battery' }
  } else if (q === 'jak z połączeniem') yield { type: 'say', text: question }
  else if (q === 'o internet' && answer === question) yield { type: 'plan', steps: 'now.internet' }
  else if (q === 'wyłącz wifi') yield { type: 'refuse' }
  else for await (const event of synthetic(options)) {
    yield event.type === 'read' ? { type: 'plan', steps: 'now.' + event.field } : event
  }
}

export function stub(port) {
  const server = makeServer({
    hash: createHash('sha256').update('A'.repeat(43)).digest(), maxTurns: 100, maxSpeechChars: 0,
    voices: [], turn: synthetic, plan: syntheticPlan, speech: () => { throw Error() }, log: () => {}
  })
  return server.listen(port, '127.0.0.1')
}

if (import.meta.main) {
  const server = stub(Number(process.argv[2] ?? 8042))
  server.once('listening', () => console.log('QA 127.0.0.1:' + server.address().port))
}
