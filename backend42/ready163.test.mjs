import {test} from 'node:test'
import assert from 'node:assert/strict'
import {validTask,ownerTask106,ownerEvent106,screenAction,next60} from './capabilities.mjs'
import {prepare70} from './plan.mjs'
import {assertOffered70} from './registry70.mjs'

const app='x12345678_Ogrod'
const task={id:'b'.repeat(32),seq:2,tools:['app_clock','app_'+app]}
const ready163=[
  {id:'r1',app,objective:'Sprawdź widoczny gatunek.'},
  {id:'r2',app:'clock',objective:'Sprawdź stoper.'}
]
const phase={context:['Odczytaj bieżące wskazanie.'],next:app,ready163,split104:true}
const screen={app:'clock',nodes:[],ops:['wait'],image:'',dialog:false,trail:[],phase}
const input={agent70:true,features101:true,planning104:true,task,text:'Odczytaj wskazania.',screen,history:[],voices:['local']}
const defer=args=>({name:'defer',args:JSON.stringify(args)})
const choose=(request,call)=>screenAction(call,request.screen,request.task,request)

for(const owner106 of [true,false])test((owner106?'OWNER':'DEV')+' chooses an offered ready goal by ID only',()=>{
  const request={...input,owner106}
  const body=prepare70(request)
  const schema=body.tools.find(t=>t.function.name==='defer').function.parameters
  assert.deepEqual(schema.required,['choice163'])
  assert.deepEqual(schema.properties.choice163.enum,['r1','r2'])
  assert.deepEqual(JSON.parse(body.messages[2].content).phase.ready163,ready163)
  assert.ok(body.tools.some(t=>t.function.name==='split'))
  assert.match(body.messages[0].content,/ready163/u)
  assert.doesNotMatch(body.messages[0].content,/\b(?:vision|read_image|tap|suwaka)\b/u)
  assert.doesNotMatch(body.messages[0].content,/defer tylko/iu)
  assert.doesNotMatch(body.tools.find(t=>t.function.name==='defer').function.description,/Gdy brakuje bezpiecznej drogi/iu)
  for(const {id:choice163,app:advance} of ready163){
    const call=defer({choice163})
    assert.ok(assertOffered70(body,call))
    const event=choose(request,call)
    assert.deepEqual(JSON.parse(event.step),{op:'defer',choice163,advance})
    assert.equal(next60(event),true)
    if(owner106){
      assert.ok(ownerEvent106(request,event))
      const step=JSON.stringify({op:'defer',choice163,advance:advance===app?'clock':app})
      assert.equal(ownerEvent106(request,{...event,step}),false)
    }
  }
  for(const args of [{},{choice163:'r3'},{choice163:1},{choice163:'r2',advance:app},{app}]){
    assert.throws(()=>assertOffered70(body,defer(args)))
    assert.throws(()=>choose(request,defer(args)))
  }
})

test('a fresh offer replaces every old choice, even after returning to the same objective',()=>{
  const prior={...input,owner106:true}
  const current={...prior,task:{...task,seq:4},progress70:{resumed:1,replans:1},screen:{...screen,phase:{...phase,
    ready163:[{...ready163[1],id:'r1'}]}}}
  const pick=defer({choice163:'r1'})
  assert.equal(JSON.parse(choose(prior,pick).step).advance,app)
  assert.equal(JSON.parse(choose(current,pick).step).advance,'clock')
  assert.throws(()=>choose(current,defer({choice163:'r2'})))
  const body=prepare70(current)
  assert.match(body.messages[0].content,/po wznowieniu/iu)
  assert.deepEqual(JSON.parse(body.messages[2].content).phase.ready163,current.screen.phase.ready163)
})

test('only the current closed, private-data-free Pro offer can be used',()=>{
  const call=defer({choice163:'r1'})
  const objective='Odczytaj widok. '.repeat(10).trimEnd()+'?'
  assert.equal(objective.length,160)
  const ready=Array.from({length:19},(_,i)=>({id:'r'+(i+1),app,objective}))
  const full={...screen,phase:{...phase,ready163:ready}}
  assert.ok(validTask(task,full,true,false,true))
  assert.ok(ownerTask106(task,full,true))
  assert.equal(validTask(task,screen,true),false)
  assert.equal(validTask(task,screen,false,false,true),false)
  const invalid=[null,[],[...ready,{...ready[0],id:'r20'}],[ready[0],ready[0]],[ready[1]],
    ...[{id:'r01'},{app:'music'},{extra:true},{objective:''},{objective:' '},{objective:objective+'.'},
      {objective:'Cel\ninny'},{objective:'PIN 4455'},{objective:'Kod SMS'},{objective:'Kontakt test@example.org'},
      {objective:'Odczytaj 4567'},{objective:'Prywatny album'},{objective:'Odczytaj token'}]
      .map(change=>[{...ready[0],...change}])]
  for(const change of [{image:'/9j/2Q=='},{dialog:true},...[{next:''},{context:[' ']},{defer:app},
    ...invalid.map(ready163=>({ready163}))].map(delta=>({phase:{...phase,...delta}}))]){
    const view={...screen,...change}
    assert.equal(validTask(task,view,true,false,true),false)
    assert.equal(ownerTask106(task,view,true),false)
    assert.throws(()=>choose({...input,screen:view},call))
  }
  for(const change of [{agent70:false},{features101:false},{planning104:false},{resume96:'read'},{paths82:true},
    {localRead106:true},{controls106:true},{gesture127:true},{read129:true},{hybrid149:true}])
    assert.throws(()=>choose({...input,...change},call))
  const legacy={...input,screen:{...screen,phase:{context:phase.context,next:app,defer:app}}}
  assert.deepEqual(JSON.parse(choose(legacy,defer({})).step),{op:'defer',advance:app})
  assert.throws(()=>choose(legacy,call))
})
