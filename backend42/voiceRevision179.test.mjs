import {test} from 'node:test'
import assert from 'node:assert/strict'
import {prepare70} from './plan.mjs'
import {assertOffered70,ownerEvent106,screenAction} from './capabilities.mjs'
import {decide70} from './runtime70.mjs'

const voice=paused=>({
  owner106:true,features101:true,agent70:true,revision179:true,
  task:{id:'b'.repeat(32),seq:paused?2:1,tools:['voice61']},
  screen:{interrupt:true,pending:false,paused},history:[],voices:['local'],text:'Dane syntetyczne'
})

test('179 distinguishes a complete replacement from an explicit resume without widening the voice offer',()=>{
  for(const paused of [false,true])for(const broad172 of [false,true]){
    const input={...voice(paused),broad172}
    const base=prepare70(input)
    const legacy=prepare70({...input,revision179:undefined})
    const shape=body=>body.tools.map(({function:{name,parameters}})=>({name,parameters}))
    assert.deepEqual(shape(base),shape(legacy))
    assert.deepEqual(base.messages.slice(1),[{role:'user',content:input.text}])
    assert.equal(base.tool_choice,'required')
    assert.equal(base.parallel_tool_calls,false)
    const instruction=base.messages[0].content
    assert.match(instruction,/correct.*pełną.*parametru.*podcelu/i)
    assert.match(instruction,/niepełn.*unclear/i)
    assert.match(instruction,/nie (?:stanowi|oznacza).*zgody/i)
    assert.doesNotMatch(legacy.messages[0].content,/parametru.*podcelu/i)
    assert.doesNotMatch(base.tools.find(t=>t.function.name==='correct').function.description,/Zmiana zamiaru/)
    if(paused)assert.match(instruction,/resume.*wyraźn.*wznowieni/i)
    else assert.doesNotMatch(instruction,/\bresume\b/)
    for(const name of ['status','cancel','unclear'])assert.ok(assertOffered70(base,{name,args:'{}'}))
    if(broad172)assert.ok(assertOffered70(base,{name:'broad_revoke172',args:'{}'}))
    for(const name of ['confirm','reject',paused?'pause':'resume']){
      assert.throws(()=>assertOffered70(base,{name,args:'{}'}))
      assert.equal(ownerEvent106(input,{type:'step',step:name}),false)
    }
    assert.throws(()=>assertOffered70(base,{name:'correct',args:'{"value":"x"}'}))
  }
})

test('179 disallows a revision in a pending, overlapping, read129 or foreign command',()=>{
  const active=voice(false), paused=voice(true)
  for(const input of [
    {...active,screen:{...active.screen,pending:true}},
    {...paused,screen:{...paused.screen,overlap:true}},
    {...active,read129:true},{...paused,owner106:false},
    {...active,screen:undefined,task:{...active.task,seq:0,tools:['app_clock','control61']}}
  ])assert.throws(()=>prepare70(input))
})

test('179 keeps voice decisions argument-free and passes distinct dispositions to the ledger',async()=>{
  for(const [paused,name,key] of [
    [false,'pause','pause106'],[false,'unclear','unclear168'],[false,'correct','correct106'],
    [true,'correct','correct106'],[true,'resume','resume106']
  ]){
    const input=voice(paused),base=prepare70(input),info={}
    const call={name,args:'{}'}
    assert.ok(assertOffered70(base,call))
    const event=screenAction(call,input.screen,input.task,input)
    assert.deepEqual(event,{type:'step',step:name})
    assert.ok(ownerEvent106(input,event))
    const {binding}=await decide70({input,base,info,selected:{},check(){},invoke:async()=>event})
    assert.deepEqual(binding,{[key]:true})
    assert.equal(info.continueControl,false)
  }
})
