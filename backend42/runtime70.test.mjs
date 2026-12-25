import {test} from 'node:test'
import assert from 'node:assert/strict'
import {once} from 'node:events'
import {createHash,randomBytes} from 'node:crypto'
import {memory,ledger} from './ledger.mjs'
import {providers} from './providers.mjs'
import {makeServer} from './server.mjs'
import {route70,state70,recipient70} from './runtime70.mjs'
import {prepare70} from './plan.mjs'

const caps={dayTurns:4,monthTurns:6,dayChars:5,monthChars:6,monthNano:40000000,taskNano:20000000}
const task={id:'a'.repeat(32),seq:0,tools:['agenda']}
const body={text:'Dwa odczyty.',history:[],voices:['local'],task}
const pair=providers({QWEN_API_KEY:'synthetic',ADVANCED_PROVIDER:'qwen',ADVANCED_MODEL:'test-review',
  ADVANCED_API_KEY:'synthetic-2',ADVANCED_ENDPOINT:'https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1/chat/completions',
  ADVANCED_APPROVED_ORIGIN:'https://ap-southeast-1.maas.qwencloudapi.com',ADVANCED_INPUT_NANO:'175',ADVANCED_OUTPUT_NANO:'500'})

test('same receipt, new charge, no extra task or duplicate correction', async()=>{
  const store=memory(),book=ledger(store,caps)
  const ticket=await book.reserve('owner','turn',1,task,900)
  const usage={usd:3e-7,input:2,output:1}
  const final=await book.review('owner',ticket,usage,800)
  assert.ok(final)
  assert.equal(await book.review('owner',{...ticket,closed:false},usage,800),false)
  assert.equal(await book.finish(ticket,usage),false)
  assert.equal(await book.finish(final,usage),true)
  assert.equal(await book.reserve('owner','turn',1,task,900),false)
  const {day}= (await store.read()).value
  assert.deepEqual([day.tasks,day.turns,day.reviews,day.nanoUsd,day.heldNano,day.missing],[1,2,1,600,0,0])
})

test('routing is independent of sequence and execution profile, never downgrades missing features',()=>{
  const input={task:{...task,seq:7},screen:{app:'clock'},agent70:true}
  const options={input,pair,enabled:true,body:{messages:[{role:'user',content:'Cel.'}]}}
  assert.equal(route70(options).provider,pair.fast)
  assert.equal(route70({...options,progress:state70('1.2.1.1.0.0')}).provider,pair.advanced)
  assert.throws(()=>state70('1.0.0.0.8.0'))
  assert.throws(()=>route70({...options,enabled:false,body:{messages:[],response_format:{type:'unknown'},tools:[],other:1},
    pair:{fast:{supports:()=>false}}}))
  const legacy=prepare70(body)
  assert.ok(!legacy.tools.some(t=>t.function.name==='read_sequence'))
})

async function request(t,actions,limit=4,headers={'X-Mila-Agent':'70'},data=body,development=false){
  const originFetch=globalThis.fetch
  const calls=[],store=memory(),book=ledger(store,{...caps,dayTurns:limit})
  const owner=randomBytes(32).toString('base64url'),hash=createHash('sha256').update(owner).digest()
  const bearer=development?await book.exchange(await book.invite(true)):owner
  t.mock.method(globalThis,'fetch',async(url,opts)=>{
    calls.push(JSON.parse(opts.body))
    const [name,args]=actions.shift()
    const delta={tool_calls:[{index:0,type:'function',id:'mock',function:{name,arguments:JSON.stringify(args)}}]}
    const packets=[{choices:[{index:0,delta,finish_reason:null}]},{choices:[{index:0,delta:{},finish_reason:'tool_calls'}]},
      {choices:[],usage:{prompt_tokens:100,completion_tokens:10,total_tokens:110}}]
    return new Response(packets.map(o=>'data: '+JSON.stringify(o)+'\n\n').join('')+'data: [DONE]\n\n',
      {headers:{'Content-Type':'text/event-stream'}})
  })
  const gateway=makeServer({hash,pair,book,maxTurns:4,maxSpeechChars:0,voices:[],advancedEnabled:true,log:()=>{}})
  gateway.listen(0,'127.0.0.1')
  await once(gateway,'listening')
  t.after(()=>{gateway.closeAllConnections();gateway.close()})
  const post=async(input,extra={})=>{
    const res=await originFetch('http://127.0.0.1:'+gateway.address().port+'/v2/turn',{method:'POST',
      headers:{...headers,...extra,Authorization:'Bearer '+bearer,'Content-Type':'application/json'},body:JSON.stringify(input)})
    return {res,calls,text:await res.text(),day:(await store.read()).value.day,post}
  }
  return post(data)
}
const review=['request_review',{reason:'uncertain'}],series=['read_sequence',{steps:['now.battery','agenda.today']}]
test('loopback Fast to Advanced exposes one granted bundle, no internal decision',async t=>{
  const {res,calls,text,day}=await request(t,[review,series])
  assert.equal(res.status,200)
  assert.equal(res.headers.get('x-mila-agent'),'70')
  assert.deepEqual(calls.map(c=>c.model),[pair.fast.model,pair.advanced.model])
  assert.deepEqual(calls[0].messages.slice(1),calls[1].messages.slice(1))
  assert.ok(!calls[1].tools.some(t=>t.function.name==='request_review'))
  assert.equal(text,'{"type":"bundle","steps":"now.battery,agenda.today"}\n{"type":"done"}\n')
  assert.deepEqual([day.tasks,day.turns,day.missing,day.heldNano],[1,2,0,0])
})
test('budget veto accounts for Fast and dispatches no tool or second call',async t=>{
  const {res,calls,day,text}=await request(t,[review,series],1)
  assert.equal(res.status,429)
  assert.equal(calls.length,1)
  assert.equal(day.heldNano,0)
  assert.ok(!text.includes('bundle'))
})
test('no legacy upgrade and no out of scope activity',async t=>{
  const {res,calls}=await request(t,[series],4,{})
  assert.equal(res.headers.get('x-mila-agent'),null)
  assert.notEqual(res.status,200)
  assert.equal(calls.length,1)
})
test('no cross-grant sequence',async t=>{
  const {res,calls}=await request(t,[['read_sequence',{steps:['now.battery','notifications.all']}]])
  assert.notEqual(res.status,200)
  assert.equal(calls.length,1)
})

