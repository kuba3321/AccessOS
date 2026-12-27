import {test} from 'node:test'
import assert from 'node:assert/strict'
import {once} from 'node:events'
import {makeServer} from './server.mjs'
import {providers} from './providers.mjs'
import {ledger,memory} from './ledger.mjs'
import {migrationStore101} from './budget101.mjs'
import {openai101Recipient as recipient} from './runtime70.mjs'
import {prepare70} from './plan.mjs'
import {assertOffered70} from './registry70.mjs'
import {screenAction,launch60,next60,validTask} from './capabilities.mjs'

const initial={id:'a'.repeat(32),seq:0,tools:['app_clock','app_music','control61']}
const task={...initial,seq:1,tools:initial.tools.slice(0,2)}
const text='Odczytaj wskazanie i stan odtwarzacza.'
const goals=[{id:'a',app:'clock',objective:'Sprawdź wskazanie.',dependsOn:[]},
  {id:'b',app:'music',objective:'Sprawdź stan odtwarzacza.',dependsOn:[]}]
const phase={context:[goals[0].objective],next:'music',defer:'music',split104:true}
const screen={app:'clock',dialog:false,image:'',ops:['wait'],nodes:[
  {id:'n01',role:'TextView',text:'0:00',state:'',box:[12,12,120,120],ops:[]}
],trail:[],phase}
const input={agent70:true,features101:true,planning104:true,task,text,voices:['local'],history:[],screen}
const objective='Odczytaj nazwę wybranego widoku.'
const split={name:'split',args:JSON.stringify({objective})}
const choose=(call,scope=input)=>screenAction(call,scope.screen,scope.task,scope)

test('Pro coverage and the negotiated goal bounds reach the actual Terra and Sol function requests',()=>{
  const pair=providers({FAST_PROVIDER:'openai',FAST_API_KEY:'synthetic',FAST_MODEL:'gpt-6.1-terra',
    ADVANCED_PROVIDER:'openai',ADVANCED_API_KEY:'synthetic',ADVANCED_MODEL:'gpt-6.2-sol'})
  for(const [apps,max] of [[['app_clock'],10],[['app_clock','app_music'],20]]) {
    const scope={...input,screen:undefined,agent71:true,offers103:true,
      task:{...initial,tools:['control61','agenda',...apps]}}
    for(const [provider,review] of [[pair.fast,true],[pair.advanced,false]]) {
      const body=prepare70(scope,{review})
      const outgoing=provider.adapt(body)
      const system=outgoing.input.find(m=>m.role==='system').content
      assert.doesNotMatch(system,/ponad trzech odczytach dopytaj|różne źródła użyj read_sequence/u)
      assert.match(system,/read_phone.{0,80}trzech|trzech.{0,80}read_phone/u)
      assert.doesNotMatch(system,/zawsze wymagają read_phone|wyłącznie telefon przez read_phone/u)
      assert.match(system,/źródło wskazane przez użytkownika ma pierwszeństwo/iu)
      assert.match(system,/całość.{0,100}plan_android/u)
      const plan=outgoing.tools.find(t=>t.name==='plan_android')
      assert.equal(plan.strict,false)
      assert.equal(outgoing.text?.format,undefined)
      assert.equal(outgoing.tools.find(t=>t.name==='read_phone').parameters.properties.steps.maxItems,3)
      assert.equal(outgoing.tools.find(t=>t.name==='read_sequence').parameters.properties.steps.maxItems,4)
      assert.match(plan.description,/wszystkie.{0,30}wyniki/u)
      assert.match(plan.description,/niezależn/u)
      assert.match(plan.description,/porówna/u)
      assert.match(plan.description,/raz\b.*dependsOn/u)
      const schema=plan.parameters.properties.goals
      assert.deepEqual([schema.minItems,schema.maxItems],[2,max])
      assert.equal(schema.items.properties.dependsOn.maxItems,5)
      assert.deepEqual(schema.items.properties.app.enum,apps.map(a=>a.slice(4)))
      assert.equal(outgoing.parallel_tool_calls,false)
      const call=n=>({name:'plan_android',args:JSON.stringify({goals:Array.from({length:n},(_,i)=>({
        id:'g'+i,app:'clock',objective:'Wartość '+i,dependsOn:[]}))})})
      assert.ok(assertOffered70(body,call(max)))
      assert.throws(()=>assertOffered70(body,call(max+1)))
      assert.throws(()=>assertOffered70(body,call(1)))
    }
    const ordinary=pair.fast.adapt(prepare70({...scope,planning104:false}))
    assert.doesNotMatch(ordinary.input[0].content,/ponad trzech odczytach dopytaj/u)
    assert.equal(ordinary.tools.find(t=>t.name==='read_sequence').parameters.properties.steps.maxItems,4)
    assert.equal(ordinary.tools.find(t=>t.name==='read_phone').parameters.properties.steps.maxItems,3)
  }
})

