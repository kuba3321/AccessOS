import {test} from 'node:test'
import assert from 'node:assert/strict'
import {once} from 'node:events'
import {ledger,memory} from './ledger.mjs'
import {makeServer} from './server.mjs'
import {agentPlan} from './plan.mjs'
import {providers} from './providers.mjs'

const caps={dayTurns:12,monthTurns:12,dayChars:100,monthChars:100}
const agreement={'X-Mila-Agent':'70','X-Mila-Memory-Client':'81','X-Mila-Identity-Client':'90','X-Mila-Context-Client':'93'}
const headers={'X-Mila-Agent':'70','X-Mila-Memory':'81','X-Mila-Orchestration':'71','X-Mila-Context':'93','X-Mila-Selection':'person'}
const input={text:'Przypomnij wybrany wpis.',memory81:'single',context93:'selected',history:[],voices:['local'],
  task:{id:'a'.repeat(32),seq:0,tools:[]}}
const omit=(obj,key)=>Object.fromEntries(Object.entries(obj).filter(([k])=>k!==key))

async function fixture(t,recipient='qwen-sg') {
  const calls=[], logs=[],store=memory(),book=ledger(store,{...caps,recipient})
  const pair=providers({FAST_PROVIDER:'compatible',FAST_API_KEY:'synthetic',FAST_MODEL:'local',
    FAST_ENDPOINT:'https://example.invalid/chat/completions',FAST_APPROVED_ORIGIN:'https://example.invalid',
    FAST_INPUT_NANO:'150',FAST_OUTPUT_NANO:'470'})
  let reply=['recall_selected',{}]
  const fetchImpl=async(_,options)=>{
    calls.push(JSON.parse(options.body))
    const say=typeof reply==='string'
    const delta=say?{content:reply}:{tool_calls:[{index:0,type:'function',id:'local',
      function:{name:reply[0],arguments:JSON.stringify(reply[1])}}]}
    const packets=[{choices:[{index:0,delta,finish_reason:null}]},
      {choices:[{index:0,delta:{},finish_reason:say?'stop':'tool_calls'}]},
      {choices:[],usage:{prompt_tokens:100,completion_tokens:10,total_tokens:110}}]
    return new Response(packets.map(o=>'data: '+JSON.stringify(o)+'\n\n').join('')+'data: [DONE]\n\n',
      {headers:{'Content-Type':'text/event-stream'}})
  }
  const server=makeServer({hash:Buffer.alloc(32),recipient,book,pair,maxTurns:12,maxSpeechChars:0,voices:[],
    plan:options=>agentPlan({...options,fetchImpl}),turn:()=>{throw Error('wrong route')},
    speech:()=>{throw Error('wrong route')},log:v=>logs.push(v)})
  server.listen(0,'127.0.0.1')
  await once(server,'listening')
  t.after(()=>{server.closeAllConnections();server.close()})
  const post=(path,data,extra)=>fetch('http://127.0.0.1:'+server.address().port+path,{method:'POST',
    headers:{...extra,'Content-Type':'application/json','X-Mila-Recipient':recipient},body:JSON.stringify(data)})
  const enroll=async(dev=false,consent=agreement)=>{
    const res=await post('/v1/pair',{pin:await book.invite(dev)},consent)
    assert.equal(res.status,200)
    const {token}=await res.json()
    const turn=async(body=input,h=headers,path=recipient==='qwen-sg'?'/v2/turn':'/v2/agent')=>{
      const response=await post(path,body,{...h,Authorization:'Bearer '+token})
      return {response,text:await response.text()}
    }
    return {handshake:res.headers,turn,token}
  }
  return {enroll,book,store,logs,calls,setReply:v=>{reply=v}}
}

