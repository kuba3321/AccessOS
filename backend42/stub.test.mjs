import { test } from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { stub } from './stub.mjs'

test('loopback stub handles only the agreed synthetic context and makes no speech call', async t => {
  const gateway = stub(0)
  t.after(() => gateway.close())
  await once(gateway, 'listening')
  assert.equal(gateway.address().address, '127.0.0.1')
  const url = 'http://127.0.0.1:' + gateway.address().port + '/v1/'
  const headers = { authorization: 'Bearer ' + 'A'.repeat(43), 'content-type': 'application/json' }
  const voices = await (await fetch(url + 'voices', { headers })).json()
  assert.deepEqual(voices, { voices: ['local'] })
  const post = (body, route = 'turn') => fetch(url + route, { headers, body: JSON.stringify(body), method: 'POST' })
  async function turn(text, history = []) {
    const response = await post({ text, history, ...voices })
    const events = (await response.text()).trim().split('\n').map(l => JSON.parse(l))
    assert.deepEqual(events.pop(), { type: 'done' })
    return events
  }
  assert.deepEqual(await turn('Która godzina?'), [{ type: 'read', field: 'time' }])
  const problem = 'Czemu nie mam internetu?'
  assert.deepEqual(await turn(problem), [{ type: 'read', field: 'internet' }])
  assert.deepEqual(await turn('Nie słyszę dzwonka', [{ user: problem, answer: '[internet]' }]),
    [{ type: 'read', field: 'ring' }])
  assert.deepEqual((await turn('Zmień głośność dzwonka.')).map(e => e.type), ['say','say'])
  const user = 'Ile mam baterii?'
  assert.deepEqual(await turn(user), [{ type: 'read', field: 'battery' }])
  assert.deepEqual(await turn('A czy się ładuje?', [{ user, answer: '[battery]' }]), [{ type: 'read', field: 'charging' }])
  assert.deepEqual((await turn('A czy się ładuje?')).map(e => e.type), ['say','say'])
  assert.deepEqual(await turn('Zakończ rozmowę'), [{ type: 'end' }])
  assert.equal((await post({ voice: 'ola', text: 'próba' }, 'speech')).status, 400)
})
