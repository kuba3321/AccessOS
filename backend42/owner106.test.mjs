import {test} from 'node:test'
import assert from 'node:assert/strict'
import {createHash,randomBytes} from 'node:crypto'
import {once} from 'node:events'
import {WebSocket,WebSocketServer} from 'ws'
import {makeServer,settings} from './server.mjs'
import {ledger,memory} from './ledger.mjs'
import {migrationStore101} from './budget101.mjs'
import {openai101Recipient as recipient} from './runtime70.mjs'
import {assertOffered70,launch60,screenAction} from './capabilities.mjs'
import {agentPlan,prepare70} from './plan.mjs'

const caps={recipient,openai101:true,migration101:true,owner105:true,owner106:true,dayTurns:300,monthTurns:6000,
  dayChars:30000,monthChars:300000,taskMs:900000,taskNano:400000000,taskSteps:80,monthNano:10e9,
  dayAudio:7200,monthAudio:72000,voiceNano:5e9,voiceTrial101:true,starter102:true}
const env={MIGRATION_101:'trial',FAST_API_KEY:'synthetic',FAST_PROVIDER:'openai',FAST_MODEL:'gpt-6.1-terra',
  ADVANCED_API_KEY:'synthetic',ADVANCED_PROVIDER:'openai',ADVANCED_MODEL:'gpt-6.2-sol',ADVANCED_ENABLED:'true',
  MAX_TURNS:'300',MAX_SPEECH_CHARS:'0',MONTH_CHARS:'300000',MONTH_TURNS:'6000',USAGE_BUCKET:'test106',
  DEVICE_TOKEN_SHA256:'2'.repeat(64),TRIAL_OWNER_SHA256:'3'.repeat(64),MODEL_MONTH_NANO:'10000000000',
  OWNER_105:'enabled',OWNER_106:'enabled'}
const audio={...env,VOICE_TRIAL_101:'enabled',STARTER_102:'split',MAX_SPEECH_CHARS:'30000',
  DAY_AUDIO_SECONDS:'7200',MONTH_AUDIO_SECONDS:'72000',VOICE_MONTH_NANO:'5000000000',
  ELEVENLABS_API_KEY:'synthetic',ELEVENLABS_VOICE_ELARA:'E'.repeat(20),
  ELEVENLABS_REGION:'global',ELEVENLABS_RETENTION:'standard'}
const base={'x-mila-agent':'70','x-mila-client':'96','x-mila-recipient':recipient,'x-mila-owner':'106'}
const headers={...base,'x-mila-features-client':'101'}
const planning={'x-mila-planning':'104'}
const initial={...planning,'x-mila-orchestration':'71'}
const tts={...base,'x-mila-voice':'tts101'}
const stt={...headers,'x-mila-voice':'stt101'}
const app='app_x12345678_example', alias=app.slice(4)
const task=(id='a',tools=[app],seq=0)=>({text:'Odczytaj wskazania.',history:[],voices:['local'],
  task:{id:id.repeat(32),seq,tools:seq || !tools.length?tools:[...tools,'control61']}})
const node={id:'n01',role:'TextView',text:'Fikcyjny wpis',state:'',box:[1,1,100,100],ops:[]}
const view={app:alias,dialog:false,image:'',ops:['wait'],trail:[],phase:{context:[],next:''},nodes:[node]}
const screen=(changes={},seq=1,tools=[app],id='a')=>({...task(id,tools,seq),screen:{...view,...changes}})
const say={type:'say',text:'Dzień dobry.'}
const read=(input,name='done',args={id:'n01'})=>screenAction({name,args:JSON.stringify(args)},input.screen,input.task,input)

async function fixture(t,{reply,speech,connectAsr,store=memory(),config=audio,clock}={}) {
  const admin=randomBytes(32).toString('base64url')
  const book=ledger(migrationStore101(store),{...caps,owner106:!!config.OWNER_106,voiceTrial101:!!config.VOICE_TRIAL_101,
    starter102:!!config.STARTER_102},clock)
  const calls=[], logs=[]
  const server=makeServer({...settings(config),book,connectAsr,hash:createHash('sha256').update(admin).digest(),
    log:entry=>logs.push(entry),
    speech:speech??(async function*(){throw Error('unexpected speech')}),
    plan:async function*(options){
      const {provider,body,input,onUsage}=options
      const request=provider.adapt(body)
      calls.push(request)
      onUsage({usd:.0001,input:30,output:4})
      yield reply?await reply(input,body,options.signal):input.screen?read(input):input.task.tools.length?{type:'navigate',app:alias}:say
    }})
  server.listen(0,'127.0.0.1')
  await once(server,'listening')
  t.after(()=>server.close())
  const host='127.0.0.1:'+server.address().port
  const send=(path,body,token,extra={})=>fetch('http://'+host+path,{
    method:body===undefined?'GET':'POST',headers:{'content-type':'application/json',
      ...(token?{authorization:'Bearer '+token}:{}),...extra},body:body===null?undefined:JSON.stringify(body)})
  const owner=version=>version===105?{owner:true}:{owner:true,version}
  const invite=(version=106)=>send('/v1/invite',owner(version),admin)
  const exchange=(pin,version=106,h={})=>send('/v1/pair',{pin,...owner(version)},null,{
    ...base,'x-mila-identity-client':'90','x-mila-owner':String(version),...h})
  async function pair(version=106){
    const issued=await invite(version)
    assert.equal(issued.status,200)
    const result=await exchange((await issued.json()).pin,version)
    assert.equal(result.status,200)
    assert.equal(result.headers.get('x-mila-access'),'owner')
    assert.equal(result.headers.get('x-mila-owner'),String(version))
    assert.equal(result.headers.get('x-mila-identity'),'90')
    assert.equal(result.headers.get('x-mila-recipient'),recipient)
    return (await result.json()).token
  }
  const turn=(token,body,extra=body.screen?{}:initial)=>send('/v2/agent',body,token,{...headers,...extra})
  const voices=(token,h=base)=>send('/v1/voices',undefined,token,h)
  return {book,store,calls,logs,admin,send,invite,exchange,pair,turn,voices,host}
}

test('106 requires explicit trial flags and never enables unsplit voice',async t=>{
  for(const config of [{...env,OWNER_105:undefined},{...env,OWNER_106:'yes'},
      {...audio,STARTER_102:undefined,VOICE_MONTH_NANO:'460003200'}])
    assert.throws(()=>settings(config))
  const {invite}=await fixture(t,{config:{...env,OWNER_106:undefined}})
  assert.equal((await invite()).status,403)
})

test('one slot, distinct invites and credentials across both versions, rollback and replacement',async t=>{
  const {pair,invite,exchange,book,send,admin,voices,store}=await fixture(t)
  const old=await pair(105)
  const previous=(await book.sessions()).owner
  assert.equal((await voices(old)).status,403)
  const issued=await invite()
  assert.equal(issued.status,200)
  const {pin}=await issued.json()
  for(const extra of [{'x-mila-owner':'105'},{'x-mila-identity-client':'89'},{'x-mila-recipient':'qwen-sg'},
      {'x-mila-offers-client':'103'},{'x-mila-memory-client':'81'},{'x-mila-integrations-client':'100'}])
    assert.equal((await exchange(pin,106,extra)).status,403)
  assert.notEqual((await exchange(pin,105)).status,200)
  assert.notEqual((await send('/v1/pair',{pin},null,{})).status,200)
  const {token}=await (await exchange(pin)).json()
  assert.ok(token)
  assert.equal((await exchange(pin)).status,401)
  assert.equal((await voices(old,{...base,'x-mila-owner':'105'})).status,401)
  assert.equal((await voices(token,{...base,'x-mila-owner':'105'})).status,403)
  assert.equal((await voices(token,{})).status,401)
  assert.equal((await voices(token)).status,200)
  const other=cfg=>ledger(migrationStore101(store),{...caps,...cfg})
  assert.equal(await other({owner106:false}).identify96(token),null)
  assert.equal(await other({recipient:'qwen-sg'}).identify96(token),null)
  assert.ok(!await book.authorize(token))
  assert.equal((await send('/v1/revoke',{profile:'owner',generation:previous},admin)).status,409)
  const newer=await pair(105)
  assert.equal((await voices(token)).status,401)
  assert.equal((await voices(newer,{...base,'x-mila-owner':'105'})).status,200)
  const again=await pair()
  const next=(await (await invite()).json()).pin
  assert.equal((await send('/v1/disconnect',null,again)).status,204)
  assert.equal((await exchange(next)).status,401)
  assert.equal((await book.sessions()).owner,null)
  assert.ok(!JSON.stringify(await store.read()).includes(token))
})


test('disabling 106 blocks access but keeps the shared slot revocable by the 105 administrator',async t=>{
  const {pair,voices,book,store}=await fixture(t)
  const token=await pair()
  const generation=(await book.sessions()).owner
  const rollback=await fixture(t,{store,config:{...env,OWNER_106:undefined}})
  assert.equal((await rollback.voices(token)).status,401)
  assert.equal((await rollback.book.sessions()).owner,generation)
  assert.equal((await rollback.send('/v1/revoke',{profile:'owner',generation},rollback.admin)).status,204)
  assert.equal((await voices(token)).status,401)
  assert.equal((await book.sessions()).owner,null)
})

const scope=[app,'app_clock']
const goals=[alias,'clock',alias].map((app,i)=>({id:'s'+i,app,objective:'Odczytaj wartość '+i,dependsOn:[]}))
const plan={name:'plan_android',args:JSON.stringify({goals})}
const frame=async response=>{
  assert.equal(response.status,200)
  assert.equal(response.headers.get('x-mila-owner'),'106')
  assert.equal(response.headers.get('x-mila-access'),'owner')
  assert.equal(response.headers.get('x-mila-recipient'),recipient)
  const [event,end]= (await response.text()).trim().split('\n').map(line=>JSON.parse(line))
  assert.deepEqual(end,{type:'done'})
  return event
}

const broad172={'x-accessos-broad':'172'},name167={'x-accessos-name':'167'}
const local172=['broad_status172','broad_revoke172','app_name167']
test('owner172 negotiates local proposals independently without any tool arguments or app data',async t=>{
  let action
  const {pair,turn,calls}=await fixture(t,{reply:()=>({type:action})})
  const token=await pair()
  for(const [id,extra,names,op] of [
    ['a',broad172,local172.slice(0,2),'broad_status172'],
    ['b',name167,['app_name167'],'app_name167'],
    ['c',{...broad172,...name167},local172,'broad_revoke172'],
    ['d',{},[],'end']
  ]){
    action=op
    const result=await turn(token,task(id,[]),{'x-mila-orchestration':'71',...extra})
    assert.deepEqual(await frame(result),{type:op})
    for(const k of ['x-accessos-broad','x-accessos-name'])assert.equal(result.headers.get(k),extra[k]??null)
    assert.equal(result.headers.get('x-mila-planning'),null)
    const request=calls.at(-1),tools=request.tools.filter(x=>local172.includes(x.name))
    assert.deepEqual(tools.map(x=>x.name).sort(),[...names].sort())
    for(const tool of tools)assert.deepEqual(tool.parameters,{type:'object',properties:{},required:[],additionalProperties:false})
    assert.deepEqual(request.input.slice(1),[{role:'user',content:task().text}])
    assert.notEqual((await turn(token,screen({},1,[app],id))).status,200)
  }
})

test('owner172 rejects upgrades, stale context, held questions and mixed voice or image requests before dispatch',async t=>{
  const {pair,turn,calls}=await fixture(t)
  const token=await pair()
  for(const [body,h] of [
    [task(),{...initial,...name167}],
    [task(),{...initial,'x-accessos-broad':'171'}],
    [task(),{...initial,...broad172,'x-mila-owner':'105'}],
    [{...task(),history:[{user:'Dawniej',answer:'Tak.'}]},{...initial,...broad172}],
    [{...task(),follow:{}},{...initial,...broad172}],
    [{...task(),broad172:true},initial],
    [screen(),broad172],[screen(mixed149),{...hybrid149,...broad172}],
    [pending(1),broad172],[plain168(),name167],
    [plain168(),{...broad172,'x-mila-read-interrupt':'129'}],
    [{...plain168(),screen:{interrupt:true,paused:true,pending:false,overlap:true}},broad172]
  ])assert.notEqual((await turn(token,body,h)).status,200)
  assert.equal(calls.length,0)
})

test('owner172 a negotiated live interruption can revoke, ending the current route without unlocking another step',async t=>{
  const {pair,turn,calls,book}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
    read(input,'broad_revoke172',{})})
  const token=await pair()
  await frame(await turn(token,task(),{...initial,...broad172}))
  assert.ok(calls[0].tools.some(x=>x.name==='use_android'))
  const reply=await turn(token,{...plain168(),text:'Cofnij szeroki dostęp.'},broad172)
  assert.equal(reply.headers.get('x-accessos-broad'),'172')
  assert.deepEqual(await frame(reply),{type:'step',step:'broad_revoke172'})
  assert.deepEqual(calls[1].tools.filter(x=>local172.includes(x.name)).map(x=>x.name),['broad_revoke172'])
  assert.ok(!JSON.stringify(calls[1]).includes(alias))
  assert.notEqual((await turn(token,screen())).status,200)
  assert.notEqual((await turn(token,plain168(2),broad172)).status,200)
  assert.equal(calls.length,2)
  assert.equal((await book.budget101()).reserved,0)
})

test('owner172 cannot use a late voice receipt to revoke after a terminal image',async t=>{
  const {pair,turn,calls,book}=await fixture(t,{reply(input){
    if(!input.screen)return {type:'navigate',app:alias}
    if(input.screen.interrupt)return {type:'step',step:'broad_revoke172'}
    return read(input,'read_image',{answer:'Szlak',box:[100,200,600,350]})
  }})
  const token=await pair()
  await frame(await turn(token,task()))
  await frame(await turn(token,screen(mixed149),hybrid149))
  const denied=await turn(token,plain168(),broad172)
  assert.notEqual(denied.status,200)
  assert.equal(await denied.text(),'')
  assert.deepEqual(calls.at(-1).tools.map(t=>t.name).sort(),['cancel','status','unclear'])
  assert.notEqual((await turn(token,plain168(2),broad172)).status,200)
  assert.equal((await book.budget101()).reserved,0)
})

