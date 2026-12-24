// Isolated QA only. The companion controls ADB and supplies a random pairing
// token on stdin. There is no model endpoint available to this test.
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { createInterface } from 'node:readline'
import { createBridge } from '../bridge/server.mjs'
import { createGemini, GEMINI_MODEL } from '../bridge/gemini.mjs'

globalThis.fetch = () => { throw Error('A network request is forbidden') }
const lines = createInterface({ input: process.stdin })[Symbol.asyncIterator]()
const { value: token } = await lines.next()
const question = 'Ile mam baterii'
let count = 0
async function fixture(_url, init) {
  const { contents } = JSON.parse(init.body)
  assert.equal(contents[0].parts[0].text, question)
  let part
  if (++count === 1) {
    assert.equal(contents.length, 1)
    part = { functionCall: { id: 'one', name: 'battery', args: {} }, thoughtSignature: 'c2ln' }
  } else {
    assert.equal(count, 2)
    const result = contents[2].parts[0].functionResponse
    assert.equal(result.id, 'one')
    assert.equal(result.name, 'battery')
    const level = result.response.percent
    assert.ok(Number.isInteger(level))
    part = { text: 'Próba lokalna. Bateria ma ' + level + '%.' }
  }
  const reply = { candidates: [{ content: { role: 'model', parts: [part] }, finishReason: 'STOP' }],
    usageMetadata: { promptTokenCount: 6, candidatesTokenCount: 4, totalTokenCount: 10 },
    modelVersion: GEMINI_MODEL }
  return new Response('data: ' + JSON.stringify(reply) + '\n\n', { headers: { 'Content-Type': 'text/event-stream' } })
}
const provider = createGemini({ apiKey: 'fixture-only', budgetMicroUsd: 1000000, fetchImpl: fixture })
const server = createBridge({ token, provider })
server.listen(0, '127.0.0.1')
await once(server, 'listening')
console.log(server.address().port)
const end = await lines.next()
server.close()
assert.equal(end.value, 'stop')
assert.equal(count, 2)
console.log('PASS mock only • 2 simulated POSTs, 1 battery read, 0 Google requests')
