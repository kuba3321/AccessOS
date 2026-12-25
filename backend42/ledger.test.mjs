import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ledger, memory} from './ledger.mjs'
const now=Date.parse('2026-04-04T20:45:00Z')
const caps={dayTurns:2, monthTurns:3, dayChars:30, monthChars:50}
test('durable joint quotas survive restart, daily and monthly boundaries, conflicting reservations', async()=>{
 let t=now
 const store=memory(), fresh=()=>ledger(store,caps,()=>t)
 const results=await Promise.all([1,2,3].map(()=>fresh().reserve('owner','turn',0)))
 assert.equal(results.filter(Boolean).length,2)
 await fresh().finish(results.find(Boolean),{input:33,output:4,usd:0.00001})
 assert.equal(await fresh().reserve('owner','turn',0),false)
 assert.ok(await fresh().reserve('owner','speech',30))
 assert.equal(await fresh().reserve('owner','speech',1),false)
 t+=86400000
 assert.ok(await fresh().reserve('owner','turn',0))
 assert.equal(await fresh().reserve('owner','turn',0),false)
 assert.equal(await fresh().reserve('owner','speech',21),false)
 let s=await store.read()
 assert.equal(s.value.month.input,33)
 assert.equal(s.value.month.output,4)
 t+=31*86400000
 assert.ok(await fresh().reserve('owner','turn',0))
})
test('pairing is one-use, expires, rejects guessing and revokes previous phone',async()=>{
 let t=now
 const a=ledger(memory(),caps,()=>t)
 const p=await a.invite()
 const two=await Promise.all([a.exchange(p),a.exchange(p)])
 const key=two.find(Boolean)
 assert.equal(two.filter(Boolean).length,1)
 assert.equal(key.length,43)
 assert.ok(await a.authorize(key))
 const b=await a.invite()
 t+=301000
 assert.equal(await a.exchange(b),false)
 const c=await a.invite()
 for(let n=0;n<5;n++)assert.equal(await a.exchange(c==='00000000'?'11111111':'00000000'),false)
 assert.equal(await a.exchange(c),false)
 assert.ok(await a.exchange(await a.invite()))
 assert.equal(await a.authorize(key),false)
})
test('phone and owner share one quota, no raw pairing code or bearer stored',async()=>{
 const store=memory(), a=ledger(store,caps,()=>now), code=await a.invite(), key=await a.exchange(code)
 const phone=await a.authorize(key)
 const booked=await a.reserve(phone,'speech',25)
 await a.finish(booked,{reportedChars:12})
 assert.equal(await a.finish(booked,{reportedChars:12}),false)
 assert.equal(await a.reserve('owner','speech',6),false)
 const s=await store.read()
 assert.equal(s.value.day.credits,12)
 assert.ok(!JSON.stringify(s).includes(key)&&!JSON.stringify(s).includes(code))
})
test('a clock moving backwards cannot reopen yesterday or the previous month',async()=>{
 const store=memory()
 let t=Date.parse('2026-03-31T22:00:01Z')
 const a=ledger(store,{...caps,dayTurns:1,monthTurns:1},()=>t)
 assert.ok(await a.reserve('owner','turn',0))
 t-=2000
 assert.equal(await a.reserve('owner','turn',0),false)
 t+=2000
 assert.equal(await a.reserve('owner','turn',0),false)
})
test('ASR reservations are durable, separate from turns and bounded across devices',async()=>{
 const store=memory()
 const fresh=()=>ledger(store,{...caps,dayAudio:20,monthAudio:25},()=>now)
 const phone=await fresh().exchange(await fresh().invite())
 const device=await fresh().authorize(phone)
 assert.ok(await fresh().reserveAudio(device,10))
 assert.ok(await fresh().reserveAudio('owner',10))
 assert.equal(await fresh().reserveAudio('owner',10),false)
 assert.equal(await fresh().reserveAudio('owner',-1),false)
 assert.equal((await store.read()).value.day.turns,0)
 assert.equal((await store.read()).value.day.audioSeconds,20)
 assert.equal(await ledger(store,caps,()=>now).reserveAudio('owner',10),false)
})

test('control: atomic task, budget, no replay, stale step or reset after restart',async()=>{
 const db=memory(), fresh=()=>ledger(db,{...caps,dayTurns:30,monthTurns:50,taskSteps:1,taskNano:12000000},()=>now)
 const reserve=seq=>fresh().reserve('owner','turn',1,{id:'b'.repeat(32),seq},5000000)
 assert.equal(await reserve(1),false)
 const a=await reserve(0)
 assert.ok(a)
 assert.equal(await reserve(0),false)
 assert.equal(await reserve(1),false)
 await fresh().finish(a,{usd:0.0002,input:20,output:4,continueControl:true})
 assert.ok(await reserve(1))
 assert.equal(await reserve(1),false)
 assert.equal(await reserve(2),false)
 const {value}=await db.read()
 assert.equal(value.day.tasks,1)
 assert.equal(value.day.screenCalls,1)
 assert.equal(value.day.turns,2)
})
test('cost envelope is reserved before dispatch and missing usage is never refunded',async()=>{
 const a=ledger(memory(),{...caps,monthNano:5000000},()=>now)
 assert.ok(await a.reserve('owner','turn',1,null,4000000))
 assert.equal(await a.reserve('owner','turn',1,null,4000000),false)
})

test('ephemeral development pairing never revokes production, expires even mid-task and is accounted separately',async()=>{
 let t=now
 const store=memory(), a=ledger(store,{...caps,dayAudio:90,monthAudio:120},()=>t)
 const phone=await a.exchange(await a.invite())
 const probe=await a.exchange(await a.invite(true))
 const dev=await a.authorize(probe)
 assert.ok(dev && await a.authorize(phone))
 assert.ok(await a.reserveAudio(dev,5))
 assert.ok(await a.reserve(dev,'turn',1))
 assert.equal((await store.read()).value.day.development.audioSeconds,5)
 assert.equal((await store.read()).value.day.development.turns,1)
 t+=3600001
 assert.equal(await a.authorize(probe),false)
 assert.equal(await a.reserveAudio(dev,1),false)
 assert.ok(await a.authorize(phone))
})
test('voice ceiling combines speech and ASR regardless of the larger technical profile',async()=>{
 const a=ledger(memory(),{...caps,dayAudio:900,monthAudio:3600,voiceNano:100000},()=>now)
 assert.ok(await a.reserve('owner','speech',1))
 assert.equal(await a.reserveAudio('owner',1),false)
})

test('mobile binds the first grants, app, photo request and goal across calls',async()=>{
 const store=memory(), a=ledger(store,{...caps,dayTurns:40,monthTurns:50,taskSteps:18},()=>now)
 const probe=await a.exchange(await a.invite(true)),device=await a.authorize(probe)
 const task={id:'a'.repeat(32),tools:['app_clock'],seq:0}
 const request=(seq,app,image='',tools=task.tools,goal='one')=>a.reserve(device,'turn',1,{...task,seq,tools},10,app?{app,image}:undefined,goal)
 const finish=(t,app,photo=false)=>a.finish(t,{usd:.0001,input:30,output:12,continueControl:true}, {app,photo})
 const start=await request(0)
 await finish(start,'clock')
 assert.equal(await request(1,'clock','extra'),false)
 assert.equal(await request(1,'clock','',['app_clock','app_music']),false)
 assert.equal(await request(1,'music'),false)
 assert.equal(await request(1,'clock','',task.tools,'two'),false)
 await finish(await request(1,'clock'),'clock',true)
 assert.equal(await request(2,'clock'),false)
 assert.ok(await request(2,'clock','jpeg'))
})
