import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ledger,memory} from './ledger.mjs'

const app='x12345678_example', goal='Odczytaj wskazanie.', tools=['app_'+app]
const screen={app,dialog:false,image:'/9j/2Q==',trail:[],phase:{context:[],next:''},ops:['wait'],
  nodes:[{id:'n01',role:'TextView',text:'Fikcyjna etykieta',state:'',box:[1,1,100,100],ops:[]}]}
const usage={usd:.0001,input:30,output:4,continueControl:true}
const blocked={remaining:1,completed:0,blocked:1,replans:0,resumed:0}
const recovery={...blocked,blocked:0,replans:1,resumed:1}

async function fixture(){
  const book=ledger(memory(),{owner105:true,owner106:true,migration101:true,openai101:true,
    taskAdvanced:1,dayTurns:100,monthTurns:100,dayChars:1000,monthChars:1000,monthNano:1e9},
    ()=>Date.UTC(2026,1,1))
  const {token}=await book.exchangeOwner105(await book.inviteOwner105(106),106)
  const {device}=await book.identify96(token)
  const reserve=(seq,view,options,hold=1e6)=>book.reserve(device,'turn',goal.length,
    {id:'a'.repeat(32),seq,tools:seq?tools:[...tools,'control61']},hold,view,goal,{owner106:true,...options})
  const start=await reserve(0,undefined,{planning104:true})
  assert.ok(start)
  assert.ok(await book.finish(start,usage,{app,profile101:'standard'}))
  const sol=(seq,options={},view=screen,hold)=>reserve(seq,view,
    {image106:true,hybrid149:true,advanced:true,sol149:true,progress101:blocked,...options},hold)
  assert.equal(await sol(1),false)
  const first=await reserve(1,{...screen,image:''},{})
  assert.ok(first)
  assert.ok(await book.finish(first,usage,{app}))
  return {book,device,sol}
}

test('Sol requires an explicit OWNER hybrid request, a live screen slot and blocked or resumed progress',async()=>{
  const {book,sol}=await fixture()
  for(const options of [{sol149:undefined},{sol149:1},{owner106:false},{image106:false},{gesture127:true},
    {hybrid149:false},{advanced:false},
    {progress101:undefined},{progress101:{...blocked,blocked:0,remaining:3}},
    {progress101:{...recovery,resumed:0}},{progress101:{...recovery,replans:0}},
    {progress101:{...recovery,replans:4}}])
    assert.equal(await sol(2,options),false)
  for(const changes of [{image:''},{app:'x23456789_other'},{dialog:true}])
    assert.equal(await sol(2,{},{...screen,...changes}),false)
  assert.equal(await sol(2,{},screen,101e6),false)
  assert.equal(await sol(3),false)
  assert.equal((await book.budget101()).advancedCalls,0)
  const ticket=await sol(2)
  assert.ok(ticket)
  assert.ok(await book.disconnect(ticket.device))
  assert.equal(await book.dispatch101(ticket),false)
})

test('Sol spends one advanced debit per authorized hybrid step, without image review or replay',async()=>{
  for(const progress101 of [blocked,recovery]){
    const {book,device,sol}=await fixture()
    const tickets=await Promise.all([sol(2,{progress101}),sol(2,{progress101})])
    assert.equal(tickets.filter(Boolean).length,1)
    const ticket=tickets.find(Boolean)
    assert.ok(ticket.advanced && ticket.hybrid149)
    assert.equal(await book.review(device,ticket,usage,1e6),false)
    assert.deepEqual(await Promise.all([book.dispatch101(ticket),book.dispatch101(ticket)]),[true,false])
    assert.ok(await book.finish(ticket,{...usage,images:1},{app}))
    assert.equal(await sol(2),false)
    assert.equal(await sol(3),false)
    const bill=await book.budget101()
    assert.equal(bill.advancedCalls,1)
    assert.equal(bill.images,1)
    assert.equal(bill.reserved,0)
    assert.equal(bill.turns,3)
    // A denied Sol reservation must not consume the next authorized Fast slot.
    const fast=await sol(3,{advanced:false,sol149:false})
    assert.ok(fast && !fast.advanced)
    assert.equal(await book.review(device,fast,usage,1e6),false)
    assert.ok(await book.dispatch101(fast))
    assert.ok(await book.finish(fast,{...usage,images:1,continueControl:false}))
    assert.equal((await book.budget101()).advancedCalls,1)
  }
})