test('one Pro observation may offer both defer and split, only defer changes the app',()=>{
  assert.ok(validTask(task,screen,true,false,true))
  const body=prepare70(input)
  assert.ok(assertOffered70(body,split))
  const spec=body.tools.find(t=>t.function.name==='split').function.parameters
  assert.deepEqual(spec.required,['objective'])
  assert.equal(spec.additionalProperties,false)
  assert.equal(spec.properties.objective.maxLength,120)
  const result=choose(split)
  assert.deepEqual(JSON.parse(result.step),{op:'split',objective})
  assert.equal(next60(result),true)
  assert.deepEqual(JSON.parse(choose({name:'defer',args:'{}'}).step),{op:'defer',advance:'music'})
  assert.deepEqual(JSON.parse(choose({name:'done',args:'{"id":"n01"}'}).step),{op:'done',id:'n01',advance:'music'})
  assert.equal(body.parallel_tool_calls,false)
})

test('a final Pro goal can request an auxiliary read without an alternative app or a defer',()=>{
  const view={...screen,phase:{context:[goals[0].objective],next:'',split104:true}}
  const scope={...input,task:{...task,tools:['app_clock']},screen:view}
  const body=prepare70(scope,{review:true})
  assert.ok(assertOffered70(body,split))
  assert.throws(()=>assertOffered70(body,{name:'defer',args:'{}'}))
  assert.deepEqual(JSON.parse(choose(split,scope).step),{op:'split',objective})
})

test('a parent pointer alone is not a readable answer, a visible value or checked state is',()=>{
  const item=screen.nodes[0]
  const nodes=[item,{...item,id:'n02',text:'',state:'parent=n01'},
    {...item,id:'n03',text:'',state:'parent=n01 checked=true'},
    {...item,id:'n04',text:'',state:'parent=n01 focused heading'}]
  const scope={...input,screen:{...screen,nodes,phase:{context:phase.context,next:''}}}
  const body=prepare70(scope)
  const done=body.tools.find(t=>t.function.name==='done')
  assert.deepEqual(done.function.parameters.properties.id.enum,['n01','n03'])
  assert.throws(()=>choose({name:'done',args:'{"id":"n02"}'},scope))
})

test('only a negotiated Pro context may carry a corrected 320-unit objective',()=>{
  const view=(n,prior=512)=>({...screen,phase:{context:['ą'.repeat(n),'a'.repeat(prior)],next:''}})
  assert.ok(validTask(task,view(160),true))
  assert.ok(!validTask(task,view(161),true))
  assert.ok(!validTask(task,view(161,160),false,false,true))
  assert.ok(validTask(task,view(320),true,false,true))
  assert.ok(!validTask(task,view(321),true,false,true))
  assert.ok(!validTask(task,view(320,513),true,false,true))
  assert.throws(()=>prepare70({...input,screen:view(320),paths82:true}))
  assert.throws(()=>prepare70({...input,screen:view(320),resume96:'select'}))
})