test('93 needs 70, 81 and 90 at pairing, persists across restart and never follows a replacement',async t=>{
  const {enroll,store,calls}=await fixture(t)
  for(const dev of [false,true]){
    const {handshake,token}=await enroll(dev)
    assert.equal(handshake.get('x-mila-context'),'93')
    const restarted=ledger(store,caps)
    const who=await restarted.authorize(token)
    const options={memory81:'single',context93:true}
    const begin=(device,flags=options)=>restarted.reserve(device,'turn',1,input.task,100,null,input.text,flags)
    for(const flags of [{context93:true},{...options,advanced:true},{...options,memory81:'lookup'}])
      assert.equal(await begin(who,flags),false)
    const ticket=await begin(who)
    assert.ok(ticket)
    const usage={usd:0,input:1,output:1}
    assert.equal(await restarted.review(who,ticket,usage,100),false)
    await restarted.finish(ticket,{...usage,continueControl:true},{continuation:'ask',proof:'a'})
    assert.ok(!(await store.read()).value.work[ticket.taskKey].ready)
    for(const key of Object.keys(agreement)){
      const old=await enroll(dev,omit(agreement,key))
      assert.equal(old.handshake.get('x-mila-context'),null)
      assert.ok([403,429].includes((await old.turn()).response.status))
    }
    assert.equal(await begin(who),false)
    assert.equal(await begin('owner'),false)
  }
  assert.equal(calls.length,0)
})

test('93 binds the chosen local kind to one read-only operation and neither logs nor stores the selection',async t=>{
  for(const recipient of ['qwen-sg','another']){
    const {enroll,calls,logs,store}=await fixture(t,recipient)
    const {turn,token}=await enroll(true,{...agreement,'X-Mila-Paths-Client':'82'})
    for(const [i,kind] of ['person','place','device','fact'].entries()){
      const data={...input,task:{...input.task,id:String(i).repeat(32)}}
      const {response,text}=await turn(data,{...headers,'X-Mila-Selection':kind})
      assert.equal(response.status,200)
      assert.equal(response.headers.get('x-mila-context'),'93')
      assert.equal(response.headers.get('x-mila-memory'),'81')
      assert.equal(response.headers.get('x-mila-paths'),null)
      assert.equal(text,'{"type":"memory","value":"selected|'+kind+'||"}\n{"type":"done"}\n')
      const offer=calls.at(-1)
      assert.deepEqual(offer.tools.map(t=>t.function.name).sort(),['recall_selected','refuse'])
      assert.deepEqual(offer.tools[0].function.parameters.properties,{})
      assert.deepEqual(offer.messages.slice(1),[{role:'user',content:input.text}])
      assert.ok(offer.messages[0].content.includes(kind))
      assert.ok(!JSON.stringify(offer).includes(token) && !JSON.stringify(offer).includes(data.task.id))
      const serialized=JSON.stringify([logs,(await store.read()).value])
      for(const value of [input.text,token,'"'+kind+'"'])assert.ok(!serialized.includes(value))
      assert.notEqual((await turn(data)).response.status,200)
      assert.equal(calls.length,i+1)
    }
  }
})

test('93 rejects incomplete, mixed and private input before provider transport or debit',async t=>{
  const {enroll,calls,store}=await fixture(t)
  const {turn}=await enroll()
  for(const h of [omit(headers,'X-Mila-Selection'),omit(headers,'X-Mila-Context'),omit(headers,'X-Mila-Agent'),
    omit(headers,'X-Mila-Memory'),omit(headers,'X-Mila-Orchestration'),{...headers,'X-Mila-Context':'92'},
    ...['','Person','person, person','person|alias','https://example.invalid','slow-fast','any'].map(v=>({...headers,'X-Mila-Selection':v})),
    ...['Paths','Targets','Links','State','Restrictions','Vision'].map(key=>({...headers,['X-Mila-'+key]:'1'}))]){
    assert.equal((await turn(input,h)).response.status,400)
  }
  for(const extra of [{context93:false},{context93:'place'},{context93:undefined},{selection93:'person'},
    {entry:'Nazwa'},{memory81:'lookup'},{memory81:undefined},{text:'Zapisz PIN próbny.'},
    {history:[{user:'Dawny cel.',answer:'Wynik.'}]},{voices:['local','ola']},{canResume:true},{daily:true},
    {task:{...input.task,tools:['agenda']}},{task:{...input.task,seq:1}},{screen:{}},{follow:{}}]){
    assert.equal((await turn({...input,...extra})).response.status,400)
  }
  for(const path of ['/v1/turn','/v1/speech'])assert.equal((await turn(input,headers,path)).response.status,400)
  assert.equal(calls.length,0)
  assert.equal((await store.read()).value.day,undefined)
})