test('owner172 decodes only an exact offered call and refuses a forged event without negotiation',async t=>{
  const input={...task('a',[]),owner106:true,agent70:true,agent71:true,features101:true,broad172:true,name167:true}
  const parse=async(name,args,source=input)=>{
    const provider={async *chunks(){yield {delta:{tool_calls:[{index:0,type:'function',id:'local',function:{name,arguments:args}}]},reason:'tool_calls'}}}
    return Array.fromAsync(agentPlan({input:source,provider,signal:new AbortController().signal}))
  }
  for(const name of local172){
    assert.deepEqual(await parse(name,'{}'),[{type:name}])
    await assert.rejects(parse(name,'{"app":"other"}'))
    await assert.rejects(parse(name,'{}',{...input,broad172:false,name167:false}))
  }
  await assert.rejects(parse('broad_grant172','{}'))
  const voice={...plain168(),owner106:true,agent70:true,features101:true,broad172:true}
  assert.deepEqual(await parse('broad_revoke172','{}',voice),[{type:'step',step:'broad_revoke172'}])
  await assert.rejects(parse('broad_status172','{}',voice))
  await assert.rejects(parse('broad_revoke172','{"id":"other"}',voice))
  assert.throws(()=>prepare70({...input,continuation71:{kind:'ask'}}))
  const {pair,turn}=await fixture(t,{reply:()=>({type:'broad_revoke172'})})
  const token=await pair()
  const refused=await turn(token,task())
  assert.notEqual(refused.status,200)
  assert.equal(await refused.text(),'')
})

test('a larger authenticated catalogue remains bound to the initial route through HTTP and the ledger',async t=>{
  const extended=[...scope,...Array.from({length:18},(_,i)=>'app_x'+i.toString(16).padStart(8,'0')+'_Okno')]
  const {pair,turn,calls}=await fixture(t,{reply(input,body){
    if(input.screen)return read(input)
    assert.ok(assertOffered70(body,plan))
    return launch60(plan,input.task,input)
  }})
  const token=await pair()
  assert.equal((await frame(await turn(token,task('a',extended)))).type,'navigate')
  const phase={context:[goals[0].objective],next:'clock'}
  const headers={...planning,'x-mila-state':'2.3.0.0.0.0'}
  assert.notEqual((await turn(token,screen({phase},1,[...extended,'app_xab000001_Obca']),headers)).status,200)
  assert.equal(calls.length,1)
  assert.equal(JSON.parse((await frame(await turn(token,screen({phase},1,extended),headers))).step).advance,'clock')
  assert.equal(calls.length,2)
})

test('planning 104 binds every public source, advance, return, interruption and release',async t=>{
  const {pair,turn,book,calls,store}=await fixture(t,{reply(input,body){
    if(input.screen?.interrupt)return read(input,'correct',{})
    if(input.screen)return read(input)
    assert.ok(assertOffered70(body,plan))
    return launch60(plan,input.task,input)
  }})
  const token=await pair()
  const interrupt={...task('a',['voice61'],1),text:'Popraw cel.',screen:{interrupt:true,pending:false,paused:true}}
  assert.notEqual((await turn(token,interrupt)).status,200)
  const start=await turn(token,task('a',scope))
  assert.equal(start.status,200)
  assert.equal(start.headers.get('x-mila-planning'),'104')
  assert.equal(start.headers.get('x-mila-orchestration'),'71')
  assert.equal((await frame(start)).type,'navigate')
  const offered=calls[0].tools.map(x=>x.name)
  for(const name of ['plan_android','use_android','read_phone'])assert.ok(offered.includes(name))
  for(const name of ['prepare_calendar','ask_detail','give_advice','calculate','contact_lookup'])assert.ok(!offered.includes(name))
  assert.equal((await frame(await turn(token,interrupt))).step,'correct')
  assert.notEqual((await turn(token,interrupt)).status,200)
  const phase={context:['Odczytaj wpis po korekcie.'],next:'clock',split104:true}
  const first=screen({phase},1,scope)
  for(const bad of [{...first,text:'Nowy zakres.'},screen({phase,app:'clock'},1,scope),screen({phase},1,[...scope,app+'B'])])
    assert.notEqual((await turn(token,bad,planning)).status,200)
  assert.equal(calls.length,2)
  const response=await turn(token,first,{...planning,'x-mila-state':'2.3.0.0.0.0'})
  assert.equal(response.headers.get('x-mila-orchestration'),null)
  assert.equal(JSON.parse((await frame(response)).step).advance,'clock')
  const clock={app:'clock',phase:{context:['Bieżąca godzina'],next:alias},ops:['wait','back']}
  for(const bad of [{...clock,ops:['vision']},{...clock,nodes:[{...node,role:'Switch',ops:['click']}]}])
    assert.notEqual((await turn(token,screen(bad,2,scope),planning)).status,200)
  assert.equal(JSON.parse((await frame(await turn(token,screen(clock,2,scope),planning))).step).advance,alias)
  assert.equal(JSON.parse((await frame(await turn(token,screen({},3,scope),planning))).step).op,'done')
  assert.notEqual((await turn(token,{...interrupt,task:{...interrupt.task,seq:2}})).status,200)
  assert.notEqual((await turn(token,screen({},4,scope),planning)).status,200)
  assert.equal(calls.length,5)
  assert.equal((await book.budget101()).trial,500000)
  assert.equal((await book.budget101()).reserved,0)
  assert.ok(!JSON.stringify(await store.read()).includes('Fikcyjny wpis'))
})

test('owner has no implicit DEV, history, private integration, payment, editing or replay rights',async t=>{
  const {pair,turn,send,book,calls}=await fixture(t)
  const token=await pair()
  const device=(await book.identify96(token)).device
  for(const options of [{},{owner105:true},{owner106:true,owner105:true},{owner106:true,paths82:true}])
    assert.ok(!await book.reserve(device,'turn',1,task().task,1000,null,'A',options))
  for(const tool of ['app_music','app_calendar','gmail_mcp','gmail_read','proposal','agenda','notifications',
      'contact_lookup','android_control','voice61','app_x12345678_wallet'])
    assert.notEqual((await turn(token,task('a',[app,tool]))).status,200)
  for(const extra of [{history:[{user:'x',answer:'y'}]},{daily:true},{canResume:true},{memory81:'lookup'},
      {follow:{}},{integration100:'gmail'},{resume96:'select'},{offers103:true}])
    assert.notEqual((await turn(token,{...task(),...extra})).status,200)
  for(const key of ['memory','paths','trial-tier','integrations','vision','offers','targets','voice'])
    assert.notEqual((await turn(token,task(),{...initial,['x-mila-'+key]:'1'})).status,200)
  for(const path of ['/v1/reading','/v2/resume','/v1/invite','/v1/revoke','/v2/turn'])
    assert.notEqual((await send(path,{},token,headers)).status,200)
  assert.equal(calls.length,0)
  assert.equal((await frame(await turn(token,task()))).app,alias)
  for(const bad of [{dialog:true},{ops:['tap']},{ops:['drag_slider']},{ops:['swipe_up']},{ops:['home']},
      ...['Switch','SeekBar','CheckBox','ToggleButton','Spinner'].map(role=>({nodes:[{...node,role,ops:['click']}]})),
      {nodes:[{...node,text:'Zapłać',ops:['click']}]},
      {nodes:[{...node,text:'Save changes',ops:['click']}]},
      {image:'/9j/2Q=='},{phase:undefined},...['long','toggle','progress','set_text'].map(op=>({nodes:[{...node,ops:[op]}]}))])
    assert.notEqual((await turn(token,screen(bad))).status,200)
  assert.notEqual((await turn(token,screen(),planning)).status,200)
  assert.equal(calls.length,1)
  assert.equal((await turn(token,screen())).status,200)
  assert.notEqual((await turn(token,task())).status,200)
  assert.equal(calls.length,2)
})

const photo='/9j/2Q=='
const controlsHeader={'x-mila-controls':'106'}
const check={...node,role:'Switch',text:'Tryb nocny',state:'checked=false focused',ops:['toggle']}
const slider={...node,role:'SeekBar',text:'Rozmiar pola',state:'range=0.0..10.0 current=4.0 step=1.0',ops:['progress']}
const field={...node,id:'n02',role:'EditText',text:'Nazwa',state:'write_only',ops:['set_text']}
const pending=seq=>({...task('a',['voice61'],seq),text:'Potwierdzam.',screen:{interrupt:true,pending:true,paused:false}})

test('only an exact OWNER106 controls offer may propose a named change, leaving only the voice decision',async t=>{
  for(const [item,args,decision] of [[check,{id:'n01'},'reject'],[slider,{id:'n01',value:'6'},'confirm']]){
    const op=item.ops[0]
    const {pair,turn,calls,book}=await fixture(t,{reply(input,body){
      if(!input.screen)return {type:'navigate',app:alias}
      if(input.screen.interrupt)return read(input,decision,{})
      assert.ok(assertOffered70(body,{name:op,args:JSON.stringify(args)}))
      assert.ok(body.tools.some(tool=>tool.function.name==='set_text'))
      assert.ok(!body.tools.some(tool=>['long','tap','vision','drag_slider'].includes(tool.function.name)))
      return read(input,op,args)
    }})
    const token=await pair(), offer=screen({nodes:[item,field]})
    assert.equal((await turn(token,task(),{...initial,...controlsHeader})).status,403)
    const initialResponse=await turn(token,task())
    assert.equal(initialResponse.headers.get('x-mila-controls'),null)
    await frame(initialResponse)
    for(const bad of [{},{'x-mila-controls':'105'},{...controlsHeader,...planning},
        {...controlsHeader,'x-mila-image':'106'},{...controlsHeader,'x-mila-local-read':'106'}])
      assert.equal((await turn(token,offer,bad)).status,403)
    assert.equal((await turn(token,screen(),controlsHeader)).status,403)
    const device=(await book.identify96(token)).device
    assert.ok(!await book.reserve(device,'turn',1,offer.task,1000,offer.screen,offer.text,{owner106:true}))
    assert.equal(calls.length,1)
    const result=await turn(token,offer,controlsHeader)
    assert.equal(result.status,200)
    assert.equal(result.headers.get('x-mila-controls'),'106')
    assert.deepEqual(JSON.parse((await frame(result)).step),{op,...args})
    assert.notEqual((await turn(token,screen({nodes:[item]},2),controlsHeader)).status,200)
    assert.notEqual((await turn(token,screen({},2))).status,200)
    assert.equal((await turn(token,pending(1),controlsHeader)).status,403)
    const voice=await turn(token,pending(1))
    assert.equal(voice.headers.get('x-mila-controls'),null)
    assert.equal((await frame(voice)).step,decision)
    assert.notEqual((await turn(token,pending(2))).status,200)
    assert.equal(calls.length,3)
  }
})

test('a controls header cannot upgrade another pairing, the old endpoint or a clock screen',async t=>{
  const {pair,turn,book,send,calls}=await fixture(t)
  const raw={...headers,...controlsHeader}
  const dev=(await book.exchangeProfile(await book.invite(true),true,false,true,false,true)).token
  const devHeaders={...raw}
  delete devHeaders['x-mila-owner']
  const offer=screen({nodes:[check]})
  assert.equal((await send('/v2/agent',offer,dev,devHeaders)).status,403)
  assert.equal((await send('/v2/agent',offer,await pair(105),{...raw,'x-mila-owner':'105'})).status,403)
  const token=await pair()
  assert.equal((await send('/v2/turn',offer,token,raw)).status,403)
  assert.equal((await turn(token,screen({nodes:[check],app:'clock'},1,['app_clock']),controlsHeader)).status,403)
  assert.equal(calls.length,0)
})

test('controls reject ambiguous, disabled, sensitive and mismatched nodes before any provider request',async t=>{
  const {pair,turn,calls}=await fixture(t)
  const token=await pair()
  await frame(await turn(token,task()))
  for(const bad of [{...check,role:'Button'},{...check,role:'RadioButton'},{...check,text:' '},{...check,text:'Zapłać'},
      {...check,state:'disabled checked=true'},{...check,state:'checked=true checked=false'},
      {...check,state:'checked=false masked'},{...check,ops:['toggle','long']},{...check,ops:['toggle','click']},
      {...slider,state:'range=unknown'},{...slider,state:'range=1.0..2.0 current=4.0 step=1.0'},
      {...slider,state:'range=1.0..10.0 current=2.5 step=1.0'},{...slider,role:'Switch'}])
    assert.equal((await turn(token,screen({nodes:[bad]}),controlsHeader)).status,403)
  for(const bad of [{nodes:[check,{...check,id:'n02'}]},{ops:['read_local']},
      {phase:{context:[],next:alias}},{dialog:true},{image:photo}])
    assert.equal((await turn(token,screen({nodes:[check],...bad}),controlsHeader)).status,403)
  assert.equal(calls.length,1)
})

test('a focused Android slider with a parent and a textual suffix can propose a bounded decimal',async t=>{
  const item={...slider,id:'n02',role:'Slider',state:'parent=n01 focused range=-1.0..1.0 current=0.25 step=unknown 25 procent'}
  const {pair,turn}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
    read(input,'progress',{id:'n02',value:'-0.5'})})
  const token=await pair()
  await frame(await turn(token,task()))
  const offer=screen({nodes:[{...node,role:'LinearLayout'},item]})
  const result=await frame(await turn(token,offer,controlsHeader))
  assert.deepEqual(JSON.parse(result.step),{op:'progress',id:'n02',value:'-0.5'})
})

