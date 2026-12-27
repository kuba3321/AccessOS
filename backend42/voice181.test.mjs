import { test } from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { createServer } from 'node:http'
import { setImmediate } from 'node:timers/promises'
import { WebSocket } from 'ws'
import { attachAsr } from './asr.mjs'

const pcm = Buffer.alloc(1280, 7)
const headers = {'X-AccessOS-Listen':'181','X-Mila-Owner':'106','X-Mila-Features-Client':'101'}

for (const reason of ['STOP','revocation','expired access','budget refusal','malformed PCM']) {
  test('181 never opens Scribe on first-frame ' + reason, {timeout:4000}, async t => {
    const server = createServer()
    const requested = Promise.withResolvers(), decision = Promise.withResolvers()
    const released = Promise.withResolvers()
    const reservations = [], messages = []
    let revoke, expired = false, connections = 0
    const speaking = attachAsr(server, {
      scribeKey:'fixture', authorize:async () => 'phone',
      watch(_, stop) {
        revoke = stop
        return {
          async check() {
            if (expired) stop(401)
            return !expired
          },
          release:released.resolve
        }
      },
      reserve(...args) {
        reservations.push(args)
        requested.resolve()
        return decision.promise
      },
      connect() { ++connections; throw Error('unexpected provider connection') }
    })
    server.listen(0,'127.0.0.1')
    await once(server,'listening')
    const phone = new WebSocket('ws://127.0.0.1:' + server.address().port + '/v3/listen', {headers})
    t.after(() => { phone.terminate(); server.close() })
    phone.on('message', raw => messages.push(JSON.parse(raw)))
    await Promise.race([once(phone,'message'),requested.promise])
    assert.deepEqual(reservations, [], 'ready must precede the first reservation')
    assert.deepEqual(messages, [{type:'ready',maxChars:2000}])
    assert.equal(connections, 0)
    const closed = once(phone,'close')
    if (reason === 'malformed PCM') {
      phone.send(pcm.subarray(1))
    } else {
      phone.send(pcm)
      await requested.promise
      phone.send(pcm)
      phone.ping()
      await once(phone,'pong')
      assert.equal(connections, 0)
      assert.equal(speaking('phone'), false)
      if (reason === 'STOP') phone.close()
      if (reason === 'revocation') revoke(401)
      if (reason === 'STOP' || reason === 'revocation') await released.promise
      // Another process can revoke access without firing the local callback.
      expired = reason === 'expired access'
      decision.resolve(reason !== 'budget refusal')
    }
    await Promise.all([closed,released.promise])
    await setImmediate() // Allow a late reservation to resume after STOP.
    assert.deepEqual(reservations, reason === 'malformed PCM' ? [] : [['phone',10,{owner106:true}]])
    assert.equal(connections, 0)
    assert.equal(speaking('phone'), false)
    assert.deepEqual(messages.slice(1), reason === 'STOP' ? [] : [{type:'error'}])
  })
}
