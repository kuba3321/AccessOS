import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ledger,memory} from './ledger.mjs'
import {route70,decide70} from './runtime70.mjs'

const caps={dayTurns:40,monthTurns:50,dayChars:30,monthChars:50,monthNano:20000}
const task={id:'a'.repeat(32),seq:0,tools:['agenda','notifications']}
const goal='Fikcyjny cel'
const usage={usd:1e-7,input:3,output:1}
const more={...usage,continueControl:true}
const direct={advanced:true}
const flow={continuation:'flow',proof:'{"nodes":[],"outputs":["synthetic"]}'}
const ask={continuation:'ask',proof:'Fikcyjne pytanie?'}

function fixture(settings={}) {
  const store=memory()
  let time=Date.parse('2026-03-31T21:59:59Z')
  const fresh=()=>ledger(store,{...caps,...settings},()=>time)
  const reserve=(seq,options,screen,text=goal,tools=task.tools,device='owner')=>
    fresh().reserve(device,'turn',1,{...task,seq,tools},600,screen,text,options)
  return {fresh,reserve,advance:ms=>{time+=ms},state:async()=>(await store.read()).value}
}

test('one task shares its Advanced cap across direct calls, reviews, restart and month rollover',async()=>{
  const {fresh,reserve,advance,state}=fixture()
  const first=await reserve(0)
  const review=await fresh().review('owner',first,usage,600)
  assert.ok(review)
  assert.ok(await fresh().finish(review,more))
  advance(2000)
  const second=await reserve(1,direct)
  assert.ok(second)
  assert.equal(await fresh().review('owner',second,usage,600),false)
  assert.ok(await fresh().finish(second,more))
  assert.equal(await reserve(2,direct),false)
  const fast=await reserve(2,{advanced:false})
  assert.ok(fast)
  assert.equal(await fresh().review('owner',fast,usage,600),false)
  assert.ok(await fresh().finish(fast,usage))
  const {day,month}=await state()
  for (const row of [day,month,day.owner,month.owner]) {
    assert.deepEqual([row.advancedCalls,row.turns,row.nanoUsd,row.heldNano],[1,2,200,0])
  }
})

test('a direct debit prevents a review on the next step without consuming its Fast reservation',async()=>{
  const {fresh,reserve,state}=fixture({taskAdvanced:1})
  assert.ok(await fresh().finish(await reserve(0,direct),more))
  const fast=await reserve(1)
  assert.equal(await fresh().review('owner',fast,usage,600),false)
  const {day}=await state()
  assert.deepEqual([day.advancedCalls,day.turns,day.missing,day.heldNano],[1,2,1,600])
  assert.ok(await fresh().finish(fast,usage))
})

test('zero disables both paths, unbounded and fractional caps fail configuration',async()=>{
  for (const taskAdvanced of [-1,1.5,25,NaN]) assert.throws(()=>fixture({taskAdvanced}).fresh())
  const {fresh,reserve}=fixture({taskAdvanced:0})
  assert.equal(await reserve(0,direct),false)
  const fast=await reserve(0)
  assert.ok(fast)
  assert.equal(await fresh().review('owner',fast,usage,600),false)
})

test('continuations without app grants cannot turn into a screen, change kind, tools or goal, or replay',async()=>{
  const {fresh,reserve,state}=fixture()
  assert.equal(await reserve(0,ask),false)
  assert.ok(await fresh().finish(await reserve(0),more,ask))
  assert.equal(await reserve(1),false)
  assert.equal(await reserve(1,ask,{}),false)
  assert.equal(await reserve(1,flow),false)
  assert.equal(await reserve(1,{continuation:'ask'}),false)
  assert.equal(await reserve(1,{...ask,proof:'Inne pytanie?'}),false)
  assert.equal(await reserve(1,{...flow,proof:ask.proof}),false)
  assert.ok(!JSON.stringify(await state()).includes(ask.proof))
  assert.equal(await reserve(1,ask,undefined,'Inny cel'),false)
  assert.equal(await reserve(1,ask,undefined,goal,['agenda']),false)
  assert.equal(await reserve(1,ask,undefined,goal,[...task.tools].reverse()),false)
  assert.equal(await reserve(2,ask),false)
  const winners=(await Promise.all([reserve(1,ask),reserve(1,ask)])).filter(Boolean)
  assert.equal(winners.length,1)
  assert.equal(await fresh().review('owner',winners[0],usage,600),false)
  assert.ok(await fresh().finish(winners[0],more,flow))
  assert.ok(!JSON.stringify(await state()).includes('synthetic'))
  assert.equal(await reserve(1,ask),false)
  assert.equal(await reserve(2,ask),false)
  assert.ok(await fresh().finish(await reserve(2,{...flow,...direct}),usage))
  assert.equal(await reserve(3,flow),false)
  const snapshot=await state()
  const {day}=snapshot
  assert.deepEqual([day.tasks,day.turns,day.continuationCalls,day.screenCalls,day.advancedCalls],[1,3,2,undefined,1])
  assert.ok(!JSON.stringify(snapshot).includes(goal))
  assert.ok(!JSON.stringify(snapshot).includes('agenda'))
})

