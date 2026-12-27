import {test} from 'node:test'
import assert from 'node:assert/strict'
import {createHash,randomBytes} from 'node:crypto'
import {once} from 'node:events'
import {makeServer,settings} from './server.mjs'
import {ledger,memory} from './ledger.mjs'
import {migrationStore101} from './budget101.mjs'
import {openai101Recipient as recipient} from './runtime70.mjs'
import {assertOffered70,screenAction} from './capabilities.mjs'

const caps={recipient,openai101:true,migration101:true,owner105:true,dayTurns:300,monthTurns:6000,
  dayChars:1,monthChars:1,taskMs:900000,taskNano:400000000,taskSteps:80,monthNano:10e9}
const env={MIGRATION_101:'trial',FAST_API_KEY:'synthetic',FAST_PROVIDER:'openai',FAST_MODEL:'gpt-6.1-terra',
  ADVANCED_API_KEY:'synthetic',ADVANCED_PROVIDER:'openai',ADVANCED_MODEL:'gpt-6.2-sol',ADVANCED_ENABLED:'true',
  MAX_TURNS:'300',MAX_SPEECH_CHARS:'0',MONTH_CHARS:'300000',MONTH_TURNS:'6000',USAGE_BUCKET:'test105',
  DEVICE_TOKEN_SHA256:'2'.repeat(64),TRIAL_OWNER_SHA256:'3'.repeat(64),MODEL_MONTH_NANO:'10000000000'}
const base={'x-mila-agent':'70','x-mila-client':'96','x-mila-recipient':recipient,'x-mila-owner':'105'}
const pairing={...base,'x-mila-identity-client':'90'}
const headers={...base,'x-mila-features-client':'101'}
const app='app_x12345678_example'
const request=(id='a',tools=[app],seq=0)=>({text:'Odczytaj wskazanie.',history:[],voices:['local'],
  task:{id:id.repeat(32),seq,tools}})
const tab={id:'n01',role:'Tab',text:'Widok',state:'',box:[1,1,100,100],ops:['click']}
const view={app:app.slice(4),dialog:false,image:'',ops:['wait'],trail:[],phase:{context:[],next:''},nodes:[tab]}
const step=(screen=view,seq=1)=>({...request('a',[app],seq),screen})

async function fixture(t,{enabled=true,reply,store=memory()}={}) {
  const admin=randomBytes(32).toString('base64url')
  const book=ledger(migrationStore101(store),{...caps,owner105:enabled})
  const calls=[]
  const server=makeServer({...settings({...env,...(enabled?{OWNER_105:'enabled'}:{})}),book,
    hash:createHash('sha256').update(admin).digest(),log:()=>{},
    plan:async function*(options){
      const {provider,body,input,onUsage}=options
      assert.equal((await book.budget101()).reserved,provider.quote(body))
      calls.push(provider.adapt(body))
      onUsage({usd:.0001,input:30,output:4})
      if(reply)return yield* reply(options)
      if(!input.screen){
        if(!input.task.tools.length)yield {type:'say',text:'Cześć.'}
        else yield {type:'navigate',app:view.app}
      }else {
        const call={name:input.task.seq===1?'click':'done',args:'{"id":"n01"}'}
        assert.ok(assertOffered70(body,call))
        yield screenAction(call,input.screen,input.task,input)
      }
    }})
  server.listen(0,'127.0.0.1')
  await once(server,'listening')
  t.after(()=>server.close())
  const send=(path,body,token,extra={})=>fetch('http://127.0.0.1:'+server.address().port+path,{
    method:body===undefined?'GET':'POST',headers:{'content-type':'application/json',
      ...(token?{authorization:'Bearer '+token}:{}),...extra},body:body===null?undefined:JSON.stringify(body)})
  const invite=()=>send('/v1/invite',{owner:true},admin)
  const exchange=(pin,flags=pairing)=>send('/v1/pair',{pin,owner:true},null,flags)
  async function pair(){
    const issued=await invite()
    assert.equal(issued.status,200)
    const result=await exchange((await issued.json()).pin)
    assert.equal(result.status,200)
    assert.equal(result.headers.get('x-mila-access'),'owner')
    assert.equal(result.headers.get('x-mila-owner'),'105')
    assert.equal(result.headers.get('x-mila-identity'),'90')
    for(const name of ['memory','paths','offers','context','integrations'])
      assert.equal(result.headers.get('x-mila-'+name),null)
    return (await result.json()).token
  }
  const turn=(token,body,extra={})=>send('/v2/agent',body,token,{...headers,...extra})
  return {book,store,calls,admin,send,invite,exchange,pair,turn}
}

