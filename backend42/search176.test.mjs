import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ownerEvent106,screenAction,validTask} from './capabilities.mjs'
import {prepare70,agentPlan} from './plan.mjs'

const app='x12345678_Ogrod'
const field={id:'n01',role:'SearchField',text:'Wyszukaj',state:'write_only_176',box:[0,0,1000,1000],ops:['set_text']}
const input={owner106:true,agent70:true,features101:true,history:[],voices:['local'],
  text:'Znajdź „Tulipan ogrodowy” albo „Krokus”.',
  task:{id:'b'.repeat(32),seq:1,tools:['app_'+app]},
  screen:{app,nodes:[field],ops:[],dialog:false,image:'',trail:[],phase:{next:'',context:[]}}}
const change=(node={},view={},source=input)=>({...source,screen:{...source.screen,nodes:[{...field,...node}],...view}})
const retry=change({state:'write_only_176_retry'},{},{...input,task:{...input.task,seq:2}})
const event=value=>({type:'step',step:JSON.stringify({op:'set_text',id:field.id,value})})
const choose=(source,op,args)=>screenAction({name:op,args:JSON.stringify(args)},source.screen,source.task,source)

test('search176 exposes one literal proposal, no previous query, coordinates, pixels or implicit submit',async()=>{
  for(const [source,value] of [[input,'Tulipan ogrodowy'],[retry,'Krokus']]){
    const body=prepare70(source)
    assert.deepEqual(body.tools.map(t=>t.function.name).sort(),['abort','set_text'])
    const editor=body.tools.find(t=>t.function.name==='set_text').function
    assert.deepEqual(editor.parameters.required,['id','value'])
    assert.doesNotMatch(editor.description,/empty-offline|wolne pole/iu)
    assert.match(editor.description,/confirm-exact/u)
    if(source===retry)assert.match(editor.description,/brak[u]? wyników/iu)
    assert.equal(body.messages[1].content,input.text)
    const {image,...data}=source.screen
    assert.equal(image,'')
    assert.deepEqual(JSON.parse(body.messages[2].content),data)
    const provider={async *chunks(){
      const call={id:'search',index:0,type:'function',function:{name:'set_text',arguments:JSON.stringify({id:field.id,value})}}
      yield {delta:{tool_calls:[call]},reason:'tool_calls'}
    }}
    const events=await Array.fromAsync(agentPlan({input:source,body,provider,signal:new AbortController().signal}))
    assert.deepEqual(events,[event(value)])
    assert.ok(ownerEvent106(source,events[0]))
    for(const op of ['click','done','vision','read_local','read_image'])assert.throws(()=>choose(source,op,{id:field.id}))
    for(const bad of ['Wyszukaj','Tulipan','Brzoza','Krokus.','Kod 1234']){
      assert.throws(()=>choose(source,'set_text',{id:field.id,value:bad}))
      assert.ok(!ownerEvent106(source,event(bad)))
    }
  }
})

test('search176 rejects untrusted labels, mixed rights, out-of-order retry and extra data',()=>{
  assert.equal(validTask(input.task,input.screen,true),false)
  for(const patch of [{owner106:false},{image106:true},{planning104:true},{hybrid149:true},{localRead106:true},
    {read129:true},{controls106:true},{text:'Znajdź kod 1234'},{text:'Wyszukaj identyfikator.'},{history:[{}]}])
    assert.throws(()=>prepare70({...input,...patch}))
  for(const patch of [{role:'EditText'},{text:'Poprzednie zapytanie'},{ops:['set_text','click']},
    {ops:[]},{state:'write_only_176_retry'},{box:[1,1,950,900]}])assert.throws(()=>prepare70(change(patch)))
  for(const view of [{ops:['wait']},{image:'/9j/Af/Z'},{dialog:true},{trail:['Dane']},{phase:{context:['Dane'],next:''}},
    {nodes:[field,{...field,id:'n02',ops:[],state:'',role:'TextView'}]}])assert.throws(()=>prepare70(change({},view)))
  const legacy=change({state:'write_only',text:'Szukaj',box:[30,30,440,120]})
  assert.match(prepare70(legacy).tools.find(t=>t.function.name==='set_text').function.description,/empty-offline-field/u)
  assert.ok(ownerEvent106(legacy,event('Krokus')))
})

test('search176 finds a whole literal even when it first appears inside another word',()=>{
  const source={...input,text:'Pokaż Tulipany lub „Tulipan”.'}
  assert.ok(ownerEvent106(source,choose(source,'set_text',{id:field.id,value:'Tulipan'})))
  assert.throws(()=>choose(source,'set_text',{id:field.id,value:'Tulip'}))
})
