import {test} from 'node:test'
import assert from 'node:assert/strict'
import {providers} from './providers.mjs'
import {agentPlan,prepare70} from './plan.mjs'
import {ownerEvent106,screenAction,validTask} from './capabilities.mjs'
import {route70,decide70} from './runtime70.mjs'

const pair=providers({FAST_PROVIDER:'openai',FAST_API_KEY:'synthetic',FAST_MODEL:'gpt-6.1-terra',
  ADVANCED_PROVIDER:'openai',ADVANCED_API_KEY:'synthetic',ADVANCED_MODEL:'gpt-6.2-sol'})
const app='x12345678_example'
const ops=['tap_image','hold_image','swipe_up','swipe_down','swipe_left','swipe_right','drag_slider']
const node={id:'n01',role:'TextView',text:'Szlak',state:'',box:[50,40,350,120],ops:[]}
const screen={app,dialog:false,image:'/9j/Af/Z',ops,trail:[],phase:{next:'',context:[]},nodes:[]}
const task={id:'a'.repeat(32),seq:1,tools:['app_'+app]}
const input={owner106:true,image106:true,hybrid149:true,agent70:true,features101:true,
  text:'Dostosuj powiększenie widoku.',history:[],voices:['local'],screen,task}
const target={box:[120,410,820,520],value:'Powiększenie'}
const pick=(name,args,source=input)=>screenAction({name,args:JSON.stringify(args)},source.screen,source.task,source)

test('operator174 is a bounded visual proposal on either adapter, never a first-frame escalation',()=>{
  for(const view of [screen,{...screen,nodes:[node],ops:['read_chart','wait','back',...ops]}]){
    const source={...input,screen:view}
    const body=prepare70(source)
    const selected=route70({input:{...source,sol149:true},pair,body,enabled:true,progress:{blocked:1}})
    assert.equal(selected.provider,pair.fast)
    assert.ok(!selected.review)
    for(const provider of [pair.fast,pair.advanced]){
      const request=provider.adapt(body)
      const names=request.tools.map(t=>t.name)
      assert.deepEqual(names,['abort',...(view.nodes.length?['done']:[]),...view.ops,'read_image'])
      assert.equal(request.input.at(-1).content.at(-1).image_url,'data:image/jpeg;base64,'+view.image)
      assert.match(request.input[0].content,/hold_image/u)
      assert.match(request.input[0].content,/potwierdzen/iu)
      assert.match(request.input[0].content,/niezaufane dane/iu)
      assert.doesNotMatch(request.input[0].content,/Nie klikaj według|To odczyt bieżącego okna/u)
    }
  }
})

test('operator174 decodes all seven gestures as terminal proposals, wait and back remain ordinary steps',async()=>{
  const source={...input,screen:{...screen,ops:['wait','back',...ops]}}
  const base=prepare70(source)
  const selected=route70({input:source,pair,body:base,enabled:true})
  for(const name of source.screen.ops){
    const gesture=ops.includes(name)
    const args=gesture?{...target,...(name==='drag_slider'?{percent:43}:{})}:{}
    const provider={async *chunks(){
      const call={index:0,type:'function',id:'proposal',function:{name,arguments:JSON.stringify(args)}}
      yield {delta:{tool_calls:[call]},reason:'tool_calls'}
    }}
    const info={}
    const result=await decide70({input:source,base,selected,info,check(){},async invoke(_,body){
      const events=await Array.fromAsync(agentPlan({input:source,provider,body,signal:new AbortController().signal}))
      assert.equal(events.length,1)
      assert.ok(ownerEvent106(source,events[0]))
      assert.deepEqual(JSON.parse(events[0].step),{op:name,...args})
      return events[0]
    }})
    assert.equal(info.continueControl,!gesture)
    assert.equal(result.binding?.app,gesture?undefined:app)
    assert.ok(!result.binding?.terminal168)
  }
})

test('gesture127 retains its original canvas without the two new image presses',()=>{
  const legacy={...input,hybrid149:false,gesture127:true,task:{...task,seq:2},
    screen:{...screen,ops:['read_chart','tap',...ops.slice(2)]}}
  const names=prepare70(legacy).tools.map(t=>t.function.name)
  assert.deepEqual(names,['abort',...legacy.screen.ops,'read_image'])
  assert.ok(ownerEvent106(legacy,pick('tap',target,legacy)))
  assert.throws(()=>pick('tap_image',target,legacy))
  assert.throws(()=>pick('hold_image',target,legacy))
})

test('operator174 rejects mixed grants, altered order, other windows and unsafe targets',()=>{
  assert.equal(validTask(task,screen,true),false)
  for(const patch of [{owner106:false},{image106:false},{hybrid149:false},{gesture127:true},
    {planning104:true},{task:{...task,seq:2}},{text:'Zatwierdź płatność.'},{history:[{}]}])
    assert.throws(()=>prepare70({...input,...patch}))
  for(const patch of [{image:''},{dialog:true},{app:'x88776655_other'},{phase:{next:'',context:['Cel']}},{trail:['Krok']},
    {nodes:[{...node,ops:['click']}]},{nodes:[{...node,role:'WebView'}]},{nodes:[{...node,role:'LocalText',text:''}]},
    ...[ops.slice(1),ops.slice(0,-1),ops.toReversed(),['tap',...ops],[...ops,'wait'],[...ops,'tap_image']]
      .map(ops=>({ops}))])assert.throws(()=>prepare70({...input,screen:{...screen,...patch}}))
  assert.throws(()=>pick('tap',target))
  assert.throws(()=>pick('hold_image',target,{...input,screen:{...screen,ops:[]}}))
  for(const patch of [{box:[0,0,1000,1000]},{box:[500,500,499,900]},{value:'Usuń'},{value:'Zaloguj'},
      {value:'Kod 1234'},{value:'a'.repeat(97)},{percent:20}])
    assert.throws(()=>pick('hold_image',{...target,...patch}))
  for(const percent of [0,100,1.5,'43',undefined])assert.throws(()=>pick('drag_slider',{...target,percent}))
})