test('owner is off by default and cannot be enabled outside the OpenAI control deployment',async t=>{
  const {invite,book}=await fixture(t,{enabled:false})
  assert.equal((await invite()).status,403)
  assert.deepEqual(await book.sessions(),{paired:null,development:null})
  assert.throws(()=>settings({...env,OWNER_105:'yes'}))
  assert.throws(()=>settings({...env,OWNER_105:'enabled',MIGRATION_101:undefined,TRIAL_OWNER_SHA256:undefined}))
})

test('fresh explicit pairing only, never a DEV, Reader, ordinary or legacy credential',async t=>{
  const {send,invite,exchange,book,store}=await fixture(t)
  const dev=await book.exchangeProfile(await book.invite(true),true,false,true,false,true)
  const reader=await book.exchangeProfile(await book.invite(false,true),true,false,true,false,true)
  const before=await book.sessions()
  const {pin}=await (await invite()).json()
  assert.notEqual((await send('/v1/pair',{pin},null,pairing)).status,200)
  assert.notEqual((await exchange(pin,{...pairing,'x-mila-owner':'104'})).status,200)
  assert.notEqual((await exchange(pin,{...pairing,'x-mila-memory-client':'81'})).status,200)
  const paired=await exchange(pin)
  assert.equal(paired.status,200)
  const {token}=await paired.json()
  assert.equal((await exchange(pin)).status,401)
  assert.equal((await book.identify96(token)).access,'owner')
  assert.equal((await book.identify96(dev.token)).access,'dev')
  assert.equal((await book.identify96(reader.token)).access,'reader')
  assert.equal((await book.sessions()).paired,before.paired)
  assert.equal((await book.sessions()).development,before.development)
  assert.ok(!JSON.stringify(await store.read()).includes(token))
  assert.ok(!await book.authorize(token))
  assert.equal(await ledger(migrationStore101(store),{...caps,owner105:false}).identify96(token),null)
})

test('OWNER only gets current local readings or ordinary speech and one role-based view at a time',async t=>{
  const {pair,turn,calls,book}=await fixture(t)
  const token=await pair()
  const neutral=await turn(token,request('b',[]))
  assert.equal(neutral.status,200)
  assert.equal(neutral.headers.get('x-mila-access'),'owner')
  assert.equal(neutral.headers.get('x-mila-owner'),'105')
  assert.equal(neutral.headers.get('x-mila-recipient'),recipient)
  assert.match(await neutral.text(),/Cześć/)
  const tools=body=>body.tools.map(t=>t.name).sort()
  assert.deepEqual(tools(calls[0]),['end_conversation','read_phone','refuse'])
  const phone=calls[0].tools.find(t=>t.name==='read_phone').parameters.properties.steps.items.enum
  const readings='battery charging storage date time model android supply saver wifi network internet airplane ring media bluetooth outputs microphone connection'
  assert.deepEqual(phone.slice().sort(),readings.split(' ').map(key=>'now.'+key).sort())
  const rules=calls[0].input[0].content
  assert.ok(rules.includes('read_phone') && !/give_advice|SYSTEM_PROMPT|Gest to|MCP|OCR|\bfirst\b|\blast\b/.test(rules))
  assert.equal((await turn(token,request())).status,200)
  assert.deepEqual(tools(calls[1]),['end_conversation','read_phone','refuse','use_android'])
  assert.equal((await turn(token,step(),{'x-mila-state':'1.1.0.1.0.0'})).status,200)
  assert.deepEqual(tools(calls[2]),['abort','click','done','wait'])
  assert.ok(!/Gest to|MCP|OCR/.test(calls[2].input[0].content))
  assert.equal((await turn(token,step({...view,nodes:[{...tab,ops:[],state:'selected'}]},2))).status,200)
  assert.equal((await turn(token,step(view,3))).status,429)
  assert.equal(calls.length,4)
  assert.equal((await book.budget101()).trial,400000)
  assert.equal((await book.budget101()).reserved,0)
  assert.equal((await book.budget101()).advancedCalls,0)
})