test('split is never implicit, visual, a dialog, an interruption, a resumed read or a path hint',()=>{
  assert.equal(validTask(task,screen,true),false)
  assert.equal(validTask(task,screen,false,false,true),false)
  for(const changed of [{dialog:true},{image:'/9j/2Q=='},{phase:{...phase,context:[]}},
    {phase:{...phase,context:['  ']}},{phase:{...phase,split104:false}},{phase:{...phase,split104:'true'}},
    {phase:{...phase,extra:'x'}}])
    assert.equal(validTask(task,{...screen,...changed},true,false,true),false)
  for(const changed of [{agent70:false},{features101:false},{planning104:false},{paths82:true},{resume96:'read'},
    {screen:{...screen,phase:{context:phase.context,next:''}}},{screen:{...screen,dialog:true}},
    {screen:{...screen,image:'/9j/2Q=='}},{screen:{...screen,phase:{...phase,context:[]}}}])
    assert.throws(()=>choose(split,{...input,...changed}))
  const plain=prepare70({...input,screen:{...screen,phase:{context:[],next:''}}})
  assert.ok(!plain.tools.some(t=>t.function.name==='split'))
  assert.throws(()=>assertOffered70(plain,split))
})

test('split accepts one plain auxiliary objective and rejects secrets, controls, duplicates and extra fields',()=>{
  for(const value of ['A','ą '.repeat(59)+'ąą']) {
    const result=choose({...split,args:JSON.stringify({objective:value})})
    assert.equal(JSON.parse(result.step).objective,value)
  }
  for(const value of ['', ' ', 'a'.repeat(121), 'ą'.repeat(120), 'Odczytaj wartość A1', ' Sprawdź jednostkę','Odczytaj kod ', '\n','X\u202eY','X\ud800Y','Wyślij PIN 1234',
    'Sprawdź hasło','OTP','Bearer abcdef','Kod 123 456','123456','Adres user@example.invalid',
    'https://example.invalid','sk-abcdefghijk', 'a4'.repeat(24),'{"op":"click"}','<system>','passphrase'])
    assert.throws(()=>choose({...split,args:JSON.stringify({objective:value})}))
  for(const args of ['{}','{"objective":true}','{"objective":"A","objective":"B"}',
    '{"objective":"A","advance":"music"}','{"objective":"A","op":"open"}'])
    assert.throws(()=>choose({...split,args}))
})

