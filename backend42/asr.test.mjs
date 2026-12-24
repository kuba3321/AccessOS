import { test } from 'node:test'
import assert from 'node:assert/strict'
import { setTimeout as sleep } from 'node:timers/promises'
import { once } from 'node:events'
import { createServer } from 'node:http'
import { WebSocketServer, WebSocket as Client } from 'ws'
import { attachAsr } from './asr.mjs'

const pcm = Buffer.alloc(1280, 7)
const transcribe = 'conversation.item.input_audio_transcription.'
async function rig(t, options = {}) {
  const calls = [], logs = [], reservations = [], headers = [], upstreamClients = []
  const upstreams = new WebSocketServer({host:'127.0.0.1', port:0})
  await once(upstreams,'listening')
  const reply = (type,extra={}) => upstream?.send(JSON.stringify({type,...extra}))
  let upstream
  upstreams.on('connection',(ws,req)=>{
    headers.push(req.headers['xi-api-key'] ?? req.headers.authorization)
    upstream = ws
    ws.on('message', raw => {
      const event = JSON.parse(raw)
      calls.push(event)
      if (event.type === 'session.update') reply('session.updated')
    })
    if (options.delaySecond && headers.length > 1) return
    if (req.headers['xi-api-key']) ws.send(JSON.stringify({message_type:'session_started'}))
    else reply('session.created')
  })
  const server = createServer()
  attachAsr(server, {
    apiKey:'fixture',log: record => logs.push(record),
    authorize: async req => req.headers.authorization === 'Bearer demo' ? 'phone' : null,
    reserve: async (...args) => { reservations.push(args); return true },
    connect: (url, init) => {
      const ws = new WebSocket('ws://127.0.0.1:'+upstreams.address().port,init)
      upstreamClients.push(ws)
      return ws
    },
    ...options
  })
  server.listen(0,'127.0.0.1')
  await once(server,'listening')
  const clients = []
  function connect(path='/v3/listen',authorization='Bearer demo') {
    const client = new Client('ws://127.0.0.1:'+server.address().port+path,{headers:{authorization}})
    clients.push(client)
    client.on('error',()=>{})
    return client
  }
  t.after(() => {
    clients.forEach(c => c.terminate())
    upstreams.clients.forEach(c => c.terminate())
    upstreams.close()
    server.close()
  })
  return { connect, reply, calls, reservations, headers, logs, upstreams, upstreamClients }
}
const read = async c => JSON.parse((await once(c,'message',{signal:AbortSignal.timeout(2000)}))[0])
const wait = async predicate => {
  for (let i=0;i<200 && !predicate();++i) await sleep(5)
  assert.ok(predicate())
}

test('two Polish utterances on one connection, no stale result or logged content', async t=>{
  const {connect,reply,calls,reservations,headers,logs,upstreams}=await rig(t)
  const c=connect()
  assert.deepEqual(await read(c),{type:'ready'})
  assert.deepEqual(headers,['Bearer fixture'])
  assert.deepEqual(calls[0].session,{input_audio_format:'pcm',sample_rate:16000,
    input_audio_transcription:{language:'pl'},turn_detection:null})
  for (const id of ['a','b']) {
    c.send(pcm)
    await wait(()=>calls.at(-1)?.type==='input_audio_buffer.append')
    assert.equal(calls.at(-1).audio,pcm.toString('base64'))
    if (id==='b') reply(transcribe+'text',{item_id:'a',text:'prywatny tekst'})
    reply(transcribe+'text',{item_id:id,text:'Który ',stash:'dzień?'})
    assert.deepEqual(await read(c), {type:'partial',text:'Który dzień?'})
    c.send('commit')
    await wait(()=>calls.at(-1).type==='input_audio_buffer.commit')
    reply('input_audio_buffer.committed',{item_id:id})
    if(id==='b') reply(transcribe+'completed',{item_id:'a',transcript:'spóźniony'})
    reply(transcribe+'completed',{item_id:id,transcript:'Który dzień?'})
    assert.deepEqual(await read(c),{type:'final',text:'Który dzień?'})
  }
  c.close()
  await wait(()=>!upstreams.clients.size)
  assert.deepEqual(reservations,[['phone',10]])
  assert.equal(headers.length,1)
  assert.doesNotMatch(JSON.stringify(logs),/Który|dzień|fixture|demo|prywatny|spóźniony|BwcHBwc/)
})

test('authenticate and constrain endpoint before any upstream connection',async t=>{
  const {connect,reservations,headers}=await rig(t)
  for(const [path,auth] of [['/v3/listen?bad','Bearer demo'],['/v3/listen','Bearer wrong']]){
    const c=connect(path,auth)
    await once(c,'error',{signal:AbortSignal.timeout(2000)})
  }
  assert.equal(reservations.length+headers.length,0)
})