test('owner can keep searching a public list after verified progress only',async t=>{
  const {pair,turn,calls}=await fixture(t,{reply:async function*({input,body}) {
    if(!input.screen)return yield {type:'navigate',app:view.app}
    const call={name:'down',args:'{"id":"n01"}'}
    assert.ok(assertOffered70(body,call))
    yield screenAction(call,input.screen,input.task,input)
  }})
  const token=await pair()
  assert.equal((await turn(token,request())).status,200)
  const list={...tab,role:'ScrollView',text:'',ops:['down']}
  const row={...tab,id:'n02',role:'TextView',text:'A',ops:[]}
  assert.equal((await turn(token,step({...view,nodes:[list,row]}))).status,200)
  const second=step({...view,nodes:[list,{...row,text:'B'}],trail:['Nowe etykiety po przewinięciu.']},2)
  assert.equal((await turn(token,second)).status,200)
  assert.ok(calls[2].tools.some(t=>t.name==='down'))
  assert.match(calls[2].input[0].content,/nowe etykiety/iu)
  assert.doesNotMatch(calls[2].input[0].content,/bez operacji na danych i powtarzania ruchu/iu)
})

test('deny downgrade and every ungranted channel before dispatch, without losing the next step',async t=>{
  const {pair,turn,send,book,calls}=await fixture(t)
  const token=await pair()
  const local=await send('/v1/voices',undefined,token,base)
  assert.equal(local.status,200)
  assert.equal(local.headers.get('x-mila-recipient'),recipient)
  assert.deepEqual(await local.json(),{voices:['local']})
  for(const path of ['/v1/integrations','/v1/sessions','/v1/budget'])
    assert.equal((await send(path,undefined,token,base)).status,403)
  for(const path of ['/v1/invite','/v1/revoke','/v2/turn','/v2/resume','/v1/reading','/v1/speech'])
    assert.equal((await send(path,{},token,headers)).status,403)
  for(const h of Object.keys(headers)) {
    const partial={...headers}
    delete partial[h]
    assert.ok([401,403,412].includes((await send('/v2/agent',request(),token,partial)).status))
  }
  for(const key of ['planning','orchestration','memory','paths','trial-tier','integrations','vision','offers'])
    assert.equal((await turn(token,request(),{['x-mila-'+key]:'1'})).status,403)
  for(const tool of ['control61','android_control','voice61','agenda','notifications','gmail_mcp','contact_lookup'])
    assert.equal((await turn(token,request('a',[app,tool]))).status,403)
  assert.equal((await turn(token,request('a',['app_calendar']))).status,403)
  assert.equal((await turn(token,request('a',Array.from({length:9},(_,i)=>app+i)))).status,403)
  for(const extra of [{history:[{user:'x',answer:'y'}]},{canResume:true},{voices:['other']},{daily:true},{memory81:'lookup'}])
    assert.equal((await turn(token,{...request(),...extra})).status,403)
  assert.equal(calls.length,0)
  assert.equal((await turn(token,request())).status,200)
  for(const extra of [{dialog:true},{image:'/9j/2Q=='},{phase:{context:['cel'],next:''}},
    {ops:['back']},{ops:['vision']},{nodes:[{...tab,role:'Button'}]},
    {nodes:[{...tab,role:'RecyclerView',ops:['right']}]},
    ...['SeekBar','EditText','Button','View','ViewPager','ViewPager2','HorizontalScrollView'].map(role=>({nodes:[{...tab,role,ops:['down']}]})),
    ...['long','toggle','set_text','progress','tap'].map(op=>({nodes:[{...tab,ops:[op]}]}))])
    assert.equal((await turn(token,step({...view,...extra}))).status,403)
  assert.equal(calls.length,1)
  assert.equal((await book.budget101()).trial,100000)
  assert.equal((await turn(token,step())).status,200)
})

