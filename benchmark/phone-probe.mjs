// No Android, cloud or account. Test criteria never reach the provider.
import { readFile } from 'node:fs/promises'
import { createHash } from 'node:crypto'
import { instructions, tools } from '../bridge/server.mjs'
import { createLocal } from '../bridge/ollama.mjs'
import { hasEvidence } from '../bridge/evidence.mjs'

const fixtures = {
  battery: { percent: 63, charging: false },
  storage: { available_bytes: 12e9, total_bytes: 32e9, available_gb: 12, total_gb: 32 },
  clock: { date: '2026-12-23', time: '13:47', zone: 'Europe/Warsaw' },
  device: { model: 'AVD', android_release: '16' },
}
const source = await readFile(new URL('phone-probe.json', import.meta.url))
const items = JSON.parse(source)
console.log(JSON.stringify({ sha256: createHash('sha256').update(source).digest('hex') }))
const llm = createLocal()
for (let run = 1; run <= 3; run++) {
  for (const [i, item] of items.entries()) {
    const readings = new Map()
    const start = performance.now()
    const result = await llm.run({
      text: item.q, history: [], signal: AbortSignal.timeout(60000), instructions, tools,
      delta() {},
      read(name) {
        if (readings.has(name) || !Object.hasOwn(fixtures, name)) throw Error('Invalid read')
        readings.set(name, fixtures[name])
        return fixtures[name]
      },
    })
    const elapsedMs = Math.round(performance.now() - start)
    const actual = [...readings.keys()].sort()
    const exactTools = actual.join() === item.tools.toSorted().join()
    const evidence = hasEvidence(result.text, readings)
    console.log(JSON.stringify({ run, number: i + 1, actual, exactTools, evidence, elapsedMs, text: result.text }))
  }
}