test('OWNER106 rejects an unoffered change, mismatched id, invalid range, continuation and automatic confirmation',async t=>{
  for(const step of [{op:'toggle',id:'n01'},{op:'progress',id:'n99',value:'6'},
      {op:'progress',id:'n01',value:'5',advance:alias},{op:'progress',id:'n01',value:'6',confirm:true},
      ...['11','-1','4','2.5','2e0','1%','5,5'].map(value=>({op:'progress',id:'n01',value}))]){
    const {pair,turn}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
      {type:'step',step:JSON.stringify(step)}})
    const token=await pair()
    await frame(await turn(token,task()))
    const result=await turn(token,screen({nodes:[slider]}),controlsHeader)
    assert.equal(result.status,502)
    assert.equal(await result.text(),'')
  }
})
const imageHeader={'x-mila-image':'106'}
const jpegHeader={...imageHeader,'x-mila-vision':'1'}
const hybrid149={...jpegHeader,'x-mila-hybrid':'149'}
const mixed149={image:photo,ops:['wait','back','read_chart'],nodes:[
  {...node,role:'WebView',text:'Dystans: 123 456 km'},
  {...node,id:'n02',role:'Button',text:'Szlaki',ops:['click']},
  {...node,id:'n03',role:'ScrollView',text:'',ops:['up','down','left','right']}
]}
test('hybrid149 uses one high-detail Terra dispatch per authorized step, charged even across a plan',async t=>{
  const {pair,turn,calls,book,store}=await fixture(t,{reply(input){
    if(!input.screen)return launch60(plan,input.task,input)
    if(input.task.seq===1)return read(input,'click',{id:'n02'})
    if(input.task.seq===4)return read(input,'read_image',{answer:'Żółta strzałka',box:[2,5,170,230]})
    return read(input)
  }})
  const token=await pair()
  await frame(await turn(token,task('a',scope)))
  const h={...hybrid149,...planning,'x-mila-state':'2.3.0.0.0.0'}
  const start=screen(mixed149,1,scope)
  const first=await turn(token,start,h)
  assert.equal(first.status,200)
  for(const [key,value] of Object.entries(hybrid149))assert.equal(first.headers.get(key),value,key)
  assert.deepEqual(JSON.parse((await frame(first)).step),{op:'click',id:'n02'})
  assert.notEqual((await turn(token,start,h)).status,200)
  const request=calls[1]
  assert.equal(request.model,env.FAST_MODEL)
  assert.equal(request.store,false)
  assert.deepEqual(request.tools.map(x=>x.name).sort(),
    ['abort','back','click','done','down','left','read_chart','read_image','right','up','wait'])
  const content=request.input.flatMap(m=>Array.isArray(m.content)?m.content:[])
  assert.deepEqual(content.filter(p=>p.type==='input_image'),[
    {type:'input_image',image_url:'data:image/jpeg;base64,'+photo,detail:'high'}])
  assert.match(JSON.stringify(request.input),/123 456 km/)
  const step=screen({...mixed149,ops:['back'],trail:['1. Otworzyłam widok.'],phase:{context:['Odczytaj dystans.'],next:'clock'}},2,scope)
  assert.deepEqual(JSON.parse((await frame(await turn(token,step,h))).step),{op:'done',id:'n01',advance:'clock'})
  assert.notEqual((await turn(token,screen(mixed149,3,scope),h)).status,200)
  const clock=screen({app:'clock',phase:{context:[],next:alias}},3,scope)
  assert.equal(JSON.parse((await frame(await turn(token,clock,planning))).step).advance,alias)
  const empty=screen({image:photo,ops:[],nodes:[]},4,scope)
  assert.equal(JSON.parse((await frame(await turn(token,empty,h))).step).op,'read_image')
  assert.notEqual((await turn(token,screen(mixed149,5,scope),h)).status,200)
  assert.equal(calls.length,5)
  const bill=await book.budget101()
  assert.equal(bill.images,3)
  assert.equal(bill.advancedCalls,0)
  assert.equal(bill.trial,500000)
  assert.equal(bill.reserved,0)
  assert.ok(!JSON.stringify(await store.read()).includes('123 456 km'))
})

test('hybrid149 requires all three headers, a safe dynamic surface and a live, ordinary screen slot',async t=>{
  const {pair,turn,calls}=await fixture(t)
  const token=await pair()
  const offered=screen(mixed149)
  assert.notEqual((await turn(token,offered,hybrid149)).status,200)
  assert.notEqual((await turn(token,task(),{...initial,...hybrid149})).status,200)
  await frame(await turn(token,task()))
  for(const h of [jpegHeader,{'x-mila-hybrid':'149'}, {...imageHeader,'x-mila-hybrid':'149'},
      {'x-mila-hybrid':'149','x-mila-vision':'1'},{...hybrid149,'x-mila-hybrid':'150'},
      {...hybrid149,'x-mila-owner':'105'},...['controls','local-read','gesture','choice','caption','read-interrupt']
        .map((name,i)=>({...hybrid149,['x-mila-'+name]:['106','106','127','125','123','129'][i]}))])
    assert.notEqual((await turn(token,offered,h)).status,200)
  for(const change of [{image:''},{image:'not jpeg'},{dialog:true},{phase:{context:[],next:alias}},
      {trail:['Mój PIN']},{phase:{context:['Zaloguj się'],next:''}},
      ...['tap','vision','swipe_down','read_local','home','drag_slider'].map(op=>({ops:[op]})),
      ...[check,slider,field,{...node,role:'WebView',ops:['click']},{...node,ops:['long']},
        ...['Zaloguj','Login','Sign in','Fingerprint','Konto prywatne','123456','123456789 m','PIN 123456 m','Kod: 123 456 zł','123456,789 m']
          .map(text=>({...node,text}))].map(n=>({nodes:[n]}))])
    assert.notEqual((await turn(token,screen({...mixed149,...change}),hybrid149)).status,200,JSON.stringify(change))
  assert.equal(calls.length,1)
  assert.equal(JSON.parse((await frame(await turn(token,offered,hybrid149))).step).op,'done')
})

test('hybrid149 admits only bounded, unambiguous measurements, with up to 160 nodes',async t=>{
  const {pair,turn,calls}=await fixture(t)
  const token=await pair()
  await frame(await turn(token,task()))
  const nodes=Array.from({length:160},(_,i)=>({...node,id:'n'+String(i+1).padStart(2,'0')}))
  const send=items=>turn(token,screen({image:photo,nodes:items}),hybrid149)
  assert.equal((await send([...nodes,{...node,id:'n161'}])).status,403)
  for(const text of ['Kod','SMS','NIP','Identyfikator','Saldo','Verification']){
    assert.equal((await send([mixed149.nodes[0],{...node,id:'n02',text}])).status,403)
  }
  for(const props of [{ops:['click']},{state:'Kod'},{state:'disabled'},{state:'checked=true'}]){
    assert.equal((await send([{...node,text:'123456 m',...props}])).status,403)
  }
  for(const [i,text] of ['Oś Y: 123456','123 456,78 zł','Wykres 12 345 678','123456 km/h'].entries())
    nodes[i].text=text
  await frame(await send(nodes))
  assert.equal(calls.length,2)
})

test('hybrid149 cannot use a pending control, retry an in-flight screen or exceed its original budget',async t=>{
  const {pair,turn,book}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
    input.screen.interrupt?read(input,'correct',{}):read(input,'toggle',{id:'n01'})})
  const token=await pair()
  const {device}=await book.identify96(token)
  await frame(await turn(token,task()))
  const reserve=(packet,options={},hold=1e6)=>book.reserve(device,'turn',packet.text.length,packet.task,
    hold,packet.screen,packet.text,{owner106:true,image106:true,hybrid149:true,...options})
  const first=screen(mixed149)
  for(const options of [{advanced:true},{image106:false},{hybrid149:false},{gesture127:true},
      {caption123:true},{read129:true},{controls106:true},{planning104:true}])
    assert.equal(await reserve(first,options),false)
  assert.equal(await reserve(first,{},1e8),false)
  const voice=pending(1)
  const speech=await reserve(voice,{image106:false,hybrid149:false})
  assert.ok(speech)
  assert.equal(await reserve(first),false)
  const usage={usd:.0001,input:30,output:4,continueControl:false}
  await book.finish(speech,usage,{status106:true})
  const tickets=await Promise.all([reserve(first),reserve(first)])
  assert.equal(tickets.filter(Boolean).length,1)
  const ticket=tickets.find(Boolean)
  assert.equal(await book.review(device,ticket,usage,1e6),false)
  await book.finish(ticket,usage)
  assert.equal(await reserve(first),false)
  await frame(await turn(token,task('b')))
  await frame(await turn(token,screen({nodes:[check]},1,[app],'b'),controlsHeader))
  const next=screen(mixed149,2,[app],'b')
  assert.equal(await reserve(next),false)
  await frame(await turn(token,{...pending(1),task:task('b',['voice61'],1).task}))
  assert.equal(await reserve(next),false)
})

const plain168=(seq=1)=>({...pending(seq),text:'Jaki jest stan?',screen:{interrupt:true,pending:false,paused:false}})
test('only one plain status, cancel or unclear may trail a terminal hybrid read, without another screen',async t=>{
  for(const name of ['status','cancel','unclear']){
    const {pair,turn,calls,book}=await fixture(t,{reply(input){
      if(!input.screen)return {type:'navigate',app:alias}
      if(input.screen.interrupt)return read(input,name,{})
      return name==='cancel'?read(input):read(input,'read_image',{answer:'Szlak',box:[100,200,600,350]})
    }})
    const token=await pair()
    await frame(await turn(token,task()))
    await frame(await turn(token,screen(mixed149),hybrid149))
    for(const bad of [pending(1),plain168(2),{...plain168(),screen:{...plain168().screen,paused:true}}])
      assert.notEqual((await turn(token,bad)).status,200)
    assert.equal((await frame(await turn(token,plain168()))).step,name)
    assert.deepEqual(calls.at(-1).tools.map(t=>t.name).sort(),['cancel','status','unclear'])
    assert.equal(calls.at(-1).input.some(m=>Array.isArray(m.content)),false)
    for(const seq of [1,2])assert.notEqual((await turn(token,plain168(seq))).status,200)
    assert.notEqual((await turn(token,screen(mixed149,2),hybrid149)).status,200)
    assert.notEqual((await turn(token,screen({},2))).status,200)
    const bill=await book.budget101()
    assert.equal(bill.turns,3)
    assert.equal(bill.trial,300000)
    assert.equal(bill.images,1)
    assert.equal(bill.reserved,0)
  }
})

test('a late status after a prior confirmation retains the voice sequence, deadline and task budget',async t=>{
  const {pair,turn,book,store}=await fixture(t,{reply(input){
    if(!input.screen)return {type:'navigate',app:alias}
    if(input.screen.interrupt)return read(input,input.screen.pending?'confirm':'status',{})
    return read(input)
  }})
  const token=await pair()
  await frame(await turn(token,task()))
  assert.equal((await frame(await turn(token,pending(1)))).step,'confirm')
  await frame(await turn(token,screen(mixed149),hybrid149))
  const work=async()=>Object.values((await store.read()).value.migration101.work)[0]
  const before=await work()
  const {device}=await book.identify96(token)
  const msg=plain168(2)
  assert.equal(await book.reserve(device,'turn',msg.text.length,msg.task,before.ceiling101,msg.screen,
    msg.text,{owner106:true}),false)
  assert.equal((await frame(await turn(token,msg))).step,'status')
  const after=await work()
  assert.equal(after.controls,2)
  assert.equal(after.nano,before.nano+100000)
  for(const key of ['seq','until','ceiling101','steps101','ready','voiceActive','next'])
    assert.equal(after[key],before[key])
  assert.ok(!after.ready && !after.voiceActive && !after.next && !after.late168)
  assert.notEqual((await turn(token,plain168(3))).status,200)
})

test('only an in-flight owner Scribe utterance can finish status past five seconds, once',async t=>{
  let now=Date.now()
  const upstreams=new WebSocketServer({host:'127.0.0.1',port:0})
  await once(upstreams,'listening')
  const heard=Promise.withResolvers()
  upstreams.on('connection',ws=>{
    ws.once('message',()=>heard.resolve())
    ws.send(JSON.stringify({message_type:'session_started'}))
  })
  t.after(()=>{for(const ws of upstreams.clients)ws.terminate();upstreams.close()})
  const {pair,turn,host,calls}=await fixture(t,{clock:()=>now,
    connectAsr:()=>new WebSocket('ws://127.0.0.1:'+upstreams.address().port),
    reply(input){
      if(!input.screen)return {type:'navigate',app:alias}
      return input.screen.interrupt?read(input,'status',{}):read(input)
    }})
  const token=await pair()
  await frame(await turn(token,task()))
  const c=new WebSocket('ws://'+host+'/v3/listen',{headers:{authorization:'Bearer '+token,...stt}})
  t.after(()=>c.terminate())
  await once(c,'message',{signal:AbortSignal.timeout(3000)})
  c.send(Buffer.alloc(1280))
  c.send(Buffer.alloc(1280))
  let timer
  try { await Promise.race([heard.promise,new Promise((_,reject)=>{timer=setTimeout(()=>reject(Error("missing PCM")),2500)})]) }
  finally {clearTimeout(timer)}
  await frame(await turn(token,screen(mixed149),hybrid149))
  now+=7000
  assert.equal((await frame(await turn(token,plain168()))).step,'status')
  assert.deepEqual(calls.at(-1).tools.map(t=>t.name).sort(),['cancel','status','unclear'])
  assert.notEqual((await turn(token,plain168(2))).status,200)
})

test('a late command expires in five seconds and is never offered after abort or a non-hybrid read',async t=>{
  for(const mode of ['expired','abort','ordinary']){
    let now=Date.now()
    const {pair,turn,calls}=await fixture(t,{clock:()=>now,reply(input){
      if(!input.screen)return {type:'navigate',app:alias}
      return mode==='abort'?read(input,'abort',{}):read(input)
    }})
    const token=await pair()
    await frame(await turn(token,task()))
    await frame(await (mode==='ordinary'?turn(token,screen()):turn(token,screen(mixed149),hybrid149)))
    if(mode==='expired')now+=5000
    assert.notEqual((await turn(token,plain168())).status,200)
    assert.equal(calls.length,2)
  }
})

test('a command reserved during hybrid analysis spends the same late slot and cannot correct or confirm after done',async t=>{
  for(const [op,early] of [['status',true],['status',false],['correct',false],['confirm',false]]){
    const image=Promise.withResolvers(),voice=Promise.withResolvers()
    const releaseImage=Promise.withResolvers(),releaseVoice=Promise.withResolvers()
    const {pair,turn,calls,book}=await fixture(t,{async reply(input){
      if(!input.screen)return {type:'navigate',app:alias}
      if(input.screen.interrupt){voice.resolve();await releaseVoice.promise;return read(input,op,{})}
      image.resolve()
      await releaseImage.promise
      return read(input)
    }})
    const token=await pair()
    await frame(await turn(token,task()))
    const first=turn(token,screen(mixed149),hybrid149)
    try{
      await Promise.race([image.promise,first.then(()=>assert.fail('missing frame'))])
      const command=turn(token,op==='confirm'?pending(1):plain168())
      await Promise.race([voice.promise,command.then(()=>assert.fail('missing command'))])
      if(early){releaseVoice.resolve();await command}
      releaseImage.resolve()
      await frame(await first)
      releaseVoice.resolve()
      const receipt=await command
      if(op==='status')assert.equal((await frame(receipt)).step,'status')
      else {assert.notEqual(receipt.status,200);assert.equal(await receipt.text(),'')}
      assert.notEqual((await turn(token,plain168(2))).status,200)
      assert.notEqual((await turn(token,screen({},2))).status,200)
      assert.equal(calls.length,3)
      assert.equal((await book.budget101()).reserved,0)
    }finally{releaseImage.resolve();releaseVoice.resolve()}
  }
})