test('continuation with app grants keeps the original tool list and cannot grant a screen',async()=>{
  const {fresh,reserve}=fixture()
  const device=await fresh().authorize(await fresh().exchange(await fresh().invite(true)))
  const tools=['app_clock','control61','agenda']
  const step=(seq,options,screen,list=tools)=>reserve(seq,options,screen,goal,list,device)
  const app={app:'clock'}
  assert.ok(await fresh().finish(await step(0),more,flow))
  assert.equal(await step(1,undefined,app,['app_clock']),false)
  assert.equal(await step(1,flow,undefined,['app_clock']),false)
  assert.equal(await step(1,flow,undefined,[...tools,'notifications']),false)
  const next=await step(1,flow)
  assert.ok(next)
  assert.equal(await fresh().finish(next,more,app),false)
  assert.equal(await step(2,flow),false)
  assert.equal(await step(2,undefined,app,['app_clock']),false)
})

test('ordinary control cannot become a continuation, including on an expired task',async()=>{
  const {fresh,reserve}=fixture()
  assert.ok(await fresh().finish(await reserve(0),more))
  assert.equal(await reserve(1,ask),false)
  const expired=fixture({taskMs:10000})
  assert.ok(await expired.fresh().finish(await expired.reserve(0),more,flow))
  expired.advance(10000)
  assert.equal(await expired.reserve(1,flow),false)
})

test('malformed or repeated bindings cannot authorize a further turn',async()=>{
  for (const binding of [{...ask,proof:''},{...flow,proof:'a'.repeat(1025)},{...ask,app:'clock'}]) {
    const {fresh,reserve}=fixture()
    assert.equal(await fresh().finish(await reserve(0),more,binding),false)
    assert.equal(await reserve(1,binding),false)
  }
  const {fresh,reserve}=fixture()
  assert.ok(await fresh().finish(await reserve(0),more,flow))
  assert.equal(await fresh().finish(await reserve(1,flow),more,flow),false)
  assert.equal(await reserve(2,flow),false)
})

test('only flow signals no progress, compatible Fast remains available before dispatch and no continuation requests review',async()=>{
  const provider=model=>({model,kind:'test',endpoint:'https://example.test/plan',supports:()=>true})
  const pair={fast:provider('base'),advanced:provider('next')}
  const base={tools:[]}
  const input={task:{...task,seq:1},agent70:true,agent71:true,continuation71:{kind:'flow'}}
  const select=(enabled=true)=>route70({input,pair,body:base,enabled})
  assert.equal(select().provider,pair.advanced)
  assert.equal(select().reason,'no_progress')
  assert.equal(select().fallback,pair.fast)
  assert.equal(select(false).provider,pair.fast)
  input.continuation71={kind:'ask'}
  assert.equal(select().provider,pair.fast)
  assert.ok(!select().review)
  const info={}
  const decision=await decide70({input,base,selected:select(),check:()=>{},info,
    invoke:async(_,body)=>{assert.equal(body,base);return {type:'flow',value:flow.proof}}})
  assert.equal(info.continueControl,true)
  assert.deepEqual(decision.binding,flow)
})

test('only initial ask and the first flow may schedule one continuation',async()=>{
  async function check(kind,type,expected) {
    const info={}
    const input={agent70:true,agent71:true,task:{...task,seq:kind?1:0},continuation71:kind?{kind}:undefined}
    const decision=await decide70({input,base:{},selected:{},check:()=>{},info,
      invoke:async()=>({type,value:type==='ask'?ask.proof:flow.proof})})
    assert.equal(info.continueControl,!!expected)
    assert.deepEqual(decision.binding,expected)
  }
  await check(null,'ask',ask)
  await check(null,'flow',flow)
  await check('ask','ask',undefined)
  await check('flow','ask',undefined)
  await check('flow','flow',undefined)
})
