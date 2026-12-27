import {test} from 'node:test'
import assert from 'node:assert/strict'
import {once} from 'node:events'
import {memory,ledger} from './ledger.mjs'
import {makeServer} from './server.mjs'

const agent={'X-Mila-Agent':'70'}, paths={...agent,'X-Mila-Paths':'82'}
const first={...paths,'X-Mila-Orchestration':'71'}
const initial={text:'Sprawdź widok.',history:[],voices:['local'],paths82:'allow',
  task:{id:'a'.repeat(32),seq:0,tools:['app_clock','control61']}}
const step={...initial,task:{...initial.task,tools:['app_clock'],seq:1},screen:{
  app:'clock',dialog:false,image:'',ops:[],trail:[],phase:{context:[],next:''},
  nodes:[{id:'n01',role:'Tab',text:'Fikcyjna karta',state:'',box:[1,2,100,210],ops:['click']},
    {id:'n103',role:'ScrollView',text:'',state:'',box:[1,220,100,240],ops:['down','up']}]}}
const plain=({paths82,...rest})=>rest

// Loopback only. No provider transport or real credential.
async function fixture(t,{dev=true,client=true,protocol81=true}={}) {
  const calls=[],store=memory()
  const book=ledger(store,{dayTurns:12,monthTurns:12,dayChars:1,monthChars:1})
  const fast={supports:()=>true,reserve:1000,kind:'local',model:'base',endpoint:'https://example.invalid'}
  const pair={fast,advanced:{...fast,model:'other'}}
  const gateway=makeServer({hash:Buffer.alloc(32),book,maxTurns:12,maxSpeechChars:0,voices:[],log:()=>{},
    pair,advancedEnabled:true,plan:async function*({input,body,onUsage,provider}){
      calls.push({input,body,provider})
      onUsage({usd:0,input:2,output:1})
      if(input.screen?.interrupt)yield {type:'step',step:'pause'}
      else if(input.screen)yield {type:'step',step:JSON.stringify({op:'click',id:'n01'})}
      else yield {type:'navigate',app:'clock'}
    }})
  gateway.listen(0,'127.0.0.1')
  await once(gateway,'listening')
  t.after(()=>{gateway.closeAllConnections();gateway.close()})
  const post=async(path,data,headers)=>fetch('http://127.0.0.1:'+gateway.address().port+path,
    {method:'POST',headers:{...headers,'Content-Type':'application/json'},body:JSON.stringify(data)})
  const result=await post('/v1/pair',{pin:await book.invite(dev)},{...agent,
    ...(client?{'X-Mila-Paths-Client':'82'}:{}),...(protocol81?{'X-Mila-Memory-Client':'81'}:{})})
  assert.equal(result.status,200)
  const {token}=await result.json()
  async function turn(data,headers) {
    const res=await post('/v2/turn',data,{...headers,Authorization:'Bearer '+token})
    await res.text()
    return res
  }
  return {calls,store,turn,headers:result.headers}
}

test('82 requires explicit negotiation with a development device and 81',async t=>{
  for(const options of [{dev:false},{client:false},{protocol81:false}]) {
    const {turn,headers,calls}=await fixture(t,options)
    assert.equal(headers.get('x-mila-memory'),options.protocol81===false?null:'81')
    assert.equal(headers.get('x-mila-paths'),null)
    assert.notEqual((await turn(initial,first)).status,200)
    assert.equal(calls.length,0)
  }
})