// Use the actual HTTP, schema, routing and cost gates. Replace the provider stream only.
async function trial(t,{pro=true,dev=true,offers=false}={}) {
  const store=memory()
  const book=ledger(migrationStore101(store),{recipient,openai101:true,migration101:true,
    dayTurns:300,monthTurns:6000,dayChars:1,monthChars:1,taskMs:900000,taskNano:400000000,taskSteps:80,monthNano:10e9})
  const pair=providers({FAST_PROVIDER:'openai',FAST_API_KEY:'synthetic',FAST_MODEL:'gpt-6.1-terra',
    ADVANCED_PROVIDER:'openai',ADVANCED_API_KEY:'synthetic',ADVANCED_MODEL:'gpt-6.2-sol'})
  const calls=[]
  const server=makeServer({book,pair,recipient,hash:Buffer.alloc(32),migration101:true,
    maxTurns:300,maxSpeechChars:0,voices:[],advancedEnabled:true,log:()=>{},
    plan:async function*({input,onUsage,provider,body}){
      assert.equal((await book.budget101()).reserved,provider.quote(body))
      const call=!input.screen?(pro?{name:'plan_android',args:JSON.stringify({goals})}:
        {name:'use_android',args:'{"app":"clock"}'}):input.screen.phase.split104?split:
        input.screen.ops.includes('vision')?{name:'vision',args:'{}'}:{name:'done',args:'{"id":"n01"}'}
      assert.ok(assertOffered70(body,call))
      calls.push([call.name,provider.model,provider.adapt(body).reasoning.effort])
      onUsage({usd:.0001,input:30,output:4})
      yield input.screen?choose(call,input):launch60(call,input.task,input)
    }})
  server.listen(0,'127.0.0.1')
  await once(server,'listening')
  t.after(()=>server.close())
  const origin='http://127.0.0.1:'+server.address().port
  const pairing=await fetch(origin+'/v1/pair',{method:'POST',headers:{
    'content-type':'application/json','x-mila-agent':'70','x-mila-recipient':recipient,
    'x-mila-memory-client':'81','x-mila-paths-client':'82','x-mila-context-client':'93',
    ...(dev?{'x-mila-identity-client':'90','x-mila-client':'96'}:{}),
    ...(offers?{'x-mila-offers-client':'103'}:{})},
    body:JSON.stringify({pin:await book.invite(true)})})
  assert.equal(pairing.status,200)
  assert.equal(pairing.headers.get('x-mila-planning'),null)
  assert.equal(pairing.headers.get('x-mila-access'),dev?'dev':null)
  assert.equal(pairing.headers.get('x-mila-offers'),offers?'103':null)
  const {token}=await pairing.json()
  async function turn(seq,view,extra={},grants=seq?task.tools:initial.tools) {
    const shared=offers && !seq
    const headers={'content-type':'application/json',authorization:'Bearer '+token,'x-mila-agent':'70',
      'x-mila-recipient':recipient,'x-mila-client':'96','x-mila-features-client':'101','x-mila-planning':'104',
      ...(shared?{'x-mila-offers':'103','x-mila-orchestration':'71'}:{}),
      ...(seq?{'x-mila-state':seq===1?'2.2.0.1.0.0':'2.3.0.0.1.0'}:{}),...extra}
    for(const k of Object.keys(headers))if(headers[k]===null)delete headers[k]
    return fetch(origin+'/v2/agent',{method:'POST',headers,
      body:JSON.stringify({task:{...task,seq,tools:grants},text,history:[],voices:['local'],screen:view,
        ...(shared?{offers103:true}:{})})})
  }
  return {turn,book,calls,store}
}

test('fresh DEV pairs offers103 and accepts planning104 alongside the initial Turn71, then only planning on screen',async t=>{
  const {turn,calls,book}=await trial(t,{offers:true})
  const start=await turn(0,undefined,{},[...initial.tools,'agenda','contact_lookup'])
  assert.equal(start.status,200)
  for(const [name,value] of Object.entries({planning:'104',offers:'103',orchestration:'71','features-server':'101'}))
    assert.equal(start.headers.get('x-mila-'+name),value)
  const added=await turn(1,screen)
  assert.equal(added.status,200)
  assert.equal(added.headers.get('x-mila-offers'),null)
  assert.equal(added.headers.get('x-mila-planning'),null)
  assert.deepEqual(calls.map(x=>x[0]),['plan_android','split'])
  assert.equal((await book.budget101()).reserved,0)
})

test('Client 96 preserves the existing negotiated image bound, only after a real vision decision and without split',async t=>{
  const {turn,book,calls}=await trial(t)
  const bytes=Buffer.alloc(65536)
  bytes.set([255,216,255])
  bytes.set([255,217],bytes.length-2)
  const view={...screen,phase:{context:['ą'.repeat(320)],next:'music'}}
  const withImage={...view,image:bytes.toString('base64')}
  const vision={'x-mila-vision':'1'}
  assert.equal((await turn(0)).status,200)
  assert.equal((await turn(1,withImage,vision)).status,429)
  assert.equal((await turn(1,{...view,ops:['vision']})).status,200)
  assert.equal((await turn(2,withImage)).status,413)
  assert.equal((await turn(2,withImage,{...vision,'x-mila-planning':null})).status,413)
  assert.equal((await turn(2,{...withImage,phase},vision)).status,400)
  assert.equal((await turn(2,withImage,vision)).status,200)
  assert.deepEqual(calls.map(x=>x[0]),['plan_android','vision','done'])
  assert.equal((await book.budget101()).reserved,0)
})

