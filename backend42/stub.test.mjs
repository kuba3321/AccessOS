import { test } from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { stub } from './stub.mjs'

test('v2 QA accepts completed plans and open clarifications in context, never raw values', async t => {
  const gateway = stub(0)
  t.after(() => gateway.close())
  await once(gateway, 'listening')
  const url = 'http://127.0.0.1:' + gateway.address().port + '/v2/turn'
  const headers = { authorization: 'Bearer ' + 'A'.repeat(43), 'content-type': 'application/json' }
  async function turn(text, history = []) {
    const body = JSON.stringify({ text, history, voices: ['local'] })
    const result = await fetch(url, { method: 'POST', headers, body })
    assert.equal(result.status, 200)
    const events = (await result.text()).trim().split('\n').map(l => JSON.parse(l))
    assert.deepEqual(events.pop(), { type: 'done' })
    return events
  }
  const user = 'Ile mam baterii i czy się ładuje?'
  assert.deepEqual(await turn(user), [{ type: 'plan', steps: 'now.battery,now.charging' }])
  assert.deepEqual(await turn('A ile było na początku?', [{ user, answer: '[plan:now.battery,now.charging]' }]),
    [{ type: 'plan', steps: 'first.battery' }])
  assert.deepEqual(await turn('A czy się ładuje?'), [{ type: 'plan', steps: 'now.charging' }])
  assert.deepEqual(await turn('Czy ładowarka działa?'), [{ type: 'plan', steps: 'now.supply' }])
  assert.deepEqual(await turn('Czy mam włączone WiFi?'), [{ type: 'plan', steps: 'now.wifi' }])
  assert.deepEqual(await turn('Jednak tylko godzina.'), [{ type: 'plan', steps: 'now.time' }])
  const question = 'Jak z połączeniem?'
  const answer = 'Pytasz o internet czy o Bluetooth?'
  assert.deepEqual(await turn(question), [{ type: 'say', text: answer }])
  assert.deepEqual(await turn('O internet.', [{ user: question, answer }]), [{ type: 'plan', steps: 'now.internet' }])
  assert.deepEqual(await turn('Wyłącz Wi-Fi!'), [{ type: 'refuse' }])
  assert.deepEqual(await turn('Zakończ rozmowę'), [{ type: 'end' }])
})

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
