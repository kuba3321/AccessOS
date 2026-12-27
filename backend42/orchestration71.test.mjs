import {test} from 'node:test'
import assert from 'node:assert/strict'
import {prepare70,agentPlan} from './plan.mjs'
import {assertOffered70} from './capabilities.mjs'

import {safePlanHistory} from './plan.mjs'

test('neutral clarification cannot mask a claim about state',()=>{
  assert.equal(safePlanHistory({answer:'Którą pamięć masz na myśli?'}),true)
  assert.equal(safePlanHistory({answer:'Masz teraz wolne miejsce, którą pamięć masz na myśli?'}),false)
})

const input={agent70:true,agent71:true,text:'Jaką część pamięci zajmują dane?',history:[],voices:['local'],task:{id:'b'.repeat(32),seq:0,tools:[]}}
const names=i=>prepare70(i).tools.map(t=>t.function.name)
const node=(id,op,...args)=>({id,op,args})
const plan={nodes:[node('a','read','storage.used'),node('b','read','storage.total'),node('c','percent','a','b')],outputs:['c']}
test('only negotiated local plans, no privilege escalation through clarification',()=>{
  assert.ok(names(input).includes('derive_local'))
  assert.ok(!names({...input,agent71:false}).includes('derive_local'))
  const ask={...input,task:{...input.task,seq:1,tools:['app_clock','proposal']},continuation71:{kind:'ask',proof:'Który termin?',answer:'Jutro.'}}
  assert.ok(!names(ask).some(n=>['ask_detail','use_android','android_control','choose_voice','end_conversation'].includes(n)))
  assert.ok(names(ask).includes('derive_local'))
})
test('untrusted tool arguments cannot inject arbitrary sources or literals',()=>{
  const body=prepare70(input)
  const check=p=>assertOffered70(body,{name:'derive_local',args:JSON.stringify(p)})
  assert.ok(check(plan))
  assert.throws(()=>check({...plan,nodes:[node('a','read','account.password')]}))
  assert.throws(()=>check({...plan,nodes:[node('a','add','100','b')]}))
  assert.throws(()=>check({...plan,nodes:[node('a','alternate','battery.level')]}))
})

import {follow71,decode71,graph71} from './orchestration71.mjs'
test('a follow-up cannot solicit credentials, swap evidence or extend a step into a write',()=>{
  for(const question of ['Jaki jest Twój numer karty?','Jakie są cztery cyfry odblokowujące telefon?','Podaj kod PIN?']){
    assert.throws(()=>decode71({name:'ask_detail',args:JSON.stringify({question})},input,()=>true))
  }
  assert.throws(()=>follow71({kind:'ask',proof:'Który termin?',answer:'1234'},1))
  assert.throws(()=>graph71({...plan,outputs:['b']},{kind:'flow',proof:JSON.stringify(plan),failed:['a']}))
  assert.throws(()=>graph71({...plan,nodes:[node('a','read','battery.level'),...plan.nodes.slice(1)]}))
  assert.throws(()=>graph71({...plan,nodes:[node('a','add','a','b'),...plan.nodes.slice(1)]}))
  assert.ok(!names({...input,history:[{user:'U',answer:'P'}],targets71:[]}).includes('answer_link'))
})
