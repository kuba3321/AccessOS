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
  function connect(path='/v3/listen',authorization='Bearer demo',features,extraHeaders={}) {
    const client = new Client('ws://127.0.0.1:'+server.address().port+path,{headers:{...extraHeaders,authorization,
      ...(features===undefined?{}:{'X-Mila-Features-Client':features})}})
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

test('only an upgraded Scribe client receives a full 2000-character turn',async t=>{
  const {connect,calls,reply,logs,upstreams}=await rig(t,{scribeKey:'fixture'})
  const text='ą'.repeat(2000)
  const legacy=connect()
  assert.deepEqual(await read(legacy),{type:'ready'})
  legacy.send(pcm)
  legacy.send('commit')
  await wait(()=>calls.length===1)
  reply(undefined,{message_type:'committed_transcript',text})
  assert.deepEqual(await read(legacy),{type:'error'})
  await wait(()=>!upstreams.clients.size)
  const extended=connect('/v3/listen','Bearer demo','101')
  assert.deepEqual(await read(extended),{type:'ready',maxChars:2000})
  extended.send(pcm)
  extended.send(pcm)
  await wait(()=>calls.length===2)
  reply(undefined,{message_type:'partial_transcript',text})
  assert.deepEqual(await read(extended),{type:'partial',text})
  extended.send('commit')
  await wait(()=>calls.length===3)
  reply(undefined,{message_type:'committed_transcript',text})
  assert.deepEqual(await read(extended),{type:'final',text})
  assert.ok(!JSON.stringify(logs).includes(text))
  extended.send(pcm)
  extended.send('commit')
  await wait(()=>calls.length===4)
  reply(undefined,{message_type:'committed_transcript',text:text+'x'})
  assert.deepEqual(await read(extended),{type:'error'})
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

async function navigation(t,options={}) {
  const mock=await rig(t,{scribeKey:'fixture',watch:()=>({check:async()=>true,release(){}}),...options})
  const c=mock.connect('/v3/listen','Bearer demo','101',{'X-AccessOS-Listen':'181','X-Mila-Owner':'106'})
  assert.deepEqual(await read(c),{type:'ready',maxChars:2000})
  return {...mock,c}
}

test('navigation 181 waits for PCM and a paid block before forwarding the first turn once in order',async t=>{
  const bookings=[]
  let hold
  const {c,calls,reply,upstreamClients}=await navigation(t,{reserve:async(...args)=>{
    bookings.push(args)
    return hold?.promise ?? true
  }})
  assert.deepEqual(bookings,[])
  assert.equal(upstreamClients.length,0)
  hold=Promise.withResolvers()
  c.send(pcm)
  await wait(()=>bookings.length>0)
  const last=Buffer.alloc(1280,2)
  c.send(last)
  c.send('commit')
  c.ping()
  await once(c,'pong',{signal:AbortSignal.timeout(1000)})
  assert.deepEqual(bookings,[['phone',10,{owner106:true}]])
  assert.equal(upstreamClients.length,0)
  hold.resolve(true)
  await wait(()=>calls.at(-1)?.commit)
  reply(undefined,{message_type:'committed_transcript',text:'Dalej.'})
  assert.deepEqual(await read(c),{type:'final',text:'Dalej.'})
  assert.equal(upstreamClients.length,1)
  assert.deepEqual(calls,[
    {message_type:'input_audio_chunk',sample_rate:16000,audio_base_64:pcm.toString('base64'),commit:false},
    {message_type:'input_audio_chunk',sample_rate:16000,audio_base_64:last.toString('base64'),commit:true}
  ])
})

test('navigation 181 stays free while idle and releases the watch on STOP before speech',async t=>{
  const timers=t.mock.method(globalThis,'setTimeout')
  let released=false
  const {c,reservations,upstreamClients}=await navigation(t,{watch:()=>({
    check:async()=>true,release(){released=true}
  })})
  assert.ok(!timers.mock.calls.some(x=>x.arguments[1]===11000),'no provider idle timer before audio')
  c.ping()
  await once(c,'pong',{signal:AbortSignal.timeout(1000)})
  c.close()
  await once(c,'close',{signal:AbortSignal.timeout(1000)})
  await wait(()=>released)
  assert.deepEqual(reservations,[])
  assert.equal(upstreamClients.length,0)
})

test('navigation 181 parks before a new debit, then books a fresh block only on resumed speech',async t=>{
  const timers=t.mock.method(globalThis,'setTimeout')
  const cleared=t.mock.method(globalThis,'clearTimeout')
  const {c,calls,reply,reservations,headers,upstreams,logs}=await navigation(t)
  async function turn(text) {
    const n=calls.length
    c.send(pcm)
    c.send('commit')
    await wait(()=>calls.length===n+1)
    reply(undefined,{message_type:'committed_transcript',text})
    assert.deepEqual(await read(c),{type:'final',text})
  }
  await turn('Powtórz.')
  // The transcription deadline is also 8 seconds, but it was cancelled by final.
  const renewal=timers.mock.calls.findLast(x=>x.arguments[1]>=6000 && x.arguments[1]<=8000 &&
    !cleared.mock.calls.some(y=>y.arguments[0]===x.result))
  assert.ok(renewal)
  clearTimeout(renewal.result)
  renewal.arguments[0]()
  await wait(()=>!upstreams.clients.size)
  assert.equal(c.readyState,1)
  assert.equal(reservations.length,1)
  // Same real utterance on a different socket without a segment index.
  await turn('Powtórz.')
  assert.equal(headers.length,2)
  assert.deepEqual(reservations,Array.from({length:2},()=>['phone',10,{owner106:true}]))
  c.close()
  await wait(()=>logs.some(x=>x.outcome==='closed'))
})

test('navigation 181 rejects a late provider handshake even before a delayed timer can run',async t=>{
  let at=1000,checks=0
  t.mock.method(performance,'now',()=>at)
  const {c,calls,logs}=await navigation(t,{watch:()=>({
    async check(){ if(++checks===4)at+=2001; return true },release(){}
  })})
  c.send(pcm)
  c.send('commit')
  await wait(()=>logs.some(x=>x.outcome==='reopenTimeout') || calls.length>0)
  assert.equal(calls.length,0)
})

test('navigation 181 keeps the phone clock across a five second local privacy inspection',async t=>{
  const {c,calls,reply,reservations,logs}=await navigation(t)
  let clock=performance.now()+5000
  t.mock.method(performance,'now',()=>clock)
  // Replay CloudPace178's worst permitted catch-up, without real sleeps or PCM.
  for(let i=1;i<=210;i++){
    if(i>6)clock+=i<=46 ? 50 : 20
    c.send(Buffer.alloc(1280,i))
    if(i===6 || i%20===0)await wait(()=>calls.length>=i-1 || c.readyState!==1)
    assert.equal(c.readyState,1,'unexpected stop after frame '+i)
  }
  c.send('commit')
  await wait(()=>calls.length===210)
  assert.equal(calls.filter(x=>x.commit).length,1)
  reply(undefined,{message_type:'committed_transcript',text:'Dalej.',segment_index:0})
  assert.deepEqual(await read(c),{type:'final',text:'Dalej.'})
  assert.deepEqual(reservations,[['phone',10,{owner106:true}]])
  c.close()
  await wait(()=>logs.some(x=>x.outcome==='closed'))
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

test('Scribe catches up five seconds after preflight without a second storage wait for the same queued frames',async t=>{
  const first=Promise.withResolvers(),later=Promise.withResolvers()
  let gate,checks=0
  const {c,calls,headers,reply,reservations}=await park(t,{watch:()=>({
    check:async()=>gate?(++checks===1?first.promise:later.promise):true,
    release(){}
  })})
  const now=performance.now.bind(performance)
  t.mock.method(performance,'now',()=>now()+5000)
  const send=(start,end)=>{
    for(let i=start;i<=end;i++)c.send(Buffer.alloc(1280,i))
  }
  const received=async()=>{
    c.ping()
    await once(c,'pong',{signal:AbortSignal.timeout(1000)})
  }
  // Six pre-roll frames and at most 40 more while the provider reopens.
  send(1,46)
  await received()
  await wait(()=>headers.length===2)
  gate=true
  reply(undefined,{message_type:'session_started'})
  await wait(()=>checks===1)
  send(47,50)
  await received()
  assert.equal(calls.length,1) // previous turn only
  first.resolve(true)
  await wait(()=>checks===2)
  await wait(()=>calls.length===46) // Scribe retains frame 46 for a possible commit.
  assert.equal(calls.at(-1).commit,false)
  later.resolve(true)
  await wait(()=>calls.length===50)
  for(let start=51;start<=125;start+=20){
    const end=Math.min(start+19,125)
    send(start,end)
    if(end<125)await wait(()=>calls.length===end)
  }
  c.send('commit')
  await wait(()=>calls.length===126)
  for(const [index,frame] of calls.slice(1).entries()){
    assert.ok(Buffer.from(frame.audio_base_64,'base64').equals(Buffer.alloc(1280,index+1)))
    assert.equal(frame.commit,index===124)
  }
  reply(undefined,{message_type:'committed_transcript',text:'Gotowe.',segment_index:0})
  assert.deepEqual(await read(c),{type:'final',text:'Gotowe.'})
  assert.deepEqual(reservations,[['phone',10]])
})

test('a late VAD commit cannot flush the held frame after revocation during Scribe reopen',async t=>{
  const pending=Promise.withResolvers()
  let waiting=false,revoke,checks=0
  const {c,calls,headers,reply}=await park(t,{watch:(_,stop)=>{
    revoke=stop
    return {check:async()=>!waiting || ++checks===1 || pending.promise,release(){}}
  }})
  c.send(pcm)
  c.send(pcm)
  c.send('commit')
  c.ping()
  await once(c,'pong',{signal:AbortSignal.timeout(1000)})
  await wait(()=>headers.length===2)
  waiting=true
  reply(undefined,{message_type:'session_started'})
  await wait(()=>checks===2 && calls.length===2)
  revoke()
  pending.resolve(true)
  assert.deepEqual(await read(c),{type:'error'})
  assert.equal(calls.length,2)
  assert.equal(calls.at(-1).commit,false)
})

test('Scribe refuses an unpaced burst over 50 frames during reopen',async t=>{
  const {c,calls,headers}=await park(t)
  c.send(pcm)
  await wait(()=>headers.length===2)
  for(let i=0;i<50;i++)c.send(pcm)
  assert.deepEqual(await read(c),{type:'error'})
  assert.equal(calls.length,1)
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

test('revocation cuts the upstream transport without flushing queued speech',async t=>{
 let revoke,terminated=0
 const {connect,upstreamClients}=await rig(t,{scribeKey:'demo',watch:(_,fn)=>{
   revoke=fn
   return {check:async()=>true,release(){}}
 }})
 const c=connect()
 assert.equal((await read(c)).type,'ready')
 const up=upstreamClients[0]
 up.terminate=()=>{terminated++;up.close()}
 revoke(401)
 assert.equal(terminated,1)
})