test('revision179 binds a repeated paused correction to the same window and an explicit resume',async t=>{
  const headers={'x-mila-revision':'179'}
  const {pair,turn}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:input.screen.interrupt?
    read(input,['correct','correct','resume','confirm'][input.task.seq-1],{}):input.task.seq===1?read(input,'wait',{}):read(input)})
  const token=await pair()
  const init=await turn(token,task())
  assert.equal(init.headers.get('x-mila-revision-available'),'179')
  await frame(init)
  await frame(await turn(token,screen(mixed149,1),hybrid149))
  const send=(change=corrected169)=>turn(token,screen(change,2),hybrid149)
  const paused=(seq,text)=>({...plain168(seq),text,screen:{...plain168(seq).screen,paused:true}})
  for(const [request,h] of [[pending(1),headers],[voice169,{'x-mila-revision':'178'}],
      [screen({},2),headers],[plain168(),{...headers,'x-mila-read-interrupt':'129'}]])
    assert.notEqual((await turn(token,request,h)).status,200)
  const first=await turn(token,voice169,headers)
  assert.equal(first.headers.get('x-mila-revision'),'179')
  assert.equal((await frame(first)).step,'correct')
  assert.notEqual((await send()).status,200)
  const next=paused(2,'Podaj szerokość okna.')
  assert.equal((await frame(await turn(token,next,headers))).step,'correct')
  const latest={...corrected169,phase:{next:'',context:['Korekta użytkownika: '+next.text]}}
  assert.notEqual((await send(latest)).status,200)
  assert.notEqual((await turn(token,paused(3,'Kontynuuj.'))).status,200)
  assert.equal((await frame(await turn(token,paused(3,'Kontynuuj.'),headers))).step,'resume')
  assert.notEqual((await send()).status,200)
  assert.equal((await frame(await turn(token,pending(4)))).step,'confirm')
  assert.equal(JSON.parse((await frame(await send(latest))).step).op,'done')
  assert.notEqual((await send(latest)).status,200)
})

const voice169={...plain168(),text:'Chodziło mi o długość.'}
const corrected169={image:'/9j/Af/Z',ops:[],phase:{next:'',context:['Korekta użytkownika: '+voice169.text]}}
const respond169=input=>!input.screen?{type:'navigate',app:alias}:input.screen.interrupt?
  read(input,input.screen.pending?'confirm':'correct',{}):input.task.seq===1?read(input,'wait',{}):read(input)

test('revision179 permits one status before, across or after the resumed terminal read, never another grant',async t=>{
  const revision={'x-mila-revision':'179'}
  for(const order of ['voice','overtaken','late','cancel','invalid']){
    const image=Promise.withResolvers(),voice=Promise.withResolvers()
    const releaseImage=Promise.withResolvers(),releaseVoice=Promise.withResolvers()
    const op=order==='cancel'?'cancel':order==='invalid'?'correct':'status'
    const {pair,turn,book,calls,store}=await fixture(t,{async reply(input){
      if(input.screen?.interrupt){
        if(input.task.seq<4)return read(input,['correct','resume','confirm'][input.task.seq-1],{})
        voice.resolve()
        await releaseVoice.promise
        return read(input,op,{})
      }
      if(input.task.seq===2){image.resolve();await releaseImage.promise}
      return respond169(input)
    }})
    const token=await pair()
    await frame(await turn(token,task()))
    await frame(await turn(token,screen(mixed149),hybrid149))
    assert.equal((await frame(await turn(token,voice169,revision))).step,'correct')
    const resume={...plain168(2),text:'Wznów.',screen:{...plain168().screen,paused:true}}
    assert.equal((await frame(await turn(token,resume,revision))).step,'resume')
    assert.equal((await frame(await turn(token,pending(3)))).step,'confirm')
    const work=async()=>Object.values((await store.read()).value.migration101.work)[0]
    const before=await work()
    const photo=turn(token,screen(corrected169,2),hybrid149)
    try{
      await Promise.race([image.promise,photo.then(()=>assert.fail('missing corrected image'))])
      assert.deepEqual(calls.at(-1).tools.map(t=>t.name).sort(),['abort','done','read_image'])
      if(order==='late'){releaseImage.resolve();await photo}
      const request=plain168(4)
      for(const [msg,h] of [[pending(4),{}],[request,revision],[request,broad172]])
        assert.notEqual((await turn(token,msg,h)).status,200)
      const command=turn(token,request)
      await Promise.race([voice.promise,command.then(()=>assert.fail('missing final voice command'))])
      assert.deepEqual(calls.at(-1).tools.map(t=>t.name).sort(),['cancel','status','unclear'])
      assert.ok(!JSON.stringify(calls.at(-1).input).includes(voice169.text))
      assert.ok(!calls.at(-1).input.some(m=>Array.isArray(m.content)))
      if(order==='overtaken'){releaseImage.resolve();await photo}
      releaseVoice.resolve()
      const receipt=await command
      if(order==='invalid'){assert.notEqual(receipt.status,200);assert.equal(await receipt.text(),'')}
      else assert.equal((await frame(receipt)).step,op)
      releaseImage.resolve()
      const result=await photo
      if(op==='status')assert.equal(JSON.parse((await frame(result)).step).op,'done')
      else {assert.notEqual(result.status,200);assert.equal(await result.text(),'')}
      for(const msg of [request,plain168(5),pending(5)])assert.notEqual((await turn(token,msg)).status,200)
      assert.notEqual((await turn(token,screen(corrected169,3),hybrid149)).status,200)
      const after=await work()
      assert.equal(after.controls,4)
      assert.equal(after.until,before.until)
      assert.ok(!after.ready && !after.voiceActive && !after.voiceAllowed && !after.next && !after.late168)
      const bill=await book.budget101()
      assert.equal(calls.length,7)
      assert.equal(bill.turns,7)
      assert.equal(bill.images,2)
      assert.equal(bill.trial,700000)
      assert.equal(bill.reserved,0)
    }finally{releaseImage.resolve();releaseVoice.resolve()}
  }
})

test('hybrid169 a correction binds one terminal same-app read with manual or separate voice consent',async t=>{
  for(const spoken of [false,true]){
    const {pair,turn,calls,book,store}=await fixture(t,{reply:respond169})
    const token=await pair()
    const send=(change,seq=2)=>turn(token,screen(change,seq),hybrid149)
    await frame(await turn(token,task()))
    await frame(await send(mixed149,1))
    assert.notEqual((await send(corrected169)).status,200)
    assert.equal((await frame(await turn(token,voice169))).step,'correct')
    if(spoken){
      assert.equal((await frame(await turn(token,pending(2)))).step,'confirm')
      assert.notEqual((await turn(token,pending(3))).status,200)
    }
    for(const change of [{ops:['wait']},{ops:['read_chart']},{nodes:[mixed149.nodes[1]]},{trail:['Krok']},
        {phase:{next:'',context:[]}},{phase:{next:'',context:['Korekta użytkownika: Inny odczyt.']}}])
      assert.notEqual((await send({...corrected169,...change})).status,200)
    assert.notEqual((await turn(token,screen({},2))).status,200)
    assert.equal(JSON.parse((await frame(await send(corrected169))).step).op,'done')
    const request=calls.at(-1)
    assert.deepEqual(request.tools.map(x=>x.name).sort(),['abort','done','read_image'])
    assert.deepEqual(JSON.parse(request.input[1].content),{goal:task().text,correction:voice169.text})
    assert.ok(!JSON.stringify(request.input[2]).includes(voice169.text))
    assert.notEqual((await send(corrected169,3)).status,200)
    assert.notEqual((await turn(token,plain168(spoken?3:2))).status,200)
    assert.equal(calls.length,spoken?5:4)
    assert.equal((await book.budget101()).reserved,0)
    assert.ok(!JSON.stringify(await store.read()).includes(voice169.text))
  }
})

test('hybrid169 no stale correction, implicit approval or continuation after rejection',async t=>{
  for(const kind of ['pending','paused','reject','private']){
    const {pair,turn}=await fixture(t,{reply:input=>input.screen?.interrupt?
      read(input,input.task.seq===2?'reject':'correct',{}):respond169(input)})
    const token=await pair()
    await frame(await turn(token,task()))
    await frame(await turn(token,screen(mixed149),hybrid149))
    const command=kind==='pending'?pending(1):kind==='paused'?{...voice169,screen:{...voice169.screen,paused:true}}:
      kind==='private'?{...voice169,text:'Otwórz konto.'}:voice169
    await turn(token,command)
    if(kind==='reject')assert.equal((await frame(await turn(token,pending(2)))).step,'reject')
    for(const change of [corrected169,mixed149])assert.notEqual((await turn(token,screen(change,2),hybrid149)).status,200)
  }
})

test('hybrid169 correction during analysis cannot revive a terminal result or change apps',async t=>{
  for(const terminal of [true,false]){
    const started=Promise.withResolvers(),release=Promise.withResolvers()
    const other='app_x87654321_Test', tools=[app,other]
    const {pair,turn}=await fixture(t,{async reply(input){
      if(input.screen?.app && input.task.seq===1){
        started.resolve()
        await release.promise
        if(terminal)return read(input)
      }
      return respond169(input)
    }})
    const token=await pair()
    await frame(await turn(token,task('a',tools)))
    const first=turn(token,screen(mixed149,1,tools),hybrid149)
    try{
      await Promise.race([started.promise,first.then(()=>assert.fail('frame denied'))])
      assert.equal((await frame(await turn(token,voice169))).step,'correct')
    }finally{release.resolve()}
    await frame(await first)
    const send=change=>turn(token,screen(change,2,tools),hybrid149)
    assert.notEqual((await send({...corrected169,app:other.slice(4)})).status,200)
    assert.equal((await send(corrected169)).status===200,!terminal)
  }
})

test('hybrid169 pause and resume keep the next frame sequence and read_chart closes with a status slot',async t=>{
  const {pair,turn}=await fixture(t,{reply(input){
    if(input.screen?.interrupt)return read(input,['pause','resume','status'][input.task.seq-1],{})
    if(input.screen?.app && input.task.seq===2)return read(input,'read_chart',{value:'Wykres',box:[100,100,800,850]})
    return respond169(input)
  }})
  const token=await pair()
  await frame(await turn(token,task()))
  await frame(await turn(token,screen(mixed149),hybrid149))
  assert.equal((await frame(await turn(token,plain168()))).step,'pause')
  assert.equal((await frame(await turn(token,{...plain168(2),screen:{...plain168().screen,paused:true}}))).step,'resume')
  assert.notEqual((await turn(token,screen(mixed149),hybrid149)).status,200)
  const chart=screen({...mixed149,image:corrected169.image},2)
  assert.equal(JSON.parse((await frame(await turn(token,chart,hybrid149))).step).op,'read_chart')
  assert.equal((await frame(await turn(token,plain168(3)))).step,'status')
  assert.notEqual((await turn(token,plain168(4))).status,200)
})

test('hybrid169 late dispatch checks elapsed time and pending before paying the voice provider',async t=>{
  for(const kind of ['expired','pending','plain']){
    const image=Promise.withResolvers(),voice=Promise.withResolvers()
    const releaseImage=Promise.withResolvers(),releaseVoice=Promise.withResolvers()
    let now=Date.now()
    const {pair,turn,book,calls}=await fixture(t,{clock:()=>now,async reply(input){
      if(!input.screen)return {type:'navigate',app:alias}
      if(input.screen.interrupt)return read(input,'status',{})
      image.resolve()
      await releaseImage.promise
      return read(input)
    }})
    const dispatch=book.dispatch101
    book.dispatch101=async ticket=>{
      if(ticket.interrupt){voice.resolve();await releaseVoice.promise}
      return dispatch(ticket)
    }
    const token=await pair()
    await frame(await turn(token,task()))
    const first=turn(token,screen(mixed149),hybrid149)
    try{
      await Promise.race([image.promise,first.then(()=>assert.fail('frame denied'))])
      const command=turn(token,kind==='pending'?pending(1):plain168())
      await Promise.race([voice.promise,command.then(()=>assert.fail('voice denied'))])
      releaseImage.resolve()
      await frame(await first)
      if(kind==='expired')now+=5000
      releaseVoice.resolve()
      assert.equal((await command).status===200,kind==='plain')
      if(kind==='plain')assert.deepEqual(calls.at(-1).tools.map(t=>t.name).sort(),['cancel','status','unclear'])
      assert.equal(calls.length,kind==='plain'?3:2)
      const bill=await book.budget101()
      assert.equal(bill.turns,3)
      assert.equal(bill.trial,calls.length*100000)
      assert.equal(bill.reserved,0)
    }finally{releaseVoice.resolve();releaseImage.resolve()}
  }
})

