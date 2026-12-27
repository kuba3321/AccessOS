import {test} from 'node:test'
import assert from 'node:assert/strict'
import {once} from 'node:events'
import {createHash,randomBytes} from 'node:crypto'
import {WebSocket as Phone} from 'ws'
import {ledger,memory} from './ledger.mjs'
import {makeServer} from './server.mjs'

const caps={dayTurns:10,monthTurns:12,dayChars:100,monthChars:120,dayAudio:30,monthAudio:40}
const usage={usd:1e-7,input:2,output:1}
const task={id:'a'.repeat(32),seq:0,tools:[]}
const turn={text:'Próba.',history:[],voices:['local']}
const client={'X-Mila-Identity-Client':'90'}
async function fixture(t,{store=memory(),clock,...options}={}) {
  const book=ledger(store,caps,clock)
  const owner=randomBytes(32).toString('base64url')
  const logs=[]
  const fail=()=>{throw Error('unexpected provider')}
  const gateway=makeServer({hash:createHash('sha256').update(owner).digest(),book,
    maxTurns:10,maxSpeechChars:100,voices:['ola'],log:entry=>logs.push(entry),
    plan:fail,speech:fail,turn:fail,...options})
  gateway.listen(0,'127.0.0.1')
  await once(gateway,'listening')
  t.after(()=>{gateway.closeAllConnections();gateway.close()})
  const url='http://127.0.0.1:'+gateway.address().port
  const send=(path,token,data,headers)=>fetch(url+path,{
    method:['/v1/sessions','/v1/voices'].includes(path)?'GET':'POST',
    headers:{...headers,'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},
    body:JSON.stringify(data)})
  const pair=async(dev=false,headers=client)=>{
    const res=await send('/v1/pair',null,{pin:await book.invite(dev)},headers)
    assert.equal(res.status,200)
    const body=await res.json()
    assert.deepEqual(Object.keys(body),['token'])
    return {token:body.token,headers:res.headers}
  }
  return {book,store,owner,send,pair,logs,url}
}

test('90 is opt-in at pairing, independent from 81 and the development-only 82',async t=>{
  const {pair,book}=await fixture(t)
  const headers={'X-Mila-Agent':'70','X-Mila-Memory-Client':'81','X-Mila-Paths-Client':'82'}
  for(const dev of [true,false]){
    const a=await pair(dev,{...headers,...client})
    assert.equal(a.headers.get('x-mila-identity'),'90')
    assert.equal(a.headers.get('x-mila-memory'),'81')
    assert.equal(a.headers.get('x-mila-paths'),dev?'82':null)
    for(const h of [headers,{'X-Mila-Identity-Client':'91'}]){
      assert.equal((await pair(dev,h)).headers.get('x-mila-identity'),null)
    }
    const b=await pair(dev)
    assert.equal(b.headers.get('x-mila-identity'),'90')
    assert.equal(b.headers.get('x-mila-memory'),null)
    assert.equal(await book.reserve(await book.authorize(b.token),'turn',1,task,100,null,turn.text,{memory81:'single'}),false)
  }
})

test('only the current bearer can disconnect itself, once, without touching other slots or accounting',async t=>{
  const {pair,send,book,store,owner,logs}=await fixture(t)
  const phone=(await pair(false,{})).token, dev=(await pair(true)).token
  const who=await book.authorize(phone)
  const other=await book.authorize(dev)
  const ticket=await book.reserve(who,'turn',1,task,300)
  assert.ok(await book.reserveAudio(who,10))
  assert.ok(await book.reserveAudio(other,10))
  assert.ok(await book.reserve('owner','speech',12))
  const before=(await store.read()).value
  for(const [token,data,status] of [[owner,undefined,403],[null,undefined,401],[phone,{},400]]){
    assert.equal((await send('/v1/disconnect',token,data)).status,status)
  }
  const res=await send('/v1/disconnect',phone)
  assert.equal(res.status,204)
  assert.equal(await res.text(),'')
  assert.equal(res.headers.get('cache-control'),'no-store')
  const fresh=ledger(store,caps)
  assert.equal(await fresh.authorize(phone),false)
  assert.equal(await fresh.authorize(dev),other)
  assert.equal(await fresh.reserveAudio(who,1),false)
  assert.equal(await fresh.review(who,ticket,usage,200),false)
  for(const path of ['/v1/disconnect','/v1/voices','/v1/speech','/v2/turn']){
    const stale=await send(path,phone)
    assert.equal(stale.status,401)
    assert.equal(await stale.text(),'')
  }
  const after=(await store.read()).value
  for(const k of ['day','month','turn','speech'])assert.deepEqual(after[k],before[k])
  assert.equal(await fresh.finish(ticket,{...usage,continueControl:true}),false)
  const {day}= (await store.read()).value
  assert.deepEqual([day.nanoUsd,day.heldNano,day.missing,day.audioSeconds],[100,0,1,20])
  assert.equal((await send('/v1/disconnect',dev)).status,204)
  assert.equal(await fresh.authorize(dev),false)
  assert.equal((await send('/v1/voices',owner)).status,200)
  for(const value of [phone,dev,other,who,owner])assert.ok(!JSON.stringify(logs).includes(value))
})

test('only owner can revoke a selected live generation, stale approval cannot revoke a replacement',async t=>{
  const {pair,send,owner,book}=await fixture(t)
  const a=(await pair()).token, dev=(await pair(true)).token
  const current=async()=> {
    const res=await send('/v1/sessions',owner)
    assert.equal(res.status,200)
    return res.json()
  }
  const first=await current()
  assert.deepEqual(Object.keys(first).sort(),['development','paired'])
  assert.match(first.paired,/^[a-f0-9]{64}$/)
  assert.notEqual(first.paired,await book.authorize(a))
  const revoke={profile:'paired',generation:first.paired}
  for(const key of [a,dev]){
    assert.equal((await send('/v1/sessions',key)).status,403)
    assert.equal((await send('/v1/revoke',key,revoke)).status,403)
  }
  const next=(await pair()).token
  assert.equal((await send('/v1/revoke',owner,revoke)).status,409)
  assert.equal((await send('/v1/revoke',owner,{profile:'paired'})).status,400)
  assert.ok(await book.authorize(next))
  assert.equal((await send('/v1/revoke',owner,{profile:'development',generation:first.development})).status,204)
  assert.equal(await book.authorize(dev),false)
  assert.equal((await current()).development,null)
  assert.ok(await book.authorize(next))
})

test('CAS conflict at disconnect cannot erase a newly exchanged credential',async t=>{
  const base=memory(), other=ledger(base,caps)
  let race, replacement
  const store={...base,write:async(v,g)=>{
    if(race){replacement=await other.exchange(race);race=null}
    return base.write(v,g)
  }}
  const {pair,send}=await fixture(t,{store})
  const phone=(await pair()).token
  race=await other.invite()
  assert.equal((await send('/v1/disconnect',phone)).status,401)
  assert.ok(await other.authorize(replacement))
})

test('lost CAS response is not an acknowledgement, a replay cannot erase a new phone',async t=>{
  const base=memory()
  let lose=false
  const store={...base,write:async(v,g)=>{
    const ok=await base.write(v,g)
    if(lose && ok)throw Error('unknown outcome')
    return ok
  }}
  const {pair,send,book}=await fixture(t,{store})
  const phone=(await pair()).token
  lose=true
  assert.equal((await send('/v1/disconnect',phone)).status,503)
  lose=false
  assert.equal(await book.authorize(phone),false)
  const replacement=(await pair()).token
  assert.equal((await send('/v1/disconnect',phone)).status,401)
  assert.ok(await book.authorize(replacement))
})

test('revocation removes continuation and voice authority but keeps a pending debit for late usage',async t=>{
  const {pair,send,book,store}=await fixture(t)
  const dev=(await pair(true)).token, id=await book.authorize(dev)
  const initial=await book.reserve(id,'turn',1,{...task,tools:['app_clock','control61']},200,null,'cel')
  assert.ok(await book.finish(initial,{...usage,continueControl:true},{app:'clock'}))
  const command=await book.reserve(id,'turn',1,{...task,seq:1,tools:['voice61']},300,{interrupt:true},'cmd')
  assert.ok(command)
  assert.equal((await send('/v1/disconnect',dev)).status,204)
  const record=(await store.read()).value.work[initial.taskKey]
  assert.ok(!record.ready && !record.voiceActive && !record.next && !record.scope)
  const replacement=await book.authorize((await pair(true)).token)
  for(const who of [id,replacement]){
    assert.equal(await book.reserve(who,'turn',1,{...task,seq:1,tools:['app_clock']},200,{app:'clock'},'cel'),false)
  }
  assert.equal(await book.finish(command,usage),false)
  const {day}= (await store.read()).value
  assert.deepEqual([day.nanoUsd,day.heldNano,day.missing],[200,0,0])
})

test('revocation after a reservation but before dispatch never reaches a provider',async t=>{
  const base=memory(), other=ledger(base,caps)
  let target, calls=0
  const store={...base,write:async(v,g)=>{
    const ok=await base.write(v,g)
    if(ok && target){
      const retire=target
      target=null
      await other.disconnect(retire)
    }
    return ok
  }}
  const {pair,send,book}=await fixture(t,{store,plan:async function*(){
    calls++
    yield {type:'refuse'}
  }})
  const {token}=await pair()
  target=await book.authorize(token)
  const res=await send('/v2/turn',token,turn)
  assert.equal(calls,0)
  assert.equal(res.status,401)
  const {day}=(await store.read()).value
  assert.deepEqual([day.turns,day.missing],[1,1])
})

test('replacing one pairing aborts only its outstanding request, even with no provider result',async t=>{
  const plan=Promise.withResolvers(), voice=Promise.withResolvers(), release=Promise.withResolvers()
  const {pair,send}=await fixture(t,{
    plan:async function*({signal}){plan.resolve(signal);await release.promise;yield {type:'refuse'}},
    speech:async function*({signal,onUsage}){
      voice.resolve(signal)
      await release.promise
      onUsage({characters:3})
      yield Buffer.of(1,2)
    }
  })
  const phone=(await pair()).token, dev=(await pair(true)).token
  const first=send('/v2/turn',phone,turn)
  const other=send('/v1/speech',dev,{voice:'ola',text:'Tak'})
  const [a,b]=await Promise.all([plan.promise,voice.promise])
  await pair()
  const closed=a.aborted, live=!b.aborted
  release.resolve()
  const results=await Promise.all([first,other])
  assert.ok(closed && live)
  assert.deepEqual(results.map(r=>r.status),[401,200])
})

test('a remote revocation during generation drops the result, even after settlement',async t=>{
  for(const taskMode of [false,true]){
    const store=memory(), other=ledger(store,caps)
    let target
    const {book,pair,send}=await fixture(t,{store,plan:async function*({onUsage}){
      onUsage(usage)
      if(!taskMode)await other.disconnect(target)
      yield {type:'say',text:'Odrzuć.'}
    }})
    if(taskMode){
      const finish=book.finish
      book.finish=async(...args)=>{
        const ok=await finish(...args)
        await other.disconnect(target)
        return ok
      }
    }
    const {token}=await pair()
    target=await book.authorize(token)
    const result=await send('/v2/turn',token,taskMode?{...turn,task}:turn)
    assert.equal(result.status,401)
    assert.equal(await result.text(),'')
  }
})

test('a withdrawn or expired development profile cannot receive the next PCM block',async t=>{
  for(const reason of ['owner','expiry','unavailable']){
    let now=Date.now(), failRead=false
    const base=memory()
    const store={...base,read:async()=>{
      if(failRead)throw Error('offline')
      return base.read()
    }}
    const next=Promise.withResolvers()
    let active
    const {pair,send,owner,book}=await fixture(t,{clock:()=>now,store,speech:async function*({signal,onUsage}){
      active=signal
      onUsage({characters:3})
      yield Buffer.of(1,2)
      await next.promise
      yield Buffer.of(3,4)
    }})
    const {token}=await pair(true)
    const res=await send('/v1/speech',token,{voice:'ola',text:'Tak'})
    const reader=res.body.getReader()
    assert.deepEqual([...(await reader.read()).value],[1,2])
    if(reason==='owner')await send('/v1/revoke',owner,{profile:'development',generation:(await book.sessions()).development})
    else if(reason==='expiry')now+=3600001
    else failRead=true
    next.resolve()
    await assert.rejects(reader.read())
    assert.ok(active.aborted)
  }
})

async function recognition(t,options={}) {
  const calls=[], opened=Promise.withResolvers(), committed=Promise.withResolvers()
  // Only the phone side uses a real loopback socket. No outgoing transport.
  class FakeSocket extends EventTarget {
    readyState=1
    bufferedAmount=0
    constructor(){
      super()
      opened.resolve(this)
      queueMicrotask(()=>this.reply({message_type:'session_started'}))
    }
    reply(value){this.dispatchEvent(new MessageEvent('message',{data:JSON.stringify(value)}))}
    send(raw){calls.push(JSON.parse(raw));if(calls.at(-1).commit)committed.resolve()}
    close(){this.readyState=3}
  }
  const base=await fixture(t,{...options,scribeKey:'fixture',connectAsr:()=>new FakeSocket()})
  const {token}=await base.pair(true)
  const phone=new Phone(base.url.replace('http:','ws:')+'/v3/listen',{headers:{authorization:'Bearer '+token}})
  t.after(()=>phone.terminate())
  const read=async()=>JSON.parse((await once(phone,'message',{signal:AbortSignal.timeout(2500)}))[0])
  assert.deepEqual(await read(),{type:'ready'})
  return {...base,token,phone,read,upstream:await opened.promise,calls,committed:committed.promise}
}

test('self-disconnect immediately closes idle Scribe with the reserved time charged',async t=>{
  const {phone,send,read,token,upstream,store}=await recognition(t)
  const closed=once(phone,'close',{signal:AbortSignal.timeout(2500)})
  const message=read()
  await send('/v1/disconnect',token)
  assert.equal(upstream.readyState,3)
  assert.deepEqual(await message,{type:'error'})
  assert.equal((await closed)[0],1008)
  assert.equal((await store.read()).value.day.audioSeconds,10)
})

test('remote revocation blocks queued PCM and commit, including the last buffered Scribe frame',async t=>{
  const {token,phone,read,book,store,calls,upstream}=await recognition(t)
  const other=ledger(store,caps)
  assert.ok(await other.disconnect(await book.authorize(token)))
  const result=read()
  phone.send(Buffer.alloc(1280,1))
  phone.send(Buffer.alloc(1280,2))
  phone.send('commit')
  assert.deepEqual(await result,{type:'error'})
  assert.equal(calls.length,0)
  assert.equal(upstream.readyState,3)
})

test('Scribe respects frame order and never sends a late transcript after another process revoked the phone',async t=>{
  const {token,phone,read,book,store,calls,upstream,committed,logs}=await recognition(t)
  phone.send(Buffer.alloc(1280,1))
  phone.send(Buffer.alloc(1280,2))
  phone.send('commit')
  await committed
  assert.deepEqual(calls.map(c=>[c.commit,Buffer.from(c.audio_base_64,'base64')[0]]),[[false,1],[true,2]])
  const other=ledger(store,caps)
  assert.ok(await other.disconnect(await book.authorize(token)))
  const result=read()
  upstream.reply({message_type:'committed_transcript',text:'Spóźniony wynik',segment_index:0})
  assert.deepEqual(await result,{type:'error'})
  assert.equal(upstream.readyState,3)
  assert.ok(!JSON.stringify(logs).includes('Spóźniony'))
})

test('a late final authorization read cannot extend an already settled task',async t=>{
  let now=Date.now(), settled=false
  const base=memory()
  const store={...base,read:async()=>{
    if(settled)now+=160000
    return base.read()
  }}
  const {book,pair,send}=await fixture(t,{clock:()=>now,store,plan:async function*({onUsage}){
    onUsage(usage)
    yield {type:'refuse'}
  }})
  const finish=book.finish
  book.finish=async(...args)=>{
    const ok=await finish(...args)
    settled=true
    return ok
  }
  const {token}=await pair()
  const result=await send('/v2/turn',token,{...turn,task})
  assert.equal(result.status,503)
  assert.equal(await result.text(),'')
})

test('idle recognition eventually sees revocation by a different process, before renewal',async t=>{
  const {token,book,store,read,upstream}=await recognition(t)
  const result=read()
  await ledger(store,caps).disconnect(await book.authorize(token))
  assert.deepEqual(await result,{type:'error'})
  assert.equal(upstream.readyState,3)
  assert.equal((await store.read()).value.day.audioSeconds,10)
})