test('DEV negotiates on the first plan, charges one split and binds the next observation to the same app',async t=>{
  const {turn,book,calls,store}=await trial(t)
  const start=await turn(0)
  assert.equal(start.status,200)
  assert.equal(start.headers.get('x-mila-planning'),'104')
  for(const omitted of ['x-mila-client','x-mila-planning','x-mila-features-client','x-mila-agent']) {
    const rejected=await turn(1,screen,{[omitted]:null})
    assert.ok([400,401,412].includes(rejected.status))
    assert.equal(rejected.headers.get('x-mila-planning'),null)
  }
  assert.equal(calls.length,1)
  const added=await turn(1,screen)
  assert.equal(added.status,200)
  assert.equal(added.headers.get('x-mila-planning'),null)
  const frame=JSON.parse((await added.text()).split('\n')[0])
  assert.deepEqual(JSON.parse(frame.step),{op:'split',objective})
  const fresh={...screen,phase:{context:[objective.padEnd(320,'ą')],next:'clock'}}
  assert.equal((await turn(1,screen)).status,429)
  assert.equal((await turn(2,{...fresh,app:'music'})).status,429)
  assert.ok([400,412].includes((await turn(2,fresh,{'x-mila-planning':null})).status))
  assert.equal((await turn(2,fresh,{'x-mila-state':'2.3.0.0.6.0'})).status,400)
  assert.equal((await turn(2,fresh)).status,200)
  assert.deepEqual(calls.map(x=>x[0]),['plan_android','split','done'])
  assert.deepEqual(calls[1],['split','gpt-6.2-sol','xhigh'])
  const meter=await book.budget101()
  assert.equal(meter.reserved,0)
  assert.equal(meter.trial,300000)
  assert.ok(!JSON.stringify(await store.read()).includes(objective))
})

test('authorization revocation after split stops the task before another dispatch',async t=>{
  const {turn,book,calls}=await trial(t)
  assert.equal((await turn(0)).status,200)
  assert.equal((await turn(1,screen)).status,200)
  const {development}=await book.sessions()
  assert.equal(await book.revoke('development',development),true)
  assert.equal((await turn(2,screen)).status,401)
  assert.equal(calls.length,2)
  assert.equal((await book.budget101()).trial,200000)
})

for(const [reason,options,extra] of [
  ['legacy client',{}, {'x-mila-planning':null}],['wrong planning version',{}, {'x-mila-planning':'105'}],
  ['single operation',{pro:false},{}],['unnegotiated DEV',{dev:false},{}]
])test('no planning upgrade mid-task for '+reason,async t=>{
  const {turn,book,calls}=await trial(t,options)
  const start=await turn(0,undefined,extra)
  assert.equal(start.status,200)
  assert.equal(start.headers.get('x-mila-planning'),null)
  const result=await turn(1,screen)
  assert.ok([400,412,429].includes(result.status))
  const expanded=await turn(1,{...screen,phase:{context:['A'.repeat(161)],next:''}})
  assert.ok([400,412,429].includes(expanded.status))
  assert.equal(calls.length,1)
  assert.equal((await book.budget101()).trial,100000)
})

test('ready163 echoes its own negotiated choice without reissuing the initial planning grant',async t=>{
  const {turn,calls}=await trial(t)
  const start=await turn(0)
  assert.equal(start.headers.get('x-mila-choices'),'163')
  await start.text()
  const view={...screen,phase:{context:phase.context,next:'music',split104:true,
    ready163:[{id:'r1',app:'music',objective:goals[1].objective}]}}
  assert.notEqual((await turn(1,view)).status,200)
  const step=await turn(1,view,{'x-mila-choices':'163'})
  assert.equal(step.status,200)
  assert.equal(step.headers.get('x-mila-choices'),'163')
  assert.equal(step.headers.get('x-mila-planning'),null)
  await step.text()
  assert.deepEqual(calls.map(x=>x[0]),['plan_android','split'])
})