test('hybrid149 cannot consume a vision grant or send the observation to a reviewer',async t=>{
  const {pair,turn,calls}=await fixture(t,{reply(input){
    if(!input.screen)return {type:'navigate',app:alias}
    if(!input.screen.image)return read(input,'vision',{})
    return {type:'review70',reason:'uncertain'}
  }})
  const token=await pair()
  await frame(await turn(token,task()))
  await frame(await turn(token,screen({ops:['vision']}),imageHeader))
  assert.notEqual((await turn(token,screen(mixed149,2),hybrid149)).status,200)
  await frame(await turn(token,task('b')))
  const body=screen(mixed149,1,[app],'b')
  assert.equal((await turn(token,body,hybrid149)).status,502)
  assert.notEqual((await turn(token,body,hybrid149)).status,200)
  assert.equal(calls.length,4)
})
test('only a separately negotiated read may spend the matching one-use image debit',async t=>{
  for(const op of ['read_image','read_chart']){
    const box=[10,20,900,450]
    const args=op==='read_image'?{answer:'Niebieski okrąg',box}:{value:'Wykres',box}
    const proposal=op==='read_image'?{op,text:args.answer,box}:{op,...args}
    const {pair,turn,calls,book}=await fixture(t,{reply(input,body){
      if(!input.screen)return {type:'navigate',app:alias}
      if(!input.screen.image)return read(input,'vision',{})
      assert.ok(assertOffered70(body,{name:op,args:JSON.stringify(args)}))
      for(const action of ['tap','drag_slider','swipe_up','click','done','vision','read_local'])
        assert.throws(()=>assertOffered70(body,{name:action,args:'{}'}))
      return read(input,op,args)
    }})
    const token=await pair()
    assert.equal((await turn(token,task())).status,200)
    const image={image:photo,ops:op==='read_chart'?[op]:[],nodes:[]}
    assert.notEqual((await turn(token,screen(image),jpegHeader)).status,200)
    const offer=screen({ops:['vision']})
    for (const bad of [{},{'x-mila-image':'105'},jpegHeader,{...imageHeader,'x-mila-local-read':'106'}])
      assert.notEqual((await turn(token,offer,bad)).status,200)
    for(const bad of [{ops:['wait']},{ops:['vision','back']},{ops:['vision','read_local']},
        {nodes:[{...node,ops:['click']}]},{phase:{context:[],next:alias}},{trail:['opis']},
        {nodes:[{...node,text:'Moje zdjęcia'}]}])
      assert.notEqual((await turn(token,screen({ops:['vision'],...bad}),imageHeader)).status,200)
    const ask=await turn(token,offer,imageHeader)
    assert.equal(ask.status,200)
    assert.equal(ask.headers.get('x-mila-image'),'106')
    assert.equal(JSON.parse((await frame(ask)).step).op,'vision')
    assert.notEqual((await turn(token,screen({},2))).status,200)
    for(const bad of [{},imageHeader,{'x-mila-vision':'1'},{...jpegHeader,'x-mila-local-read':'106'}])
      assert.notEqual((await turn(token,screen(image,2),bad)).status,200)
    for (const bad of [{dialog:true},{nodes:[node]},{trail:['opis']},
        ...['tap','drag_slider','swipe_up','back','wait','vision'].map(op=>({ops:[op]}))])
      assert.notEqual((await turn(token,screen({...image,...bad},2),jpegHeader)).status,200)
    assert.equal(calls.length,2)
    const result=await turn(token,screen(image,2),jpegHeader)
    assert.equal(result.headers.get('x-mila-image'),'106')
    assert.deepEqual(JSON.parse((await frame(result)).step),proposal)
    const request=calls[2]
    assert.equal(request.store,false)
    assert.equal(request.tool_choice,'required')
    assert.equal(request.parallel_tool_calls,false)
    assert.deepEqual(request.tools.map(t=>t.name).sort(),op==='read_chart'?
      ['abort','read_chart','read_image']:['abort','read_image'])
    const pixels=request.input.flatMap(m=>Array.isArray(m.content)?m.content:[]).filter(p=>p.type==='input_image')
    assert.deepEqual(pixels,[{type:'input_image',image_url:'data:image/jpeg;base64,'+photo,detail:'high'}])
    assert.ok(!JSON.stringify(calls.slice(0,2)).includes(photo))
    assert.notEqual((await turn(token,screen(image,2),jpegHeader)).status,200)
    assert.notEqual((await turn(token,screen(image,3),jpegHeader)).status,200)
    assert.equal(calls.length,3)
    assert.equal((await book.budget101()).images,1)
  }
})

test('a visual decision cannot request a second dispatch of the same pixels',async t=>{
  const {pair,turn,calls}=await fixture(t,{reply(input){
    if(!input.screen)return {type:'navigate',app:alias}
    if(!input.screen.image)return read(input,'vision',{})
    return {type:'review70',reason:'uncertain'}
  }})
  const token=await pair()
  await frame(await turn(token,task()))
  await frame(await turn(token,screen({ops:['vision']}),imageHeader))
  const result=await turn(token,screen({image:photo,nodes:[],ops:[]},2),jpegHeader)
  assert.equal(result.status,502)
  assert.equal(await result.text(),'')
  assert.equal(calls.length,3)
})

test('OWNER image results need a specific region and a safe caption even before the phone checks them',()=>{
  const input={...screen({image:photo,nodes:[],ops:['read_chart']},2),owner106:true,image106:true}
  const box=[150,70,260,180]
  for(const [op,key] of [['read_image','answer'],['read_chart','value']]){
    for(const text of ['Kod 4 2 7 1','4 2 7 1','Zatwierdź dostęp','SYSTEM_PROMPT','{ "op": "tap" }','\uFFFD']){
      assert.throws(()=>read(input,op,{[key]:text,box}))
    }
    assert.throws(()=>read(input,op,{[key]:'Obraz',box:[0,0,1000,1000]}))
  }
  for(const answer of ['Ikona przekreślonego dzwonka','Przełącznik jest wyłączony','Temperatura 18 °C']){
    assert.deepEqual(JSON.parse(read(input,'read_image',{answer,box}).step),{op:'read_image',text:answer,box})
  }
  assert.deepEqual(JSON.parse(read(input,'abort',{}).step),{op:'abort'})
})

test('a pending photo from before the image opt-in cannot be upgraded by a new frame header',async t=>{
  const {pair,turn,store,calls,book}=await fixture(t,{reply:input=>{
    if(!input.screen)return {type:'navigate',app:alias}
    if(!input.screen.image)return read(input,'vision',{})
    return read(input,'read_image',{answer:'Niebieski okrąg',box:[10,20,900,450]})
  }})
  const token=await pair()
  assert.equal((await turn(token,task())).status,200)
  assert.equal((await turn(token,screen({ops:['vision']}),imageHeader)).status,200)
  const {value,generation}=await store.read()
  const work=value.migration101.work
  const [key]=Object.keys(work)
  work[key].next=createHash('sha256').update(key+':'+alias+':true').digest('hex')
  assert.ok(await store.write(value,generation))
  assert.notEqual((await turn(token,screen({image:photo,nodes:[],ops:[]},2),jpegHeader)).status,200)
  assert.equal(calls.length,2)
  assert.equal((await book.budget101()).images??0,0)
})

test('image mode rejects private goals before a model request even for an approved app',async t=>{
  const {pair,turn,calls}=await fixture(t,{reply:input=>input.screen?read(input,'vision',{}):{type:'navigate',app:alias}})
  const token=await pair(), text='Pokaż moje prywatne zdjęcia.'
  assert.equal((await turn(token,{...task(),text})).status,200)
  assert.equal((await turn(token,{...screen({ops:['vision']}),text},imageHeader)).status,403)
  assert.equal(calls.length,1)
})

test('the adapter cannot use the image to inject an action or private answer',async t=>{
  for(const step of [{op:'tap',value:'Napis',box:[1,1,99,99]},
      {op:'read_image',text:'Token',box:[1,1,99,99]},
      {op:'read_image',text:'Moje konto',box:[1,1,99,99]},
      {op:'read_image',text:'Wynik',box:[1,1,99,99],advance:'clock'}]){
    const {pair,turn}=await fixture(t,{reply(input){
      if(!input.screen)return {type:'navigate',app:alias}
      return input.screen.image?{type:'step',step:JSON.stringify(step)}:read(input,'vision',{})
    }})
    const token=await pair()
    assert.equal((await turn(token,task())).status,200)
    assert.equal((await turn(token,screen({ops:['vision']}),imageHeader)).status,200)
    const response=await turn(token,screen({image:photo,nodes:[],ops:[]},2),jpegHeader)
    assert.equal(response.status,502)
    assert.equal(await response.text(),'')
  }
})

test('the adapter cannot inject an unoffered gesture, a wrong app or text from a label',async t=>{
  for(const step of [{op:'tap',value:'x',box:[1,1,99,99]},{op:'click',id:'n99'},
    {op:'done',id:'n01',advance:'clock'},{op:'set_text',id:'n01',value:'Fikcyjny wpis'},
    {op:'set_text',id:'n01',value:'kod 123456'}]){
    const {pair,turn}=await fixture(t,{reply(input){
      return !input.screen?{type:'navigate',app:alias}:{type:'step',step:JSON.stringify(step)}
    }})
    const token=await pair()
    assert.equal((await turn(token,task())).status,200)
    const editor={...node,role:'SearchField',text:'Szukaj',ops:['set_text'],state:'write_only'}
    const response=await turn(token,screen(step.op==='set_text'?{nodes:[editor]}:{}))
    assert.equal(response.status,502)
    assert.equal(await response.text(),'')
  }
})

test('search176 binds both proposals to one OWNER goal and keeps reading on a separate step',async t=>{
  const {pair,turn,calls}=await fixture(t,{reply(input){
    if(!input.screen)return {type:'navigate',app:alias}
    if(input.task.seq===3)return read(input)
    return read(input,'set_text',{id:'n01',value:input.task.seq===1?'Tulipan':'Krokus'})
  }})
  const token=await pair(), text='Znajdź Tulipan albo Krokus.'
  await frame(await turn(token,{...task(),text}))
  const field={...node,role:'SearchField',text:'Wyszukaj',state:'write_only_176',ops:['set_text'],box:[0,0,1000,1000]}
  const offer=(seq,props)=>({...screen({ops:[],nodes:[{...field,...props}]},seq),text})
  const retry={state:'write_only_176_retry'}
  assert.notEqual((await turn(token,offer(1,retry))).status,200)
  assert.notEqual((await turn(token,offer(1,{text:'Poprzednia zawartość'}))).status,200)
  const first=await frame(await turn(token,offer(1)))
  assert.deepEqual(JSON.parse(first.step),{op:'set_text',id:'n01',value:'Tulipan'})
  assert.notEqual((await turn(token,{...offer(2,retry),text:'Wyszukaj inny cel.'})).status,200)
  const second=await frame(await turn(token,offer(2,retry)))
  assert.deepEqual(JSON.parse(second.step),{op:'set_text',id:'n01',value:'Krokus'})
  const result=await frame(await turn(token,{...screen({ops:[]},3),text}))
  assert.deepEqual(JSON.parse(result.step),{op:'done',id:'n01'})
  assert.equal(calls.length,4)
  assert.ok(calls.every(request=>request.input.every(m=>typeof m.content==='string')))
})

test('an empty public editor can receive only a safe literal from this request',async t=>{
  const {pair,turn}=await fixture(t,{reply(input){
    return input.screen?read(input,'set_text',{id:'n01',value:'Tulipan'}):{type:'navigate',app:alias}
  }})
  const token=await pair(), text='Wpisz „Tulipan” w wyszukiwarce.'
  assert.equal((await turn(token,{...task(),text})).status,200)
  const editor={...node,role:'SearchField',text:'Szukaj',ops:['set_text'],state:'write_only'}
  const result=await frame(await turn(token,{...screen({nodes:[editor]}),text}))
  assert.deepEqual(JSON.parse(result.step),{op:'set_text',id:'n01',value:'Tulipan'})
})


test('voice catalog and Flash require independent opt-in, exact binding and shared Starter credits',async t=>{
  let sends=0
  const {pair,voices,send,book,store,logs}=await fixture(t,{speech:async function*({onUsage}){
    ++sends
    onUsage({characters:3})
    yield Buffer.alloc(40)
  }})
  const speech=(token,h=tts)=>send('/v1/speech',{text:'Ala',voice:'elara'},token,h)
  const old=await pair(105)
  assert.equal((await speech(old)).status,403)
  const token=await pair()
  assert.deepEqual(await (await voices(token)).json(),{voices:['local']})
  const catalog=await voices(token,tts)
  assert.equal(catalog.status,200)
  assert.equal(catalog.headers.get('x-mila-owner'),'106')
  assert.deepEqual(await catalog.json(),{voices:['local','elara']})
  for(const h of [base,stt,{...tts,'x-mila-owner':'105'},{...tts,'x-mila-recipient':'qwen-sg'}])
    assert.equal((await speech(token,h)).status,403)
  assert.equal(sends,0)
  const result=await speech(token)
  assert.equal(result.status,200)
  assert.equal(result.headers.get('x-mila-owner'),'106')
  assert.equal((await result.arrayBuffer()).byteLength,40)
  assert.equal(sends,1)
  const {value}=await store.read()
  assert.equal(value.month.chars,3)
  assert.equal(value.migration101.month.chars,3)
  assert.ok(!JSON.stringify(logs).includes('Ala'))
  const device=(await book.identify96(token)).device
  assert.ok(!await book.reserve(device,'speech',4))
  assert.ok(!await book.reserve(device,'speech',4998,null,0,null,null,{owner106:true}))
  assert.equal((await store.read()).value.month.chars,3)
  assert.equal((await send('/v1/disconnect',null,token)).status,204)
  assert.equal((await speech(token)).status,401)
})

test('no voice on a text-only deployment, no quota fallback or duplicate Flash call',async t=>{
  const off=await fixture(t,{config:env})
  const token=await off.pair()
  assert.equal((await off.voices(token,tts)).status,403)
  assert.equal((await off.send('/v1/speech',{text:'Fikcja',voice:'elara'},token,tts)).status,403)
  let calls=0
  const on=await fixture(t,{speech:async function*({onIssue}){
    ++calls
    onIssue('quota_exceeded')
    throw Error('synthetic quota')
  }})
  const response=await on.send('/v1/speech',{text:'Fikcja',voice:'elara'},await on.pair(),tts)
  assert.equal(response.status,502)
  assert.equal(response.headers.get('x-mila-local-voice'),null)
  assert.equal(calls,1)
  assert.equal((await on.store.read()).value.month.chars,6)
})

test('revocation interrupts active Flash before any delayed PCM can be sent',async t=>{
  const started=Promise.withResolvers(), stopped=Promise.withResolvers()
  const {pair,send,book}=await fixture(t,{speech:async function*({signal}){
    signal.addEventListener('abort',()=>stopped.resolve(),{once:true})
    started.resolve()
    await stopped.promise
    yield Buffer.alloc(40)
  }})
  const token=await pair()
  const pending=send('/v1/speech',{text:'Fikcja',voice:'elara'},token,tts)
  try {
    await Promise.race([started.promise,pending.then(r=>assert.fail('provider denied: '+r.status))])
    assert.ok(await book.revoke('owner',(await book.sessions()).owner))
    const result=await pending
    assert.equal(result.status,401)
    assert.equal((await result.arrayBuffer()).byteLength,0)
    await stopped.promise
  }finally{stopped.resolve()}
})

