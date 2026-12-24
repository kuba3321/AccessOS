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