test('one persistent slot across restarts, replacement, generation-safe revoke and disconnect',async t=>{
  const {pair,turn,send,book,admin,store}=await fixture(t)
  const first=await pair()
  const previous=(await book.sessions()).owner
  const later=ledger(migrationStore101(store),caps,()=>Date.now()+7*86400000)
  assert.equal((await later.identify96(first)).access,'owner')
  const second=await pair()
  assert.equal((await turn(first,request())).status,401)
  assert.equal((await send('/v1/revoke',{profile:'owner',generation:previous},admin)).status,409)
  const {owner}=await (await send('/v1/sessions',undefined,admin)).json()
  assert.equal((await send('/v1/revoke',{profile:'owner',generation:owner},admin)).status,204)
  assert.equal((await turn(second,request())).status,401)
  const last=await pair()
  assert.equal((await send('/v1/disconnect',null,last)).status,204)
  assert.equal((await turn(last,request())).status,401)
  assert.equal((await book.sessions()).owner,null)
})

test('revocation interrupts an in-flight turn and invalidates a pending owner PIN',async t=>{
  let started,release
  const entered=new Promise(resolve=>{started=resolve})
  const suspended=new Promise(resolve=>{release=resolve})
  const {book,pair,invite,exchange,turn,calls}=await fixture(t,{reply:async function*(){
    started()
    await suspended
    yield {type:'say',text:'Fikcyjna odpowiedź.'}
  }})
  const token=await pair()
  const {pin}=await (await invite()).json()
  const pending=turn(token,request())
  try{
    await Promise.race([entered,pending.then(()=>assert.fail('provider did not start'))])
    assert.ok(await book.revoke('owner',(await book.sessions()).owner))
    const response=await pending
    assert.equal(response.status,401)
    assert.equal(await response.text(),'')
  }finally{release()}
  assert.equal((await exchange(pin)).status,401)
  assert.equal((await turn(token,request('b'))).status,401)
  assert.equal(calls.length,1)
})

test('an unresolved trial reserve from another profile blocks owner dispatch',async t=>{
  const {pair,turn,book,calls}=await fixture(t)
  const token=await pair()
  const {token:dev}=await book.exchangeProfile(await book.invite(true),true,false,true,false,true)
  assert.ok(await book.reserve(await book.authorize(dev),'turn',1,null,1e9))
  assert.equal((await turn(token,request())).status,429)
  assert.equal(calls.length,0)
  assert.equal((await book.budget101()).trial,1e9)
})

test('unoffered client commands cannot escape even if an adapter emits them',async t=>{
  const {pair,turn}=await fixture(t,{reply:async function*({input}){
    if(!input.task.tools.length)yield {type:'plan',steps:'first.outputs'}
    else if(!input.screen)yield {type:'navigate',app:view.app}
    else yield {type:'step',step:JSON.stringify({op:'click',id:'n02'})}
  }})
  const token=await pair()
  assert.equal((await turn(token,request('b',[]))).status,502)
  assert.equal((await turn(token,request())).status,200)
  const response=await turn(token,step())
  assert.equal(response.status,502)
  assert.equal(await response.text(),'')
})
