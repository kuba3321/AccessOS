import {test} from 'node:test'
import assert from 'node:assert/strict'
import {providers} from './providers.mjs'
import {prepare70,agentPlan} from './plan.mjs'
import {ownerEvent106} from './capabilities.mjs'
import {route70,state70,decide70,firstBody70} from './runtime70.mjs'

const pair=providers({FAST_PROVIDER:'openai',FAST_API_KEY:'synthetic',FAST_MODEL:'gpt-6.1-terra',
  ADVANCED_PROVIDER:'openai',ADVANCED_API_KEY:'synthetic',ADVANCED_MODEL:'gpt-6.2-sol'})
const app='x12345678_Ogrod'
const input={owner106:true,image106:true,hybrid149:true,sol149:true,agent70:true,features101:true,
  text:'Odczytaj wartość.',history:[],voices:['local'],task:{id:'a'.repeat(32),seq:2,tools:['app_'+app]},
  screen:{app,dialog:false,image:'/9j/2Q==',nodes:[],trail:[],phase:{next:'',context:[]},ops:[]}}
const base=prepare70(input)
test('a local-only caption offers an id for listening, no action and no raw text',()=>{
  const ref={id:'n01',role:'LocalText',box:[100,240,900,300],ops:[],state:'',text:''}
  const body=prepare70({...input,screen:{...input.screen,nodes:[ref]}})
  const done=body.tools.find(t=>t.function.name==='done')
  assert.deepEqual(done.function.parameters.properties.id.enum,['n01'])
  assert.match(body.messages[0].content,/LocalText/)
  for(const item of [{...ref,text:'not empty'},{...ref,ops:['click']},{...ref,state:'selected'}])
    assert.throws(()=>prepare70({...input,screen:{...input.screen,nodes:[item]}}))
})
const blocked=state70('2.1.0.1.0.0',true)
const options={input,pair,body:base,enabled:true,progress:blocked}

for(const tier of ['fast','advanced'])for(const partial of [false,true]){
  test(tier+' can read an unlabelled region with '+(partial?'only a title':'no tree')+' and no movement',async()=>{
    const nodes=partial?[{id:'n01',role:'TextView',text:'Szlak',state:'heading',box:[30,30,300,90],ops:[]}]:[]
    const frame={...input,sol149:tier==='advanced',screen:{...input.screen,nodes}}
    const base=prepare70(frame)
    const selected=route70({...options,input:frame,body:base})
    assert.equal(selected.provider,pair[tier])
    const body=firstBody70(frame,base,selected)
    const request=selected.provider.adapt(body)
    assert.equal(request.store,false)
    const [system,goal,evidence]=request.input
    assert.equal(goal.content,frame.text)
    const {image,...data}=frame.screen
    assert.deepEqual(evidence.content,[
      {type:'input_text',text:JSON.stringify(data)},
      {type:'input_image',image_url:'data:image/jpeg;base64,'+image,detail:'high'}
    ])
    assert.deepEqual(request.tools.map(t=>t.name).sort(),partial?['abort','done','read_image']:['abort','read_image'])
    assert.doesNotMatch(JSON.stringify(request),/masked-window|zamalow|zasłoni|zamaskow|oceń łącznie|bezpieczną nawigację/iu)
    assert.match(system.content,/sam obraz/iu)
    assert.match(system.content,/nie zgaduj/iu)
    const decode=async(name,args)=>{
      const provider={async *chunks(){
        const call={index:0,type:'function',id:'read',function:{name,arguments:JSON.stringify(args)}}
        yield {delta:{tool_calls:[call]},reason:'tool_calls'}
      }}
      const events=await Array.fromAsync(agentPlan({input:frame,provider,body,signal:new AbortController().signal}))
      assert.equal(events.length,1)
      assert.ok(ownerEvent106(frame,events[0]))
      return JSON.parse(events[0].step)
    }
    const answer='6248 km',box=[580,410,850,560]
    assert.deepEqual(await decode('read_image',{answer,box}),{op:'read_image',text:answer,box})
    assert.deepEqual(await decode('abort',{}),{op:'abort'})
    await assert.rejects(decode('read_image',{answer}))
    await assert.rejects(decode('tap',{value:'Szlak',box}))
  })
}

test('one authorized hybrid frame can go directly to Sol on a later stalled or recovering step',()=>{
  for(const [progress,reason] of [[blocked,'no_progress'],[state70('2.2.1.0.1.1',true),'recovery']]){
    const selected=route70({...options,progress})
    assert.equal(selected.provider,pair.advanced)
    assert.equal(selected.reason,reason)
    assert.equal(selected.fallback,pair.fast)
    assert.ok(!selected.review)
    const request=selected.provider.adapt(firstBody70(input,base,selected))
    assert.equal(request.reasoning.effort,'xhigh')
    assert.deepEqual(request.input.flatMap(m=>Array.isArray(m.content)?m.content:[]).filter(p=>p.type==='input_image'),
      [{type:'input_image',image_url:'data:image/jpeg;base64,'+input.screen.image,detail:'high'}])
    assert.deepEqual(request.tools.map(t=>t.name).sort(),['abort','read_image'])
  }
})

test('no automatic Sol on complexity, first frame, missing consent, unbound JPEG or other recipient',()=>{
  const alt=changes=>({pair:{fast:pair.fast,advanced:{...pair.advanced,...changes}}})
  for(const change of [{enabled:false},{progress:undefined},{progress:state70('2.3.0.0.0.0',true)},
    {progress:{blocked:true}},{progress:{replans:1,resumed:0}},{progress:{replans:0,resumed:1}},
    alt({endpoint:'https://example.invalid/v1/responses'}),alt({kind:'compatible'}),alt({supports:()=>false}),
    alt({capabilities:{vision:false}}),{body:{messages:[{role:'user',content:'Bez obrazu.'}]}},
    ...[{sol149:undefined},{sol149:1},{owner106:false},{image106:false},{features101:false},{agent70:false},
      {task:{...input.task,seq:1}},{task:{...input.task,tools:['app_clock']}},{continuation71:{kind:'flow'}},
      {screen:{...input.screen,image:''}},{screen:{...input.screen,image:'/9j/Af/Z'}},
      {screen:{...input.screen,dialog:true}}].map(patch=>({input:{...input,...patch}}))]){
    const selected=route70({...options,...change})
    assert.equal(selected.provider,pair.fast)
    assert.equal(selected.review,null)
  }
  assert.throws(()=>route70({...options,pair:{...pair,fast:{...pair.fast,supports:()=>false}}}))
})

test('once dispatched, a hybrid image never receives a review or a fallback attempt',async()=>{
  let calls=0
  await assert.rejects(decide70({input,base,selected:route70(options),info:{},check(){},
    async invoke(provider){calls++;assert.equal(provider,pair.advanced);return {type:'review70',reason:'uncertain'}}
  }),/unavailable review/)
  assert.equal(calls,1)
})