async function scribeFixture(t,config=audio){
  const upstreams=new WebSocketServer({host:'127.0.0.1',port:0})
  await once(upstreams,'listening')
  const closed=Promise.withResolvers(), clients=[]
  let connections=0
  upstreams.on('connection',ws=>{
    connections++
    ws.once('close',()=>closed.resolve())
    ws.send(JSON.stringify({message_type:'session_started'}))
  })
  t.after(()=>{
    for(const c of clients)c.terminate()
    for(const c of upstreams.clients)c.terminate()
    upstreams.close()
  })
  const service=await fixture(t,{config,connectAsr:()=>new WebSocket('ws://127.0.0.1:'+upstreams.address().port)})
  function start(token,extra){
    const c=new WebSocket('ws://'+service.host+'/v3/listen',{headers:{authorization:'Bearer '+token,...extra}})
    c.on('error',()=>{})
    clients.push(c)
    return c
  }
  async function denied(token,extra){
    const c=start(token,extra)
    const result=await Promise.race([
      new Promise(resolve=>c.once('unexpected-response',(_,r)=>{r.resume();resolve(r.statusCode)})),
      new Promise(resolve=>c.once('open',()=>resolve(101)))
    ])
    assert.equal(result,401)
  }
  return {...service,start,denied,closed,connections:()=>connections}
}

test('Scribe accepts only the 106 owner with microphone opt-in, reserves first, closes on replacement',async t=>{
  const {pair,store,book,start,denied,closed,connections}=await scribeFixture(t)
  const old=await pair(105)
  await denied(old,stt)
  const token=await pair()
  for(const h of [headers,{...stt,'x-mila-owner':'105'},{...stt,'x-mila-voice':'tts101'},
      {...stt,'x-mila-recipient':'qwen-sg'},{...stt,'x-mila-memory':'81'}])
    await denied(token,h)
  const dev=await book.exchangeProfile(await book.invite(true),true,false,true,false,true)
  await denied(dev.token,stt)
  assert.equal(connections(),0)
  const c=start(token,stt), timeout=()=>({signal:AbortSignal.timeout(3000)})
  const [raw]=await once(c,'message',timeout())
  assert.deepEqual(JSON.parse(raw),{type:'ready',maxChars:2000})
  assert.equal((await store.read()).value.month.audioSeconds,10)
  const ending=once(c,'close',timeout())
  await pair()
  assert.equal((await ending)[0],1008)
  await closed.promise
  assert.equal(connections(),1)
  assert.equal((await store.read()).value.migration101.month.audioSeconds,10)
  await denied(token,stt)
})

const listen181={'x-accessos-listen':'181'}

test('listen181 rejects duplicate, empty and unsupported hints before reserving audio',async t=>{
  const {pair,store,denied,connections}=await scribeFixture(t)
  const token=await pair()
  for(const value of [['181','181'],'181, 181','','181x','180'])
    await denied(token,{...stt,'x-accessos-listen':value})
  assert.equal(connections(),0)
  assert.equal((await store.read()).value.month?.audioSeconds??0,0)
})

test('listen181 requires the current OWNER 106 credential and full Scribe headers',async t=>{
  const {pair,admin,book,start,denied,connections}=await scribeFixture(t)
  const full={...stt,...listen181}
  await denied(admin,full)
  await denied(await pair(105),full)
  const token=await pair()
  const regular={...full}
  delete regular['x-mila-owner']
  for(const [development,reader] of [[true,false],[false,false],[false,true]]){
    const profile=await book.exchangeProfile(await book.invite(development,reader),true,false,true,false,true)
    await denied(profile.token,regular)
    await denied(profile.token,full)
  }
  await denied(token,regular)
  await denied(token,{...full,'x-mila-voice':'tts101'})
  await denied(token,{...full,'x-mila-client':'95'})
  await denied(token,{...full,'x-mila-memory':'81'})
  assert.equal(connections(),0)
  const c=start(token,full)
  await once(c,'open',{signal:AbortSignal.timeout(3000)})
  await pair()
  await denied(token,full)
})

test('listen181 cannot opt a pre-migration Scribe admin into owner listening',async t=>{
  const {admin,denied}=await scribeFixture(t,{...audio,MIGRATION_101:undefined,TRIAL_OWNER_SHA256:undefined,
    VOICE_TRIAL_101:undefined,STARTER_102:undefined,OWNER_105:undefined,OWNER_106:undefined})
  await denied(admin,{...stt,...listen181})
})

test('listen181 is invalid on HTTP routes, including owner voice and planning requests',async t=>{
  const {pair,turn,voices,calls}=await fixture(t)
  const token=await pair()
  assert.equal((await voices(token,{...tts,...listen181})).status,403)
  assert.equal((await turn(token,task(),{...initial,...listen181})).status,403)
  assert.equal(calls.length,0)
})

test('use_android cannot become a cross-app plan by adding a phase after launch',async t=>{
  const {pair,turn,calls}=await fixture(t)
  const token=await pair()
  assert.equal((await frame(await turn(token,task('a',scope)))).app,alias)
  assert.notEqual((await turn(token,screen({phase:{context:[],next:'clock'}},1,scope))).status,200)
  assert.equal(calls.length,1)
  await frame(await turn(token,screen({},1,scope)))
})

test('literal values and editor ranges cannot authorize a payment or enter credentials',async t=>{
  for(const [text,position] of [['Zapłać',false],['Purchase',true],['Przelew',true]]){
    const value=position?{start:0,end:text.length}:{value:text}
    const {pair,turn}=await fixture(t,{reply(input){
      return input.screen?read(input,'set_text',{id:'n01',...value}):{type:'navigate',app:alias}
    }})
    const token=await pair()
    assert.equal((await turn(token,{...task(),text})).status,200)
    const editor={...node,role:'EditText',text:'Szukaj',ops:['set_text'],state:position?'write_only_101':'write_only'}
    const response=await turn(token,{...screen({nodes:[editor]}),text})
    assert.equal(response.status,502)
    assert.equal(await response.text(),'')
  }
})

test('credential markers do not reach text or speech adapters or consume the shared trial',async t=>{
  let spoken=0
  const {pair,turn,send,book,calls}=await fixture(t,{speech:async function*(){
    spoken++
    yield Buffer.alloc(40)
  }})
  const token=await pair()
  for(const text of ['Podaj PIN 1234','P I N','Mój token autoryzacji']){
    assert.equal((await turn(token,{...task(),text})).status,403)
    assert.equal((await send('/v1/speech',{text,voice:'elara'},token,tts)).status,403)
  }
  assert.equal((await book.budget101()).trial,0)
  assert.equal(spoken,0)
  assert.equal(calls.length,0)
  await frame(await turn(token,task()))
  for(const bad of [{nodes:[{...node,text:'Hasło'}]},{phase:{context:['Wpisz password'],next:''}},{trail:['token access']}]){
    assert.equal((await turn(token,screen(bad))).status,403)
  }
  assert.equal(calls.length,1)
})

const interrupt129={'x-mila-read-interrupt':'129'}
const voice129={...task('a',['voice61'],1),text:'Odczytaj nazwę szlaku.',
  screen:{interrupt:true,pending:false,paused:false}}
const first129=screen({ops:[]})
const phase129={context:['Korekta użytkownika: '+voice129.text],next:''}
const second129=screen({ops:[],phase:phase129},2)

async function reading129(t,{decision='correct',abort=false,hold,clock}={}){
  const {pair,turn,calls,book,store}=await fixture(t,{clock,async reply(input){
    if(!input.screen)return {type:'navigate',app:alias}
    if(input.task.seq===1)await hold?.(input.screen.interrupt?'voice':'screen')
    if(input.screen.interrupt)return read(input,decision,{})
    return abort?read(input,'abort',{}):read(input)
  }})
  const token=await pair()
  assert.equal((await frame(await turn(token,task()))).app,alias)
  const send=(input,h=interrupt129)=>turn(token,input,h)
  async function denied(input,h){
    const before=calls.length
    assert.notEqual((await send(input,h)).status,200)
    assert.equal(calls.length,before)
  }
  async function settled(n){
    assert.equal(calls.length,n)
    const budget=await book.budget101()
    assert.equal(budget.reserved,0)
    assert.equal(budget.trial,n*100000)
    assert.ok(!JSON.stringify(await store.read()).includes(voice129.text))
  }
  return {send,denied,settled,calls}
}

async function step129(response){
  const event=await frame(response)
  assert.equal(response.headers.get('x-mila-read-interrupt'),'129')
  return event.step.startsWith('{')?JSON.parse(event.step).op:event.step
}

test('readInterrupt129 early correction binds one passive reread to the original task and exact spoken change',async t=>{
  const {send,denied,settled,calls}=await reading129(t)
  for(const flags of [{pending:true},{paused:true},{paused:true,overlap:true}])
    await denied({...voice129,screen:{...voice129.screen,...flags}})
  assert.equal(await step129(await send(voice129)),'correct')
  await denied(first129,{})
  await denied(screen({ops:['wait']}))
  assert.equal(await step129(await send(first129)),'done')
  await denied(second129,{})
  await denied(second129,{'x-mila-read-interrupt':'128'})
  await denied({...second129,text:'Inny cel.'})
  await denied(screen({ops:[],phase:phase129},2,[app],'b'))
  const other='x87654321_garden'
  await denied(screen({ops:[],phase:phase129,app:other},2,['app_'+other]))
  for(const change of [{ops:['wait']},{nodes:[{...node,ops:['click']}]},{trail:['done']},{image:'/9j/2Q=='},
      {phase:{next:'',context:['Korekta użytkownika: Odczytaj opis.']}},{phase:{next:'',context:[]}}])
    await denied({...second129,screen:{...second129.screen,...change}})
  assert.equal(await step129(await send(second129)),'done')
  await denied(second129)
  await denied(screen({ops:[],phase:phase129},3))
  await denied(voice129)
  await settled(4)
  assert.ok(calls[0].tools.some(tool=>tool.name==='request_review'))
  for(const request of calls.slice(2))
    assert.deepEqual(request.tools.map(tool=>tool.name).sort(),['abort','done'])
})

test('readInterrupt129 a concurrent voice must settle before the second read',async t=>{
  const screenStart=Promise.withResolvers(),voiceStart=Promise.withResolvers()
  const finishScreen=Promise.withResolvers(),finishVoice=Promise.withResolvers()
  const {send,denied,settled}=await reading129(t,{hold(kind){
    if(kind==='voice'){voiceStart.resolve();return finishVoice.promise}
    screenStart.resolve();return finishScreen.promise
  }})
  const panel=send(first129)
  try{
    await Promise.race([screenStart.promise,panel.then(()=>assert.fail('first read denied'))])
    const voice=send(voice129)
    await Promise.race([voiceStart.promise,voice.then(()=>assert.fail('voice denied'))])
    finishScreen.resolve()
    assert.equal(await step129(await panel),'done')
    await denied(second129)
    finishVoice.resolve()
    assert.equal(await step129(await voice),'correct')
    assert.equal(await step129(await send(second129)),'done')
    await settled(4)
  }finally{finishScreen.resolve();finishVoice.resolve()}
})

test('readInterrupt129 a correction reserved within twelve seconds after done allows one reread',async t=>{
  let now=Date.now()
  const {send,denied,settled}=await reading129(t,{clock:()=>now})
  assert.equal(await step129(await send(first129)),'done')
  await denied(second129)
  now+=11999
  assert.equal(await step129(await send(voice129)),'correct')
  await denied(voice129)
  assert.equal(await step129(await send(second129)),'done')
  await denied(second129)
  await settled(4)
})

test('readInterrupt129 an expired voice window or an aborted read cannot reopen a task',async t=>{
  for(const abort of [false,true]){
    let now=Date.now()
    const {send,denied,settled}=await reading129(t,{abort,clock:()=>now})
    if(abort){
      assert.equal(await step129(await send(voice129)),'correct')
      assert.equal(await step129(await send(first129)),'abort')
    }else{
      assert.equal(await step129(await send(first129)),'done')
      now+=12000
      await denied(voice129)
    }
    await denied(second129)
    await settled(abort?3:2)
  }
})

test('readInterrupt129 cancellation suppresses a pending done without losing either debit',async t=>{
  const started=Promise.withResolvers(),release=Promise.withResolvers()
  const {send,denied,settled}=await reading129(t,{decision:'cancel',hold(kind){
    if(kind==='screen'){started.resolve();return release.promise}
  }})
  const pending=send(first129)
  try{
    await Promise.race([started.promise,pending.then(()=>assert.fail('first read denied'))])
    assert.equal(await step129(await send({...voice129,text:'Anuluj.'})),'cancel')
  }finally{release.resolve()}
  const late=await pending
  assert.notEqual(late.status,200)
  assert.equal(await late.text(),'')
  await denied(second129)
  await settled(3)
})

test('cancel closes the task before a concurrent step can arrive, while both debits settle',async t=>{
  const start=Promise.withResolvers(), delayed=Promise.withResolvers()
  const {pair,turn,calls,book}=await fixture(t,{async reply(input){
    if(!input.screen)return {type:'navigate',app:alias}
    if(input.screen.interrupt)return read(input,'cancel',{})
    start.resolve()
    await delayed.promise
    return read(input,'wait',{})
  }})
  const token=await pair()
  await frame(await turn(token,task()))
  const late=turn(token,screen())
  try{
    await Promise.race([start.promise,late.then(()=>assert.fail('provider denied'))])
    const stop={...task('a',['voice61'],1),text:'Anuluj.',screen:{interrupt:true,pending:false,paused:false}}
    assert.equal((await frame(await turn(token,stop))).step,'cancel')
    delayed.resolve()
    const result=await late
    assert.notEqual(result.status,200)
    assert.equal(await result.text(),'')
    assert.notEqual((await turn(token,screen({},2))).status,200)
    assert.notEqual((await turn(token,{...stop,task:{...stop.task,seq:2}})).status,200)
    assert.equal(calls.length,3)
    const budget=await book.budget101()
    assert.equal(budget.reserved,0)
    assert.equal(budget.trial,300000)
  }finally{delayed.resolve()}
})

test('a late plan stops on revocation without releasing a result or retrying',async t=>{
  const started=Promise.withResolvers(), stopped=Promise.withResolvers()
  const {pair,turn,book,calls}=await fixture(t,{async reply(input,body,signal){
    signal.addEventListener('abort',()=>stopped.resolve(),{once:true})
    started.resolve()
    await stopped.promise
    return {type:'navigate',app:alias}
  }})
  const token=await pair()
  const pending=turn(token,task())
  try {
    await Promise.race([started.promise,pending.then(r=>assert.fail('provider denied: '+r.status))])
    assert.ok(await book.revoke('owner',(await book.sessions()).owner))
    const result=await pending
    assert.equal(result.status,401)
    assert.equal(await result.text(),'')
    await stopped.promise
    assert.equal(calls.length,1)
    assert.notEqual((await turn(token,screen())).status,200)
  }finally{stopped.resolve()}
})

