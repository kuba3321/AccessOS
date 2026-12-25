import test from 'node:test'
import assert from 'node:assert/strict'
import { validTask, screenPayload, screenAction, next60 } from './capabilities.mjs'

const task={id:'a'.repeat(32),seq:2,tools:['app_clock']}
const s={app:'clock',dialog:false,ops:['drag_slider','read_chart'],image:'/9j/2Q==',nodes:[],trail:[],
  phase:{context:[],next:''}}
const tools=(screen,t=task)=>screenPayload({text:'Cel',screen,task:t},'mock').tools.map(t=>t.function.name)
const apply=(screen,name,a,t=task)=>screenAction({name,args:JSON.stringify(a)},screen,t)
test('63 visual proposals require a new explicit offer, image, target and bounded position',()=>{
  const prior={...s,ops:['tap']}
  assert.ok(validTask(task,prior))
  assert.ok(!tools(prior).includes('drag_slider'))
  assert.ok(validTask(task,s))
  const box=[100,150,700,245]
  const move={box,value:'Nasycenie',percent:35}
  assert.deepEqual(JSON.parse(apply(s,'drag_slider',move).step),{op:'drag_slider',...move})
  for(const percent of [-1,0,100,10.5,'40',null])assert.throws(()=>apply(s,'drag_slider',{...move,percent}))
  for(const x of [prior,{...s,image:''},{...s,dialog:true},{...s,phase:undefined}])
    assert.throws(()=>apply(x,'drag_slider',move))
  assert.equal(next60(apply(s,'read_chart',{box,value:'Porównanie wysokości'})),false)
  assert.equal(validTask(task,{...s,phase:{context:['cel'],next:'clock'}}),false)
})
test('overlap has no confirmation or resume capability and fails closed on mixed states',()=>{
  const t={...task,tools:['voice61']}
  const v={interrupt:true,paused:true,pending:false,overlap:true}
  assert.ok(validTask(t,v))
  assert.ok(tools(v,t).includes('correct'))
  for (const action of ['confirm','reject','resume'])assert.throws(()=>apply(v,action,{},t))
  for (const bad of [{pending:true},{paused:false},{overlap:false}])assert.equal(validTask(t,{...v,...bad}),false)
  const {overlap,...previous}=v
  assert.ok(tools(previous,t).includes('resume'))
})