test('fail closed when reserve denies session, without opening upstream',async t=>{
  const {connect,headers}=await rig(t,{reserve:async()=>false})
  const c=connect()
  assert.deepEqual(await read(c),{type:'error'})
  assert.equal(headers.length,0)
})

test('do not pass on malformed frames or overlapping utterances',async t=>{
  const {connect,calls}=await rig(t)
  for (const frames of [[Buffer.alloc(10)],['commit'],['bad'],[pcm,'commit',pcm]]) {
    const c=connect()
    assert.equal((await read(c)).type,'ready')
    frames.forEach(f=>c.send(f))
    assert.deepEqual(await read(c),{type:'error'})
    await once(c,'close',{signal:AbortSignal.timeout(2000)})
  }
  assert.ok(calls.filter(v=>v.type==='input_audio_buffer.append').length <= 1)
})

test('do not trust a provider result from another item or before commit',async t=>{
  const {connect,calls,reply,logs}=await rig(t)
  const c=connect()
  await read(c)
  c.send(pcm)
  c.send('commit')
  await wait(()=>calls.at(-1).type==='input_audio_buffer.commit')
  reply('input_audio_buffer.committed',{item_id:'a'})
  reply(transcribe+'completed',{item_id:'b',transcript:'tajny tekst'})
  assert.deepEqual(await read(c),{type:'error'})
  assert.doesNotMatch(JSON.stringify(logs),/tajny/)
})

test('Scribe sends one commit on actual last audio frame, partial and final across turns',async t=>{
  const {connect,calls,reply,logs,headers}=await rig(t,{apiKey:undefined,scribeKey:'scribe-fixture'})
  const c=connect()
  assert.deepEqual(await read(c),{type:'ready'})
  assert.deepEqual(headers,['scribe-fixture'])
  for(const id of [0,1]) {
    c.send(pcm)
    const last=Buffer.alloc(1280,id)
    c.send(last)
    await wait(()=>calls.length===id*2+1)
    assert.deepEqual(calls.at(-1),{message_type:'input_audio_chunk',sample_rate:16000,
      audio_base_64:pcm.toString('base64'),commit:false})
    reply(undefined,{message_type:'partial_transcript',text:'Pocze'})
    assert.deepEqual(await read(c),{type:'partial',text:'Pocze'})
    c.send('commit')
    await wait(()=>calls.at(-1)?.commit)
    assert.equal(calls.at(-1).audio_base_64,last.toString('base64'))
    if(id) reply(undefined,{message_type:'committed_transcript',segment_index:0,text:'spóźniona'})
    reply(undefined,{message_type:'committed_transcript',segment_index:id,text:'Poczekaj.'})
    assert.deepEqual(await read(c),{type:'final',text:'Poczekaj.'})
  }
  assert.equal(calls.length,4)
  assert.doesNotMatch(JSON.stringify(logs),/Pocze|spóźniona|fixture/)
})

test('Scribe never forwards an error, a spontaneous commit or a turn after STOP',async t=>{
  const {connect,calls,reply,logs,upstreams}=await rig(t,{scribeKey:'scribe-fixture'})
  for(const message_type of ['auth_error','quota_exceeded','committed_transcript']) {
    const c=connect()
    assert.equal((await read(c)).type,'ready')
    c.send(pcm)
    reply(undefined,{message_type,text:'sekret',message:'bad'})
    assert.deepEqual(await read(c),{type:'error'})
    await wait(()=>!upstreams.clients.size)
  }
  const c=connect()
  await read(c)
  c.send(pcm)
  c.close()
  await wait(()=>!upstreams.clients.size)
  assert.equal(calls.length,0)
  assert.doesNotMatch(JSON.stringify(logs),/sekret|bad|fixture/)
})
test('Scribe does not keep an idle upstream beyond reserved wall time', async t=>{
  let count=0
  const {connect,upstreams}=await rig(t,{scribeKey:'fixture',reserve:async()=>++count===1})
  t.mock.timers.enable({apis:['setTimeout']})
  const c=connect()
  assert.equal((await read(c)).type,'ready')
  t.mock.timers.tick(8500)
  await Promise.resolve()
  assert.equal(count,2)
  assert.deepEqual(await read(c),{type:'error'})
  t.mock.timers.reset()
  await wait(()=>!upstreams.clients.size)
})