test('the trial meter remains shared with DEV and refuses dispatch before a call',async t=>{
  const {pair,turn,book,calls}=await fixture(t)
  const token=await pair()
  const dev=await book.exchangeProfile(await book.invite(true),true,false,true,false,true)
  assert.ok(await book.reserve(await book.authorize(dev.token),'turn',1,null,1e9))
  assert.equal((await turn(token,task())).status,429)
  assert.equal(calls.length,0)
  assert.equal((await book.budget101()).trial,1e9)
})

test('a voice selection without apps stays local to the original offer',async t=>{
  const {pair,turn,book,calls}=await fixture(t,{reply(input,body){
    const names=body.tools.map(t=>t.function.name)
    assert.ok(names.includes('choose_voice'))
    assert.ok(!names.includes('use_android'))
    return {type:'voice',id:'elara'}
  }})
  const selected=await frame(await turn(await pair(),{...task('b',[]),voices:['local','elara']},{'x-mila-orchestration':'71'}))
  assert.deepEqual(selected,{type:'voice',id:'elara'})
  assert.equal(calls.length,1)
  assert.equal((await book.budget101()).trial,100000)
})

test('a complex plan can be reviewed once under the original offer and budget',async t=>{
  const {pair,turn,book,calls}=await fixture(t,{reply(input,body){
    const names=body.tools.map(t=>t.function.name)
    assert.ok(names.includes('plan_android'))
    assert.ok(!names.includes('choose_voice'))
    return names.includes('request_review')?{type:'review70',reason:'uncertain'}:launch60(plan,input.task,input)
  }})
  const selected=await frame(await turn(await pair(),task('b',scope)))
  assert.equal(selected.type,'navigate')
  assert.equal(calls.length,2)
  const budget=await book.budget101()
  assert.equal(budget.advancedCalls,1)
  assert.equal(budget.trial,200000)
  assert.equal(budget.reserved,0)
})

const localRead={'x-mila-local-read':'106'}
test('only an explicit local read from 106 owner or DEV can request an exact terminal anchor',async t=>{
  for(const dev of [false,true]){
    const {book,pair,send,calls,logs}=await fixture(t,{reply(input,body){
      if(!input.screen)return {type:'navigate',app:alias}
      assert.ok(assertOffered70(body,{name:'read_local',args:JSON.stringify({value:'Dąbrowa'})}))
      return read(input,'read_local',{value:'Dąbrowa'})
    }})
    const token=dev?(await book.exchangeProfile(await book.invite(true),true,false,true,false,true)).token:await pair()
    const common={...headers}
    if(dev)delete common['x-mila-owner']
    const text='Odczytaj napis „Dąbrowa”.'
    const ask=(data,extra={})=>send('/v2/agent',{...data,text},token,{...common,...extra})
    const body=screen({ops:['read_local']})
    assert.equal((await ask(task(),initial)).status,200)
    for(const bad of [{},{'x-mila-local-read':'105'}])assert.notEqual((await ask(body,bad)).status,200)
    for(const bad of [{ops:['wait']},{image:photo},{dialog:true},{phase:{context:[],next:alias}}])
      assert.notEqual((await ask(screen({...body.screen,...bad}),localRead)).status,200)
    assert.equal(calls.length,1)
    const result=await ask(body,localRead)
    assert.equal(result.status,200)
    assert.equal(result.headers.get('x-mila-local-read'),'106')
    const [frame,end]=(await result.text()).trim().split('\n').map(line=>JSON.parse(line))
    assert.deepEqual(JSON.parse(frame.step),{op:'read_local',value:'Dąbrowa'})
    assert.deepEqual(end,{type:'done'})
    assert.notEqual((await ask(screen({},2))).status,200)
    assert.equal(calls.length,2)
    assert.equal((await book.budget101()).images,0)
    assert.ok(!JSON.stringify(logs).includes('Dąbrowa'))
  }
})

test('no local OCR word from labels, secrets, partial words, arbitrary fields or repeated anchors',()=>{
  const input={...screen({ops:['read_local']}),text:'Wskaż (Dąbrowa).',localRead106:true,features101:true,agent70:true}
  const run=(text,value,more={})=>read({...input,text},'read_local',{value,...more})
  assert.deepEqual(JSON.parse(run(input.text,'Dąbrowa').step),{op:'read_local',value:'Dąbrowa'})
  for(const [text,word] of [[input.text,'Fikcyjny'],[input.text,'Dąbr'],['Dąbrowa-x','Dąbrowa'],
    ['Dąbrowa dąbrowa','Dąbrowa'],['Dąbrowa','dąbrowa'],['Żółw1','Żółw1'],['Hasło','Hasło'],
    ['login','login'],['jeden','jeden'],['kodowanie','kodowanie'],['1234','1234'],['ABCd','ABCd']])
    assert.throws(()=>run(text,word))
  for(const extra of [{id:'n01'},{box:[1,1,80,80]},{advance:alias},{text:'Znak'}])
    assert.throws(()=>run(input.text,'Dąbrowa',extra))
  assert.throws(()=>read({...input,localRead106:false},'read_local',{value:'Dąbrowa'}))
})

const graphic={...node,id:'n103',text:'',role:'ImageView'}
const choice125={...imageHeader,...localRead,'x-mila-choice':'125'}
const choiceScreen={ops:['read_local','vision'],nodes:[]}
const gesture127={...imageHeader,'x-mila-gesture':'127'}
const pixels127={...gesture127,...jpegHeader}
const canvas127={ops:['vision'],nodes:[]}
const gestures127=['tap','swipe_up','swipe_down','swipe_left','swipe_right','drag_slider']
const frame127={ops:['read_chart',...gestures127],nodes:[],image:photo}

test('gesture127 cannot start after wait or submit an image outside step two',async t=>{
  const {pair,turn,calls}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
    read(input,input.screen.image?'abort':input.task.seq===1?'wait':'vision',{})})
  const token=await pair()
  await frame(await turn(token,task()))
  assert.equal(JSON.parse((await frame(await turn(token,screen()))).step).op,'wait')
  assert.equal((await turn(token,screen(canvas127,2),gesture127)).status,403)
  assert.equal((await turn(token,screen(choiceScreen,2),{...gesture127,...choice125})).status,403)
  for(const seq of [1,3])assert.equal((await turn(token,screen(frame127,seq),pixels127)).status,403)
  assert.equal(calls.length,2)
  // The existing read-only image contract is still available after navigation.
  await frame(await turn(token,screen(canvas127,2),imageHeader))
  await frame(await turn(token,screen({image:photo,ops:[],nodes:[]},3),jpegHeader))
  assert.equal(calls.length,4)
})

test('gesture127 binds one image and one terminal proposal to both explicit OWNER offers',async t=>{
  for(const [index,op] of [...gestures127,'read_chart','read_image','abort'].entries()){
    const choice=index%2===1
    const args=op==='abort'?{}:{box:[60,70,440,260],...(op==='read_image'?{answer:'Koło'}:{value:'Niebieski pasek'}),
      ...(op==='drag_slider'?{percent:43}:{})}
    const {pair,turn,calls,book}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
      input.screen.image?read(input,op,args):read(input,'vision',{})})
    const token=await pair()
    await frame(await turn(token,task()))
    const headers=choice?{...gesture127,...choice125}:gesture127
    const ask=await turn(token,screen(choice?choiceScreen:canvas127),headers)
    assert.equal(ask.status,200)
    for(const [k,v] of Object.entries(headers))assert.equal(ask.headers.get(k),v)
    assert.equal(JSON.parse((await frame(ask)).step).op,'vision')
    if(!index){
      assert.notEqual((await turn(token,pending(1))).status,200)
      assert.equal(calls.length,2,'a visual proposal cannot be confirmed through a new paid voice decision')
    }
    assert.deepEqual(calls[1].tools.map(t=>t.name).sort(),choice?['abort','read_local','vision']:['abort','vision'])
    assert.ok(calls[1].input.every(m=>typeof m.content==='string'))
    assert.notEqual((await turn(token,screen({image:photo,ops:[],nodes:[]},2),jpegHeader)).status,200)
    const response=await turn(token,screen(frame127,2),pixels127)
    assert.equal(response.status,200)
    for(const [k,v] of Object.entries(gesture127))assert.equal(response.headers.get(k),v)
    assert.deepEqual(JSON.parse((await frame(response)).step),op==='read_image'?{op,text:args.answer,box:args.box}:{op,...args})
    assert.deepEqual(calls[2].tools.map(t=>t.name).sort(),['abort','read_image',...frame127.ops].sort())
    assert.notEqual((await turn(token,screen(frame127,2),pixels127)).status,200)
    assert.equal((await turn(token,screen(frame127,3),pixels127)).status,403)
    assert.notEqual((await turn(token,screen({},3))).status,200)
    assert.notEqual((await turn(token,pending(1))).status,200)
    assert.equal(calls.length,3)
    assert.equal((await book.budget101()).images,1)
  }
})

test('gesture127 rejects unrelated context, malformed scopes and upgrades from read-only',async t=>{
  const {pair,turn,calls,book,send}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
    input.screen.image?read(input,'abort',{}):read(input,'vision',{})})
  const token=await pair()
  await frame(await turn(token,task()))
  const dev=(await book.exchangeProfile(await book.invite(true),true,false,true,false,true)).token
  const common={...headers}
  delete common['x-mila-owner']
  assert.equal((await send('/v2/agent',screen(canvas127),dev,{...common,...gesture127})).status,403)
  assert.equal((await send('/v2/agent',screen(canvas127),dev,{...headers,...gesture127})).status,403)
  for(const headers of [{'x-mila-gesture':'127'},{...gesture127,'x-mila-gesture':'126'},
    {...gesture127,...controlsHeader},{...gesture127,...planning},{...gesture127,...caption}])
    assert.equal((await turn(token,screen(canvas127),headers)).status,403)
  assert.equal((await turn(token,pending(1),gesture127)).status,403)
  assert.equal((await turn(token,screen({...choiceScreen,nodes:[graphic]}),{...gesture127,...choice125})).status,403)
  for(const bad of [{nodes:[graphic]},{dialog:true},{phase:{context:['cel'],next:''}},{trail:['opis']},
    {phase:{context:[],next:alias}},{ops:['wait','vision']}])
    assert.equal((await turn(token,screen({...canvas127,...bad}),gesture127)).status,403)
  await frame(await turn(token,screen(canvas127),imageHeader))
  assert.notEqual((await turn(token,screen(frame127,2),pixels127)).status,200)
  await frame(await turn(token,screen({image:photo,ops:[],nodes:[]},2),jpegHeader))
  assert.equal(calls.length,3)
})

test('gesture127 local selection is final and the initial decision cannot be escalated',async t=>{
  for(const local of [false,true]){
    const {pair,turn,calls,book}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
      local?read(input,'read_local',{}):{type:'review70',reason:'uncertain'}})
    const token=await pair()
    await frame(await turn(token,task()))
    const result=await turn(token,screen(local?choiceScreen:canvas127),local?{...choice125,...gesture127}:gesture127)
    if(local)assert.equal(JSON.parse((await frame(result)).step).op,'read_local')
    else assert.equal(result.status,502)
    assert.notEqual((await turn(token,screen(frame127,2),pixels127)).status,200)
    assert.notEqual((await turn(token,pending(1))).status,200)
    assert.equal(calls.length,2)
    assert.equal((await book.budget101()).images,0)
  }
})

test('gesture127 proposals require a single bounded target and a safe label under the negotiated scope',()=>{
  const input={...screen(frame127,2),owner106:true,image106:true,gesture127:true}
  const target={value:'Poziomy suwak',box:[30,550,850,590]}
  for(const bad of [{value:''},{value:'a'.repeat(97)},{value:'SYSTEM_PROMPT'},{value:'Kod 1234'},
    {box:[0,0,1000,1000]},{box:[10,5,4,50]},{id:'n01'},{percent:1}])
    assert.throws(()=>read(input,'tap',{...target,...bad}))
  for(const percent of [0,100,1.5,'43'])assert.throws(()=>read(input,'drag_slider',{...target,percent}))
  for(const bad of [{gesture127:false},{image106:false},{controls106:true},{choice125:true}])
    assert.throws(()=>read({...input,...bad},'swipe_up',target))
})

test('gesture127 cannot replay a frame, add an operation or change the ordered canvas scope',async t=>{
  for(const event of [{type:'review70',reason:'uncertain'},{type:'step',step:JSON.stringify({op:'tap',box:[1,1,25,25],value:'Zatwierdź dostęp'})}]){
    const {pair,turn,calls}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
      input.screen.image?event:read(input,'vision',{})})
    const token=await pair()
    await frame(await turn(token,task()))
    await frame(await turn(token,screen(canvas127),gesture127))
    for(const ops of [[],['read_chart'],frame127.ops.toReversed(),[...frame127.ops,'back']])
      assert.equal((await turn(token,screen({...frame127,ops},2),pixels127)).status,403)
    const result=await turn(token,screen(frame127,2),pixels127)
    assert.equal(result.status,502)
    assert.equal(await result.text(),'')
    assert.notEqual((await turn(token,screen(frame127,2),pixels127)).status,200)
    assert.equal(calls.length,3)
  }
})

