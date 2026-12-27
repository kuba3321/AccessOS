import {test} from 'node:test'
import assert from 'node:assert/strict'
import {prepare70} from './plan.mjs'
import {assertOffered70} from './registry70.mjs'

const start={text:'Podaj wskazania.',history:[],voices:['local'],agent70:true,agent71:true,features101:true}
const task=(tools,seq=0)=>({id:'c'.repeat(32),seq,tools})
const names=body=>body.tools.map(t=>t.function.name)
const rules=body=>body.messages[0].content

test('a measurement, a sequence, a local calculation and a screen remain alternative offers',()=>{
  const input={...start,planning104:true,offers103:true,task:task(['control61','app_clock','agenda'])}
  const body=prepare70(input)
  for(const name of ['read_phone','read_sequence','derive_local','use_android','plan_android'])
    assert.ok(names(body).includes(name))
  for(const [name,args] of [
    ['read_phone',{steps:['now.time']}],
    ['read_sequence',{steps:['now.time','agenda.today']}],
    ['derive_local',{nodes:[{id:'a',op:'read',args:['storage.used']}],outputs:['a']}],
    ['use_android',{app:'clock'}]
  ])assert.ok(assertOffered70(body,{name,args:JSON.stringify(args)}))
  assert.equal(body.tool_choice,'auto')
  assert.equal(body.parallel_tool_calls,false)
  assert.doesNotMatch(rules(body),/Użyj read_sequence|Zwykłe odczyty nadal przez|Wyjątek dla zależnych|zleć całość|użyj read_phone|wybierz (?:use|plan)_android|Tak, … wymaga/iu)
  assert.deepEqual(names(prepare70({...input,text:'Wybierz inną metodę.'})),names(body))
})

test('OWNER106 can propose a covered result without borrowing other profiles or selecting a fixed route',()=>{
  const body=prepare70({...start,owner106:true,planning104:true,task:task(['control61','app_clock'])})
  assert.deepEqual(names(body).sort(),['end_conversation','plan_android','read_phone','refuse','use_android'])
  assert.doesNotMatch(rules(body),/Użyj read_phone|wybierz (?:use|plan)_android/iu)
  assert.throws(()=>assertOffered70(body,{name:'read_phone',args:'{"steps":["last.time"]}'}))
})

test('a local reading and a request for image consent are alternatives before any image leaves the phone',()=>{
  const app='x12345678_example'
  const request={...start,agent71:false,owner106:true,image106:true,choice125:true,localRead106:true,
    task:task(['app_'+app],1),screen:{app,dialog:false,image:'',ops:['read_local','vision'],
      nodes:[],trail:[],phase:{next:'',context:[]}}}
  const body=prepare70(request)
  assert.deepEqual(names(body).sort(),['abort','read_local','vision'])
  for(const name of ['read_local','vision'])assert.ok(assertOffered70(body,{name,args:'{}'}))
  assert.doesNotMatch(rules(body),/preferuj read_local|najpierw (?:read_local|vision)/iu)
  assert.match(rules(body),/osobn\p{L}* zgod\p{L}*/iu)
  assert.throws(()=>prepare70({...request,localRead106:false}))
})

test('hybrid image-only evidence is independent from node coverage and grants no extra action',()=>{
  const app='x12345678_example'
  const screen={app,dialog:false,image:'/9j/2Q==',ops:['wait'],nodes:[
    {id:'n01',role:'WebView',text:'Nagłówek',state:'',box:[0,0,1000,1000],ops:[]}
  ],trail:[],phase:{next:'',context:[]}}
  const request={...start,agent71:false,owner106:true,image106:true,hybrid149:true,
    task:task(['app_'+app],1),screen}
  const body=prepare70(request)
  assert.ok(names(body).includes('read_image'))
  assert.match(rules(body),/(?:wyłącznie|tylko) na obrazie/iu)
  assert.match(rules(body),/sprzecz[^.]*abort/iu)
  assert.match(rules(body),/STOP/iu)
  assert.ok(!names(body).some(n=>['click','tap','read_chart','set_text'].includes(n)))
  const stalled=prepare70({...request,progress70:{blocked:1}})
  assert.deepEqual(names(stalled),names(body))
  assert.match(rules(stalled),/Brak potwierdzonego postępu/u)
  assert.match(rules(stalled),/niepewnym skutku.*abort/iu)
  assert.throws(()=>prepare70({...request,screen:{...screen,image:''}}))
})