test('lost review acknowledgement cannot settle Fast twice or erase the new hold',async()=>{
  const inner=memory()
  let lost=false
  const store={read:inner.read,async write(...args){
    const wrote=await inner.write(...args)
    if (wrote && lost) throw Error('ack lost')
    return wrote
  }}
  const book=ledger(store,caps)
  const ticket=await book.reserve('owner','turn',1,task,900)
  const snapshot={...ticket},usage={usd:3e-7,input:2,output:1}
  lost=true
  await assert.rejects(book.review('owner',ticket,usage,800))
  lost=false
  assert.equal(await book.finish(ticket,usage),false)
  assert.equal(await book.finish(snapshot,usage),false)
  const {day}=(await store.read()).value
  assert.deepEqual([day.nanoUsd,day.heldNano,day.missing],[300,800,1])
})

test('expiry and revoked pairing debit the work but release no result',async()=>{
  for (const expiry of [true,false]){
    let now=Date.now()
    const store=memory(),book=ledger(store,{...caps,taskMs:10000},()=>now)
    const pair=async()=>book.authorize(await book.exchange(await book.invite()))
    const phone=await pair()
    const first=await book.reserve(phone,'turn',1,task,900)
    const usage={usd:3e-7,input:2,output:1}
    const final=await book.review(phone,first,usage,800)
    if (expiry) now+=10001
    else await pair()
    assert.equal(await book.finish(final,{...usage,continueControl:true}),false)
    const {day,work}=(await store.read()).value
    assert.deepEqual([day.nanoUsd,day.heldNano,day.missing],[600,0,0])
    assert.equal(work[first.taskKey].ready,false)
  }
})
test('recipient migration requires disclosure, another pairing and a non-legacy endpoint',async t=>{
  const fast={kind:'compatible',endpoint:'https://example.invalid/chat/completions'}
  assert.throws(()=>recipient70(fast,{}))
  const recipient=recipient70(fast,{AI_RECIPIENT:'Drugi operator',AI_REGION:'Europa'})
  assert.equal(recipient70(pair.fast,{}),'qwen-sg')
  const store=memory(),book=ledger(store,{...caps,recipient}),original=ledger(store,caps)
  const previous=await original.exchange(await original.invite())
  assert.equal(await book.authorize(previous),false)
  const pin=await book.invite()
  const hash=createHash('sha256').update(randomBytes(32)).digest()
  let calls=0
  const gateway=makeServer({hash,book,recipient,pair:{fast:{...fast,supports:()=>true,reserve:100}},maxTurns:4,maxSpeechChars:0,voices:[],log:()=>{},
    plan:async function*({onUsage}){calls++;onUsage({usd:0,input:1,output:1});yield {type:'refuse'}}})
  gateway.listen(0,'127.0.0.1')
  await once(gateway,'listening')
  t.after(()=>{gateway.closeAllConnections();gateway.close()})
  const url='http://127.0.0.1:'+gateway.address().port
  const post=(path,input,headers={})=>fetch(url+path,{method:'POST',
    headers:{'Content-Type':'application/json','X-Mila-Agent':'70',...headers},body:JSON.stringify(input)})
  const challenge=await post('/v1/pair',{pin})
  assert.equal(challenge.status,412)
  assert.equal(challenge.headers.get('x-mila-recipient'),recipient)
  const grant={'X-Mila-Recipient':recipient}
  const {token}=await (await post('/v1/pair',{pin},grant)).json()
  assert.ok(await book.authorize(token))
  assert.equal(await original.authorize(token),false)
  const auth={Authorization:'Bearer '+token}
  assert.equal((await post('/v2/turn',body,auth)).status,412)
  assert.equal((await post('/v2/agent',body,auth)).status,412)
  assert.equal((await post('/v2/agent',body,{...auth,...grant})).status,200)
  assert.equal(calls,1)
})
test('one authorized graph repair, handoff across two windows and a blocked repeat',async t=>{
  const apps=['app_clock','app_calendar']
  const first={id:'a',app:'clock',objective:'Pierwszy odczyt',dependsOn:[]}
  const second={id:'b',app:'calendar',objective:'Drugi odczyt',dependsOn:['a']}
  const invalid=['plan_android',{goals:[{...first,dependsOn:['b']},second]}]
  const valid=['plan_android',{goals:[first,second]}]
  const done=['done',{id:'n01'}]
  const start={...body,task:{...task,tools:[...apps,'control61']}}
  const step=(seq,app,context,next)=>({...body,task:{...task,seq,tools:apps},
    screen:{app,dialog:false,ops:[],image:'',trail:[],phase:{context,next},
      nodes:[{id:'n01',role:'TextView',text:'Fikcyjna informacja',state:'',box:[1,2,100,210],ops:[]}]}})
  const {post,text,calls}=await request(t,[invalid,valid,done,done],5,{'X-Mila-Agent':'70'},start,true)
  const frame=reply=>JSON.parse(reply.split('\n')[0])
  assert.equal(frame(text).type,'navigate')
  assert.equal(calls.length,2)
  assert.ok(!JSON.stringify(calls[1].messages).includes('Pierwszy odczyt'))
  const a=await post(step(1,'clock',[first.objective],'calendar'),{'X-Mila-State':'1.2.0.0.0.0'})
  assert.equal(JSON.parse(frame(a.text).step).advance,'calendar')
  const last=step(2,'calendar',[second.objective,'a — fikcyjny dowód'],'')
  const b=await post(last,{'X-Mila-State':'1.1.1.1.0.0'})
  assert.equal(JSON.parse(frame(b.text).step).op,'done')
  assert.equal(calls[3].model,pair.advanced.model)
  assert.ok(JSON.stringify(calls[3].messages).includes('a — fikcyjny dowód'))
  assert.deepEqual([b.day.tasks,b.day.turns,b.day.screenCalls,b.day.reviews],[1,4,2,1])
  assert.notEqual((await post(last)).res.status,200)
  assert.equal(calls.length,4)
})
test('reservation closing after the deadline never authorizes a provider send',async()=>{
  let now=Date.now(),advance=false
  const inner=memory()
  const store={read:inner.read,async write(...args){
    const wrote=await inner.write(...args)
    if (advance) now+=11000
    return wrote
  }}
  const book=ledger(store,{...caps,taskMs:10000},()=>now)
  const ticket=await book.reserve('owner','turn',1,task,900)
  assert.ok(book.active(ticket))
  advance=true
  const revised=await book.review('owner',ticket,{usd:3e-7,input:2,output:1},800)
  assert.ok(revised)
  assert.equal(book.active(revised),false)
  assert.equal(book.active(ticket),false)
})
test('unavailable notification categories are not advertised, direct evidence precedes navigation',()=>{
  const input={...body,agent70:true,noMissed70:true,task:{...task,tools:['notifications','app_clock','control61']}}
  const tools=prepare70(input).tools.map(t=>t.function)
  const granted=name=>tools.find(t=>t.name===name).parameters.properties
  assert.ok(!granted('notifications').mode.enum.includes('calls'))
  assert.ok(!granted('read_sequence').steps.items.enum.includes('notifications.calls'))
  assert.ok(tools.findIndex(t=>t.name==='read_phone') < tools.findIndex(t=>t.name==='use_android'))
})

test('lack of progress changes the recommended method without widening the screen offer',()=>{
  const data={...body,agent70:true,task:{...task,seq:1,tools:['app_clock']},
    screen:{app:'clock',dialog:false,ops:['vision'],image:'',trail:[],phase:{context:[],next:''},
      nodes:[{id:'n01',role:'Button',text:'Fikcyjna funkcja',state:'',box:[1,2,100,210],ops:['click']}]}}
  const names=i=>prepare70(i).tools.map(t=>t.function.name)
  const initial=names(data),retry=names({...data,progress70:state70('1.1.0.1.0.0')})
  assert.deepEqual(new Set(initial),new Set(retry))
  assert.ok(initial.indexOf('click') < initial.indexOf('vision'))
  assert.ok(retry.indexOf('vision') < retry.indexOf('click'))
})
