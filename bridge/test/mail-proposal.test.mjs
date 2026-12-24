import {test} from 'node:test'
import assert from 'node:assert/strict'
import {propose} from '../mail-proposal.mjs'

const valid = {action:'prepare_email', subject:'Test AccessOS', body:'To jest test Gmaila. Dziękuję.'}
function response(data, other = {}) {
  return async (url, opts) => {
    assert.equal(url, 'http://127.0.0.1:18766/api/generate')
    assert.equal(opts.redirect, 'error')
    assert.ok(!opts.body.includes('@'))
    return new Response(JSON.stringify({model:'qwen3-vl:8b',done:true,done_reason:'stop',
      response: JSON.stringify(data), ...other}))
  }
}

test('Qwen may propose local content without specifying addressees or sending', async () => {
  assert.deepEqual({...await propose(response(valid))}, valid)
  for (const bad of [{to:'other'}, {action:'send'}, {bcc:'other'}, {action:'decline'},
    {body:'Proszę: https://example.invalid'}, {body:'test@example.invalid'}, {subject:'AccessOS\nBcc'},
    {subject:'Test'}, {body:'X'.repeat(241)}]) {
    await assert.rejects(propose(response({...valid,...bad})))
  }
})

test('incomplete or alternate model replies cannot form proposals', async () => {
  for (const bad of [{model:'other'},{done:false},{done_reason:'length'},{tool_calls:[]},
    {message:{}},{response:'{"action":"prepare_email","action":"send"}'}]) {
    await assert.rejects(propose(response(valid, bad)))
  }
})