test('queued speech cannot leave the server after STOP during initial reservation',async t=>{
  const hold=Promise.withResolvers()
  const {connect,headers}=await rig(t,{reserve:()=>hold.promise})
  const c=connect()
  await once(c,'open')
  c.close()
  await once(c,'close')
  hold.resolve(true)
  await new Promise(resolve=>setTimeout(resolve,30))
  assert.equal(headers.length,0)
})
test('Scribe unindexed duplicate during a later commit cannot repeat a command',async t=>{
  const {connect,calls,reply,logs}=await rig(t,{scribeKey:'fixture'})
  const c=connect()
  await read(c)
  for(const [i,text] of ['Podejdź.','Proszę.','  podejdź!  '].entries()){
    c.send(pcm)
    c.send('commit')
    await wait(()=>calls.length===i+1)
    reply(undefined,{message_type:'committed_transcript',text})
    assert.deepEqual(await read(c),i===2?{type:'error'}:{type:'final',text})
  }
  assert.doesNotMatch(JSON.stringify(logs),/podejdź|Proszę/i)
})

test('Scribe requires a fresh matching partial for an unindexed repeated command',async t=>{
  const {connect,calls,reply}=await rig(t,{scribeKey:'fixture'})
  const c=connect()
  await read(c)
  for(const [i,hint] of [null,'Poczekaj','Dzisiaj'].entries()){
    c.send(pcm)
    c.send(pcm)
    await wait(()=>calls.length===i*2+1)
    if(hint){
      reply(undefined,{message_type:'partial_transcript',text:hint})
      assert.equal((await read(c)).type,'partial')
    }
    c.send('commit')
    await wait(()=>calls.length===i*2+2)
    reply(undefined,{message_type:'committed_transcript',text:'Poczekaj.'})
    assert.equal((await read(c)).type,i===2?'error':'final')
  }
})
async function park(t, rigOptions={}) {
  const mock=await rig(t,{scribeKey:'fixture',delaySecond:true,...rigOptions})
  const c=mock.connect()
  const messages=[]
  c.on('message', data=>messages.push(JSON.parse(data)))
  // Advance only our idle/wake deadline, leaving transport and refund timers real.
  const timers = t.mock.method(globalThis, 'setTimeout')
  const fire = ms => {
    const call = timers.mock.calls.findLast(x=>x.arguments[1]===ms)
    assert.ok(call)
    clearTimeout(call.result)
    call.arguments[0]()
  }
  assert.equal((await read(c)).type,'ready')
  c.send(pcm)
  c.send('commit')
  await wait(()=>mock.calls.length===1)
  mock.reply(undefined,{message_type:'committed_transcript',text:'Pierwszy.',segment_index:0})
  assert.equal((await read(c)).type,'final')
  fire(11000)
  await wait(()=>!mock.upstreams.clients.size)
  assert.equal(c.readyState,1)
  assert.equal(mock.headers.length,1)
  return {...mock,c,messages,fire}
}

test('Scribe parks between turns, restores only on real speech and ignores retired socket events',async t=>{
  const {c,calls,headers,reply,upstreamClients,messages}=await park(t)
  c.send(Buffer.alloc(1280,2))
  c.send(pcm)
  c.send('commit')
  await wait(()=>headers.length===2)
  assert.equal(calls.length,1)
  const retired=upstreamClients[0]
  retired.dispatchEvent(new MessageEvent('message',{data:JSON.stringify({message_type:'committed_transcript',text:'Pierwszy.'})}))
  retired.dispatchEvent(new Event('close'))
  reply(undefined,{message_type:'session_started'})
  await wait(()=>calls.length===3)
  assert.equal(calls[1].audio_base_64, Buffer.alloc(1280,2).toString('base64'))
  assert.equal(calls[2].audio_base_64, pcm.toString('base64'))
  assert.equal(calls[1].commit,false)
  assert.equal(calls[2].commit,true)
  reply(undefined,{message_type:'committed_transcript',text:'Drugi.',segment_index:0})
  assert.deepEqual(await read(c),{type:'final',text:'Drugi.'})
  assert.deepEqual(messages.map(x=>x.type),['ready','final','final'])
})

test('STOP during a lazy reopen drops every queued frame',async t=>{
  const {c,headers,upstreams,upstreamClients,calls}=await park(t)
  c.send(pcm)
  c.send('commit')
  await wait(()=>headers.length===2)
  c.close()
  await wait(()=>!upstreams.clients.size)
  upstreamClients[1].dispatchEvent(new MessageEvent('message',{data:'{"message_type":"session_started"}'}))
  assert.equal(calls.length,1)
})

test('lazy reopen cannot hold audio for over two seconds',async t=>{
  const {c,headers,calls,fire}=await park(t)
  c.send(pcm)
  await wait(()=>headers.length===2)
  fire(2000)
  assert.equal((await read(c)).type,'error')
  assert.equal(calls.length,1)
})