test('a provider cannot invent a selector, write a record, switch to a general search or speak its content',async t=>{
  const {enroll,setReply,calls}=await fixture(t)
  const {turn}=await enroll()
  for(const [i,reply] of [['recall_selected',{id:'invented'}],['recall_local',{kind:'person',terms:['A'],related:''}],
    ['propose_local',{operation:'remove',kind:'device',name:'A',detail:''}],['request_review',{reason:'uncertain'}],
    'Treść wpisu.', ['refuse',{}]].entries()){
    setReply(reply)
    const {response,text}=await turn({...input,task:{...input.task,id:String(i).repeat(32)}})
    assert.equal(response.status,i<4?502:200)
    assert.equal(text,i<4?'':'{"type":"refuse"}\n{"type":"done"}\n')
  }
  assert.equal(calls.length,6)
})

test('pace only permits ordinary validated speech or refusal, never a memory lookup',async t=>{
  const {enroll,setReply,calls}=await fixture(t)
  const {turn}=await enroll()
  for(const [i,reply] of ['Liście są zielone.','Hasło to tajemnica.','Bateria ma 50 procent.',
    'recall_selected().',['recall_selected',{}],['refuse',{}]].entries()){
    const pace=['slow','normal','fast'][i%3]
    setReply(reply)
    const {response,text}=await turn({...input,text:'Jak wyglądają liście?',task:{...input.task,id:String(i).repeat(32)}},
      {...headers,'X-Mila-Selection':pace})
    assert.equal(response.status,i===4?502:200)
    assert.deepEqual(calls[i].tools.map(t=>t.function.name),['refuse'])
    assert.ok(calls[i].messages[0].content.includes(pace))
    if(i===0)assert.equal(text,'{"type":"say","text":"Liście są zielone."}\n{"type":"done"}\n')
    else assert.equal(text,i===4?'':'{"type":"refuse"}\n{"type":"done"}\n')
  }
})

test('93 has no effect on a later ordinary 81 request on the same connection',async t=>{
  const {enroll,calls,setReply}=await fixture(t)
  const {turn}=await enroll()
  assert.equal((await turn()).response.status,200)
  setReply(['recall_local',{kind:'device',terms:['lampka'],related:''}])
  const base={...omit(input,'context93'),task:{...input.task,id:'b'.repeat(32)},text:'Przypomnij nazwę lampki.'}
  const {response,text}=await turn(base,omit(omit(headers,'X-Mila-Selection'),'X-Mila-Context'))
  assert.equal(response.status,200)
  assert.equal(response.headers.get('x-mila-context'),null)
  assert.deepEqual(calls.at(-1).tools.map(t=>t.function.name).sort(),['propose_local','recall_local','refuse'])
  assert.equal(text,'{"type":"memory","value":"lookup|device|lampka|"}\n{"type":"done"}\n')
})

test('an older writer leaving the previous 93 marker cannot authorize the next 81 credential',async t=>{
  const {enroll,calls,store}=await fixture(t)
  await enroll()
  const prior=(await store.read()).value.phone93
  const {turn}=await enroll(false,omit(agreement,'X-Mila-Context-Client'))
  const {value,generation}=await store.read()
  value.phone93=prior
  assert.ok(await store.write(value,generation))
  assert.equal((await turn()).response.status,429)
  assert.equal(calls.length,0)
})
