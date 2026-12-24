// An explicit, finite PC-only comparison. No phone, files supplied by the
// operator, ADB, microphone, accounts or real tool results are used as input.
import { readFile } from 'node:fs/promises'
import { createHash } from 'node:crypto'
import { instructions, tools } from '../bridge/server.mjs'
import { hasEvidence } from '../bridge/evidence.mjs'
import { cloudProvider, disallowProxy } from '../bridge/providers.mjs'
import { GEMINI_MODEL } from '../bridge/gemini.mjs'
import { createLocal } from '../bridge/ollama.mjs'

const sha256 = '056473c23d5de58a5e5523fc6e042c5b2b193123384031ebc6d3d0e4617a5592'
const fixtures = {
  battery: { percent: 63, charging: false },
  storage: { available_bytes: 12e9, total_bytes: 32e9, available_gb: 12, total_gb: 32 },
  clock: { date: '2026-12-23', time: '13:47', zone: 'Europe/Warsaw' },
  device: { model: 'AVD', android_release: '16' },
}
const models = { gemini: GEMINI_MODEL, openai: 'gpt-6.2-sol', local: 'qwen3-vl:8b' }
const print = row => console.log(JSON.stringify(row))

export async function cases() {
  const data = (await readFile(new URL('flash-cases.json', import.meta.url), 'utf8')).replaceAll('\r\n', '\n')
  if (createHash('sha256').update(data).digest('hex') !== sha256) throw Error()
  const items = JSON.parse(data)
  if (items.length !== 10) throw Error()
  return items
}

export async function compare(provider, item) {
  const readings = new Map()
  const start = performance.now()
  let first
  const result = await provider.run({
    text: item.q, history: item.history, signal: AbortSignal.timeout(60000), instructions, tools,
    delta() { first ??= performance.now() },
    read(name) {
      if (readings.has(name) || !Object.hasOwn(fixtures, name)) throw Error()
      const value = Object.freeze({ ...fixtures[name] })
      readings.set(name, value)
      return value
    },
  })
  const actual = [...readings.keys()].sort()
  return {
    ...result, actual, exactTools: actual.join() === item.tools.toSorted().join(),
    evidence: hasEvidence(result.text, readings), elapsedMs: Math.round(performance.now() - start),
    firstProgressMs: first == null ? null : Math.round(first - start),
  }
}

async function main() {
  const mode = process.argv[2] ?? 'plan'
  const items = await cases()
  if (process.argv.length > 3) throw Error()
  if (mode === 'plan') {
    print({ mode, sha256, models, cases: items.length, requests: 0 })
    return
  }
  disallowProxy()
  if (!Object.hasOwn(models, mode)) throw Error()
  const model = models[mode]
  if (mode !== 'local' && process.env.ACCESSOS_MODEL && process.env.ACCESSOS_MODEL !== model) throw Error()
  const provider = mode === 'local' ? createLocal() : cloudProvider(mode, 'FIXTURES', process.env)
  print({ mode, model, sha256, cases: items.length, start: new Date().toISOString() })
  for (const [index, item] of items.entries()) {
    const number = index + 1
    try {
      print({ number, ...await compare(provider, item) })
    } catch (error) {
      // No automatic retries or resuming paid calls after a protocol failure.
      print({ number, stopped: error?.code === 'limit' ? 'limit' : 'error' })
      process.exitCode = 1
      return
    }
  }
}

if (import.meta.main) {
  main().catch(() => {
    console.error('Nie uruchomiono porównania. Sprawdź wariant, zgodę, budżet i integralność zestawu.')
    process.exitCode = 1
  })
}