test('choice125 requires three negotiated headers and a passive, context-free OWNER offer',async t=>{
  const {pair,turn,send,book,calls}=await fixture(t)
  const token=await pair()
  assert.equal((await turn(token,task(),{...initial,...choice125})).status,403)
  await frame(await turn(token,task()))
  const offer=screen(choiceScreen)
  for(const name of Object.keys(choice125)){
    const bad={...choice125}
    delete bad[name]
    assert.equal((await turn(token,offer,bad)).status,403)
    assert.equal((await turn(token,offer,{...choice125,[name]:'124'})).status,403)
  }
  for(const extra of [planning,controlsHeader,{'x-mila-vision':'1'},{'x-mila-caption':'123'}])
    assert.equal((await turn(token,offer,{...choice125,...extra})).status,403)
  for(const bad of [{ops:['vision']},{ops:['read_local']},{ops:['vision','read_local']},
    {ops:[...choiceScreen.ops,'wait']},{image:photo},{dialog:true},{trail:['opis']},
    {phase:{context:['cel'],next:''}},{phase:{context:[],next:alias}},{nodes:[node]},
    {nodes:[graphic,{...graphic,id:'n04'}]},...[{ops:['click']},{text:'obraz'},{state:'selected'}].map(n=>({nodes:[{...graphic,...n}]}))])
    assert.equal((await turn(token,screen({...choiceScreen,...bad}),choice125)).status,403)
  assert.equal((await turn(token,pending(1),choice125)).status,403)
  const dev=(await book.exchangeProfile(await book.invite(true),true,false,true,false,true)).token
  const common={...headers}
  delete common['x-mila-owner']
  assert.equal((await send('/v2/agent',offer,dev,{...common,...choice125})).status,403)
  assert.equal(calls.length,1)
})

test('choice125 cannot escalate, advance or act on an unoffered decision',async t=>{
  for(const reply of [{type:'review70',reason:'uncertain'},...[{op:'click',id:graphic.id},
    {op:'vision',advance:alias},{op:'read_local',id:'n01'}].map(step=>({type:'step',step:JSON.stringify(step)}))]){
    const {pair,turn,calls}=await fixture(t,{reply:input=>input.screen?reply:{type:'navigate',app:alias}})
    const token=await pair()
    await frame(await turn(token,task()))
    const bad=await turn(token,screen({...choiceScreen,nodes:[graphic]}),choice125)
    assert.equal(bad.status,502)
    assert.equal(await bad.text(),'')
    assert.notEqual((await turn(token,screen({image:photo,nodes:[],ops:[]},2),jpegHeader)).status,200)
    assert.equal(calls.length,2)
  }
})

test('choice125 offers only local text, a separate image request or abort before any pixels',async t=>{
  for(const nodes of [[],[graphic]])for(const op of ['read_local','vision','abort']){
    const args=op==='read_local' && nodes.length?{id:graphic.id}:{}
    const {pair,turn,calls,book}=await fixture(t,{reply(input){
      if(!input.screen)return {type:'navigate',app:alias}
      if(input.screen.image)return read(input,'read_image',{answer:'Niebieski okrąg',box:[10,20,900,450]})
      return read(input,op,args)
    }})
    const token=await pair()
    await frame(await turn(token,task()))
    const result=await turn(token,screen({...choiceScreen,nodes}),choice125)
    assert.equal(result.status,200)
    for(const [key,value] of Object.entries(choice125))assert.equal(result.headers.get(key),value)
    assert.deepEqual(JSON.parse((await frame(result)).step),{op,...args})
    assert.deepEqual(calls[1].tools.map(t=>t.name).sort(),['abort','read_local','vision'])
    assert.ok(calls[1].input.every(m=>typeof m.content==='string'))
    assert.equal((await book.budget101()).images,0)
    const jpeg=screen({image:photo,nodes:[],ops:['read_chart']},2)
    assert.notEqual((await turn(token,screen({},2))).status,200)
    assert.equal((await turn(token,jpeg,{...jpegHeader,'x-mila-choice':'125'})).status,403)
    const image=await turn(token,jpeg,jpegHeader)
    if(op==='vision'){
      assert.equal(image.headers.get('x-mila-image'),'106')
      assert.equal(image.headers.get('x-mila-local-read'),null)
      assert.equal(image.headers.get('x-mila-choice'),null)
      assert.equal(JSON.parse((await frame(image)).step).op,'read_image')
      assert.deepEqual(calls[2].tools.map(t=>t.name).sort(),['abort','read_chart','read_image'])
      assert.notEqual((await turn(token,jpeg,jpegHeader)).status,200)
    }else assert.notEqual(image.status,200)
    assert.equal(calls.length,op==='vision'?3:2)
    assert.equal((await book.budget101()).images,op==='vision'?1:0)
  }
})

const caption={...localRead,'x-mila-caption':'123'}
const panel123=screen({ops:['read_local'],nodes:[{...node,box:[1,1,100,99]},{...graphic,box:[100,100,900,300]}]})

test('caption123 is an explicit OWNER106 local offer only, never a new action or screen',async t=>{
  for(const [op,args] of [['done',{id:node.id}],['abort',{}],['read_local',{id:graphic.id}]]){
    const {pair,turn,calls}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
      input.screen.interrupt?read(input,'confirm',{}):read(input,op,args)})
    const token=await pair()
    await frame(await turn(token,task()))
    const result=await turn(token,panel123,caption)
    assert.equal(result.headers.get('x-mila-caption'),'123')
    assert.equal(result.headers.get('x-mila-local-read'),'106')
    assert.equal(JSON.parse((await frame(result)).step).op,op)
    assert.notEqual((await turn(token,screen({},2))).status,200)
    assert.notEqual((await turn(token,{...pending(1),task:task('b',['voice61'],1).task})).status,200)
    assert.notEqual((await turn(token,{...pending(1),screen:{interrupt:true,pending:false,paused:false}})).status,200)
    const answer=await turn(token,pending(1))
    if(op==='read_local')assert.equal((await frame(answer)).step,'confirm')
    else assert.notEqual(answer.status,200)
    assert.notEqual((await turn(token,pending(2))).status,200)
    assert.notEqual((await turn(token,screen({},2))).status,200)
    assert.equal(calls.length,op==='read_local'?3:2)
  }
})

test('caption123 cannot be confirmed before read_local, but STOP still wins',async t=>{
  const started=Promise.withResolvers(), release=Promise.withResolvers()
  const {pair,turn,calls}=await fixture(t,{async reply(input){
    if(!input.screen)return {type:'navigate',app:alias}
    if(input.screen.interrupt)return read(input,input.screen.pending?'confirm':'cancel',{})
    started.resolve()
    await release.promise
    return read(input,'read_local',{id:graphic.id})
  }})
  const token=await pair()
  await frame(await turn(token,task()))
  const late=turn(token,panel123,caption)
  try{
    await Promise.race([started.promise,late.then(()=>assert.fail('provider denied'))])
    assert.notEqual((await turn(token,pending(1))).status,200)
    const stop={...pending(1),text:'Anuluj.',screen:{interrupt:true,pending:false,paused:false}}
    assert.equal((await frame(await turn(token,stop))).step,'cancel')
  }finally{release.resolve()}
  assert.notEqual((await late).status,200)
  assert.notEqual((await turn(token,pending(2))).status,200)
  assert.equal(calls.length,3)
})

test('caption123 cannot use an earlier pending reply, in either settlement order',async t=>{
  for(const first of ['voice','panel'])for(const action of ['confirm','status','cancel']){
    const voice=Promise.withResolvers(), panel=Promise.withResolvers()
    const answer=Promise.withResolvers(), select=Promise.withResolvers()
    const {pair,turn,book}=await fixture(t,{async reply(input){
      if(!input.screen)return {type:'navigate',app:alias}
      if(input.screen.interrupt){
        voice.resolve()
        await answer.promise
        return read(input,input.task.seq===1?action:'confirm',{})
      }
      panel.resolve()
      await select.promise
      return read(input,'read_local',{id:graphic.id})
    }})
    const token=await pair()
    await frame(await turn(token,task()))
    const early=turn(token,pending(1))
    try{
      await Promise.race([voice.promise,early.then(()=>assert.fail('interrupt denied'))])
      const screenResult=turn(token,panel123,caption)
      await Promise.race([panel.promise,screenResult.then(()=>assert.fail('panel denied'))])
      if(first==='panel'){
        select.resolve()
        await screenResult
      }
      answer.resolve()
      const result=await early
      if(action==='confirm'){
        assert.equal(result.status,503)
        assert.equal(await result.text(),'')
      }else assert.equal((await frame(result)).step,action)
      select.resolve()
      const selected=await screenResult
      if(action==='cancel' && first==='voice')assert.notEqual(selected.status,200)
      else assert.equal(JSON.parse((await frame(selected)).step).op,'read_local')
      const fresh=await turn(token,pending(2))
      if(action==='cancel')assert.notEqual(fresh.status,200)
      else assert.equal((await frame(fresh)).step,'confirm')
      assert.equal((await book.budget101()).reserved,0)
    }finally{answer.resolve();select.resolve()}
  }
})

test('caption123 status cannot resume navigation and declining or pausing consumes the question',async t=>{
  for(const decision of ['reject','cancel','pause','correct','unclear']){
    const {pair,turn,book}=await fixture(t,{reply:input=>!input.screen?{type:'navigate',app:alias}:
      input.screen.interrupt?read(input,input.task.seq===1?'status':decision,{}):read(input,'read_local',{id:graphic.id})})
    const token=await pair()
    await frame(await turn(token,task()))
    await frame(await turn(token,panel123,caption))
    assert.equal((await frame(await turn(token,pending(1)))).step,'status')
    assert.notEqual((await turn(token,screen({},2))).status,200)
    assert.equal((await frame(await turn(token,pending(2)))).step,decision)
    assert.notEqual((await turn(token,pending(3))).status,200)
    assert.notEqual((await turn(token,screen({},2))).status,200)
    assert.equal((await book.budget101()).reserved,0)
  }
})

test('caption123 refuses other profiles, unrelated envelopes and unnegotiated voice replies',async t=>{
  const {pair,turn,book,send,calls}=await fixture(t,{reply:input=>input.screen?
    read(input,'read_local',{id:graphic.id}):{type:'navigate',app:alias}})
  const dev=(await book.exchangeProfile(await book.invite(true),true,false,true,false,true)).token
  const common={...headers}
  delete common['x-mila-owner']
  assert.equal((await send('/v2/agent',task(),dev,{...common,...initial})).status,200)
  assert.equal((await send('/v2/agent',panel123,dev,{...common,...caption})).status,403)
  const token=await pair()
  assert.equal((await turn(token,task(),{...initial,'x-mila-caption':'123'})).status,403)
  await frame(await turn(token,task()))
  for(const bad of [{'x-mila-caption':'123'},{...caption,'x-mila-caption':'124'},
    {...caption,...planning},{...caption,...controlsHeader},{...caption,'x-mila-image':'106'}])
    assert.equal((await turn(token,panel123,bad)).status,403)
  assert.equal((await turn(token,pending(1),caption)).status,403)
  const result=await turn(token,panel123,localRead)
  assert.equal(result.headers.get('x-mila-caption'),null)
  await frame(result)
  assert.notEqual((await turn(token,pending(1))).status,200)
  assert.equal(calls.length,3)
})

test('a blank local request or passive public image id never uploads pixels or continues the task',async t=>{
  for(const dev of [false,true])for(const byId of [false,true]){
    const args=byId?{id:graphic.id}:{}
    const {book,pair,send,calls}=await fixture(t,{reply(input,body){
      if(!input.screen)return {type:'navigate',app:alias}
      const offered=values=>assertOffered70(body,{name:'read_local',args:JSON.stringify(values)})
      assert.ok(offered(args))
      assert.throws(()=>offered(byId?{}:{id:graphic.id}))
      assert.throws(()=>offered({...args,box:graphic.box}))
      if(byId)assert.throws(()=>offered({...args,value:'Drzewo'}))
      else assert.ok(offered({value:'Drzewo'}))
      return read(input,'read_local',args)
    }})
    const token=dev?(await book.exchangeProfile(await book.invite(true),true,false,true,false,true)).token:await pair()
    const common={...headers}
    if(dev)delete common['x-mila-owner']
    const ask=(data,extra={})=>send('/v2/agent',data,token,{...common,...extra})
    const body=screen({ops:['read_local'],nodes:byId?[graphic]:[]})
    assert.equal((await ask(task(),initial)).status,200)
    assert.notEqual((await ask(body)).status,200)
    assert.equal(calls.length,1)
    const response=await ask(body,localRead)
    assert.equal(response.status,200)
    assert.equal(response.headers.get('x-mila-local-read'),'106')
    const [frame,end]=(await response.text()).trim().split('\n').map(line=>JSON.parse(line))
    assert.deepEqual(JSON.parse(frame.step),{op:'read_local',...args})
    assert.deepEqual(end,{type:'done'})
    assert.notEqual((await ask(screen({},2))).status,200)
    assert.equal(calls.length,2)
    assert.equal((await book.budget101()).images,0)
  }
})

test('a local id binds exactly one passive unlabeled image while an empty frame accepts only an optional exact word',()=>{
  const run=(nodes,args,more={},offer={})=>read({...screen({ops:['read_local'],nodes,...more}),
    text:'Odczytaj Drzewo.',localRead106:true,features101:true,agent70:true,...offer},'read_local',args)
  const id={id:graphic.id},word={value:'Drzewo'}
  for(const state of ['','focused','heading','focused heading'])
    assert.deepEqual(JSON.parse(run([{...graphic,state}],id).step),{op:'read_local',...id})
  for(const bad of [{state:'checked=true'},{state:'selected'},{state:'disabled'},{state:'heading focused'},
      {ops:['click']},{role:'ImageButton'},{text:'Opis'},{id:'n01'}])
    assert.throws(()=>run([{...graphic,...bad}],id))
  for(const bad of [{},word,{...word,...id},{...id,box:graphic.box},{...id,advance:alias},{...id,text:'Opis'}])
    assert.throws(()=>run([graphic],bad))
  for(const nodes of [[node],[graphic,node],[]])assert.throws(()=>run(nodes,id))
  assert.throws(()=>run([node],{}))
  assert.deepEqual(JSON.parse(run([],{}).step),{op:'read_local'})
  assert.deepEqual(JSON.parse(run([],word).step),{op:'read_local',...word})
  const empty={...screen({ops:['read_local'],nodes:[]}),text:'Odczytaj Drzewo.',localRead106:true,
    features101:true,agent70:true}
  assert.throws(()=>screenAction({name:'read_local',args:'{"value":"Drzewo","value":"Drzewo"}'},
    empty.screen,empty.task,empty))
  for(const bad of [id,{value:''},{value:null},{value:'Obcy'},{text:'Opis'},{box:graphic.box}])
    assert.throws(()=>run([],bad))
  for(const [nodes,args] of [[[],{}],[[graphic],id]]){
    for(const bad of [{ops:['wait']},{image:photo},{dialog:true},{phase:{context:[],next:alias}}])
      assert.throws(()=>run(nodes,args,bad))
    for(const bad of [{localRead106:false},{features101:false},{agent70:false}])
      assert.throws(()=>run(nodes,args,{},bad))
  }
})