test('one app and one task, bounded hints for offered moves only, no Advanced',async t=>{
  const {turn,headers,calls,store}=await fixture(t)
  assert.equal(headers.get('x-mila-paths'),'82')
  for(const invalid of [
    {...initial,paths82:'click n01|'},{...initial,canResume:true},{...initial,memory81:'lookup'},
    {...initial,history:[{user:'Cel.',answer:'Dobrze.'}]},
    ...[['app_clock'],['app_clock','app_calendar','control61'],['agenda','control61']].map(tools=>
      ({...initial,task:{...initial.task,tools}}))])assert.equal((await turn(invalid,first)).status,400)
  for(const h of [agent,paths,{...first,'X-Mila-Memory':'81'}])assert.equal((await turn(initial,h)).status,400)
  assert.equal((await turn(plain(initial),first)).status,400)
  assert.equal(calls.length,0)
  const start=await turn(initial,first)
  assert.equal(start.status,200)
  assert.equal(start.headers.get('x-mila-paths'),'82')
  assert.deepEqual(calls[0].body.tools.map(t=>t.function.name).sort(),['plan_android','refuse','use_android'])
  for(const paths82 of ['|','click n01','up n103|up n103','click n02|','|up n01','|tap n103',
    'click n01|tekst','down n103||','click n01|\n',null,{},['click n01|']]){
    assert.equal((await turn({...step,paths82},paths)).status,400)
  }
  assert.equal((await turn(step,first)).status,400)
  assert.equal((await turn({...step,paths82:'click n01|',screen:{...step.screen,dialog:true}},paths)).status,400)
  assert.notEqual((await turn(plain(step),agent)).status,200)
  assert.notEqual((await turn({...step,text:'Inny cel.'},paths)).status,200)
  assert.notEqual((await turn({...step,task:{...step.task,id:'b'.repeat(32)}},paths)).status,200)
  assert.notEqual((await turn({...step,task:{...step.task,tools:['app_music']},
    screen:{...step.screen,app:'music'}},paths)).status,200)
  assert.equal(calls.length,1)
  const voice={...plain(initial),task:{...step.task,tools:['voice61']},screen:{interrupt:true,paused:false,pending:false}}
  assert.equal((await turn({...voice,paths82:'allow'},paths)).status,400)
  assert.equal((await turn(voice,agent)).status,200)
  for(const [index,value] of ['click n01|down n103','click n01|','|up n103','allow'].entries()){
    const data={...step,task:{...step.task,seq:index+1},paths82:value}
    const res=await turn(data,{...paths,'X-Mila-State':'1.1.0.1.0.0'})
    assert.equal(res.status,200)
    assert.equal(res.headers.get('x-mila-paths'),'82')
    const {input,body}=calls.at(-1)
    assert.equal(input.screen.trail.length,value==='allow'?0:1)
    const serialized=JSON.stringify(body.messages)
    assert.ok(!serialized.includes('paths82'))
    if(value!=='allow')assert.ok(!serialized.includes(value))
    if(value.includes('click'))assert.match(serialized,/Wcześniej zmieniało widok click n01/)
    if(value.includes('n103'))assert.match(serialized,/Wcześniej bez postępu (up|down) n103/)
  }
  assert.ok(calls.every(c=>c.provider.model==='base' && !c.body.tools.some(t=>t.function.name==='request_review')))
  const state=(await store.read()).value
  assert.equal(state.day.turns,6)
  assert.equal(state.day.heldNano,0)
  assert.ok(!JSON.stringify(state).includes('n103'))
})

test('ordinary control on the same pairing cannot switch to paths in flight',async t=>{
  const {turn,calls}=await fixture(t)
  assert.equal((await turn(plain(initial),agent)).status,200)
  assert.notEqual((await turn(step,paths)).status,200)
  assert.equal(calls.length,1)
  const res=await turn(plain(step),agent)
  assert.equal(res.status,200)
  assert.equal(res.headers.get('x-mila-paths'),null)
})

test('a replaced development pairing invalidates the task and cannot authorize review',async()=>{
  const store=memory(),book=ledger(store,{dayTurns:12,monthTurns:12,dayChars:1,monthChars:1})
  const pair=async()=>book.authorize((await book.exchangeProfile(await book.invite(true),true,true)).token)
  const device=await pair()
  const begin=advanced=>book.reserve(device,'turn',1,initial.task,100,null,initial.text,{paths82:true,advanced})
  assert.equal(await begin(true),false)
  const ticket=await begin(false)
  assert.ok(ticket)
  const usage={usd:0,input:1,output:1}
  assert.equal(await book.review(device,ticket,usage,100),false)
  const next=await pair()
  assert.equal(await book.finish(ticket,{...usage,continueControl:true},{app:'clock'}),false)
  for(const key of [device,next]) {
    assert.equal(await book.reserve(key,'turn',1,step.task,100,step.screen,step.text,{paths82:true}),false)
  }
  const {day}= (await store.read()).value
  assert.equal(day.turns,1)
  assert.equal(day.heldNano,0)
})
