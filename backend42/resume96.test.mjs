import { test } from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { createHash } from 'node:crypto'
import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import { ledger, memory } from './ledger.mjs'
import { makeServer } from './server.mjs'
import { agentPlan } from './plan.mjs'
import { providers } from './providers.mjs'

const owner=Buffer.alloc(32,13).toString('base64url')
const caps={dayTurns:12,monthTurns:12,dayChars:100,monthChars:100}
const headers={'X-Mila-Agent':'70','X-Mila-Recipient':'qwen-sg','X-Mila-Client':'96'}
const agree={...headers,'X-Mila-Memory-Client':'81','X-Mila-Identity-Client':'90',
  'X-Mila-Context-Client':'93','X-Mila-Paths-Client':'82'}
const omit=(obj,key)=>Object.fromEntries(Object.entries(obj).filter(([k])=>k!==key))

test('96 owner invitation preview defaults to ordinary pairing and rejects a mixed role',
    {skip:process.platform!=='win32'},()=>{
  const cwd=fileURLToPath(new URL('../tools/',import.meta.url))
  // Verify parameters without executing the legacy GUI or reading any credentials.
  const script=String.raw`
    $ErrorActionPreference='Stop'
    if(!(Get-Command .\Pair046.ps1).Parameters.ContainsKey('ScopeOnly')){exit 20}
    .\Pair046.ps1 -ScopeOnly
    .\Pair046.ps1 -ScopeOnly -Reader
    .\Pair046.ps1 -ScopeOnly -Development
    .\Pair046.ps1 -ScopeOnly -Pilot74Owner
    .\Pair046.ps1 -ScopeOnly -Pilot75Owner
    try { .\Pair046.ps1 -ScopeOnly -Pilot75Owner -Reader; exit 24 } catch {}
    try { .\Pair046.ps1 -ScopeOnly -Pilot75Owner -Development; exit 25 } catch {}
    try { .\Pair046.ps1 -ScopeOnly -Pilot75Owner -Pilot74Owner; exit 26 } catch {}
    try { .\Pair046.ps1 -ScopeOnly -Pilot74Owner -Reader; exit 22 } catch {}
    try { .\Pair046.ps1 -ScopeOnly -Pilot74Owner -Development; exit 23 } catch {}
    try { .\Pair046.ps1 -ScopeOnly -Development -Reader; exit 21 } catch {exit 0}
  `
  const res=spawnSync('powershell.exe',['-NoProfile','-NonInteractive','-Command',script],
    {cwd,encoding:'utf8',timeout:8000,windowsHide:true})
  assert.equal(res.status,0)
  assert.deepEqual(res.stdout.trim().split(/\r?\n/).map(s=>JSON.parse(s)),[{}, {reader:true}, {development:true}, {owner:true,version:106}, {owner:true,version:106}])
})

// Loopback, in-memory CAS and a synthetic SSE transport. No external accounts.
async function fixture(t, limits={}, integrations100=false) {
  const calls=[], logs=[], store=memory()
  let now=Date.UTC(2026,0,1), reply=['use_android',{app:'x1234abcd_Pilot'}]
  const book=ledger(store,{...caps,...limits},()=>now)
  const pair=providers({FAST_PROVIDER:'compatible',FAST_API_KEY:'synthetic',FAST_MODEL:'local',
    FAST_ENDPOINT:'https://example.invalid/chat/completions',FAST_APPROVED_ORIGIN:'https://example.invalid',
    FAST_INPUT_NANO:'150',FAST_OUTPUT_NANO:'470'})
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
  const server=makeServer({integrations100,hash:createHash('sha256').update(owner).digest(),book,pair,maxTurns:12,maxSpeechChars:0,voices:[],
    plan:options=>agentPlan({...options,fetchImpl}),turn:()=>{throw Error('wrong route')},
    speech:()=>{throw Error('wrong route')},log:v=>logs.push(v)})
  server.listen(0,'127.0.0.1')
  await once(server,'listening')
  t.after(()=>{server.closeAllConnections();server.close()})
  const post=(path,data,token,extra)=>fetch('http://127.0.0.1:'+server.address().port+path,{method:'POST',
    headers:{...extra,'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},
    body:data===undefined?undefined:JSON.stringify(data)})
  const preflight=token=>fetch('http://127.0.0.1:'+server.address().port+'/v1/integrations',
    {headers:{...headers,'X-Mila-Integrations':'100',Authorization:'Bearer '+token}})
  const invite=async scope=>{
    const res=await post('/v1/invite',scope,owner)
    assert.equal(res.status,200)
    return (await res.json()).pin
  }
  const enroll=async(scope={},handshake=agree)=>{
    const res=await post('/v1/pair',{pin:await invite(scope)},null,handshake)
    assert.equal(res.status,200)
    const {token}=await res.json()
    const turn=(data,h=headers,path='/v2/resume')=>post(path,data,token,h)
    return {handshake:res.headers,turn,token}
  }
  return {invite,post,preflight,enroll,book,store,logs,calls,setReply:v=>{reply=v},advance:ms=>{now+=ms}}
}

test('96 defaults to no app access, keeps 82 exclusive to development and negotiates 93 independently',async t=>{
  const {enroll}=await fixture(t)
  for(const [scope,access] of [[{},'none'],[{development:true},'dev'],[{reader:true},'reader']]) {
    const {handshake}=await enroll(scope)
    assert.equal(handshake.get('x-mila-access'),access)
    assert.equal(handshake.get('x-mila-identity'),'90')
    assert.equal(handshake.get('x-mila-paths'),access==='dev'?'82':null)
    assert.equal(handshake.get('x-mila-context'),'93')
  }
  assert.equal((await enroll({development:true},omit(agree,'X-Mila-Client'))).handshake.get('x-mila-access'),null)
})

test('only an explicit owner invite can replace a pairing with a reader, and a legacy exchange fails closed',async t=>{
  const {invite,enroll,post,book}=await fixture(t)
  const {token}=await enroll()
  assert.equal((await post('/v1/invite',{reader:true},token)).status,403)
  for(const bad of [{reader:false},{reader:'true'},{reader:true,development:true}]){
    assert.equal((await post('/v1/invite',bad,owner)).status,400)
  }
  const pin=await invite({reader:true})
  for(const key of ['X-Mila-Client','X-Mila-Identity-Client','X-Mila-Agent']){
    assert.notEqual((await post('/v1/pair',{pin},null,omit(agree,key))).status,200)
    assert.ok(await book.authorize(token))
  }
  const reader=await post('/v1/pair',{pin},null,agree)
  assert.equal(reader.status,200)
  assert.equal(reader.headers.get('x-mila-access'),'reader')
  assert.equal(await book.authorize(token),false)
  assert.notEqual((await post('/v1/pair',{pin},null,agree)).status,200)
})

const app='x1234abcd_Pilot'
const initial={text:'Przeczytaj wysokość abonamentu i termin dostawy.',history:[],voices:['local'],resume96:'read',
  task:{id:'b'.repeat(32),seq:0,tools:['app_'+app]}}
const node={id:'n01',role:'TextView',text:'wysokość abonamentu',state:'',box:[0,0,1,1],ops:[]}
const step={...initial,task:{...initial.task,seq:1},screen:{app,dialog:false,image:'',ops:[],trail:[],nodes:[node]}}

test('96 protected bodies require the new route, version and exact recipient, independent of the app permission',async t=>{
  const {enroll,calls,post}=await fixture(t)
  const {turn}=await enroll({development:true})
  for(const key of Object.keys(headers))assert.notEqual((await turn(initial,omit(headers,key))).status,200)
  for(const name of ['Vision','Paths','Orchestration','Context','Memory','Selection','State','Links','Restrictions','Targets']){
    assert.equal((await turn(initial,{...headers,['X-Mila-'+name]:'1'})).status,400)
  }
  assert.equal((await turn(initial,{...headers,'X-Mila-Recipient':'other'})).status,412)
  for(const path of ['/v2/turn','/v1/turn'])assert.equal((await turn(initial,headers,path)).status,400)
  assert.equal((await turn(omit(initial,'resume96'))).status,400)
  assert.equal((await post('/v2/resume',initial,owner,headers)).status,403)
  for(const [scope,h] of [[{},agree],[{development:true},omit(agree,'X-Mila-Client')]]) {
    const phone=await enroll(scope,h)
    assert.equal((await phone.turn(initial)).status,403)
  }
  assert.equal(calls.length,0)
})

test('96 rejects gestures, hidden fields, arbitrary screen text, coordinates and prior results before any dispatch',async t=>{
  const {enroll,calls}=await fixture(t)
  const {turn}=await enroll({reader:true})
  const badScreen=[
    {dialog:true},{image:'/9j/2Q=='},{ops:['wait']},{trail:['Przeczytano']},{phase:{context:[],next:''}},
    {nodes:[]},{nodes:[node,{...node,id:'n02'}]},
    ...[{id:'n99'},{text:'obca treść'},{text:'wysokość wysokość'},{state:'hidden'},{role:'View'},{ops:['click']},
      {box:[2,2,3,3]},{other:true}].map(diff=>({nodes:[{...node,...diff}]}))]
  for(const data of [
    {...step,task:initial.task},{...initial,task:step.task},{...initial,canResume:true},{...initial,daily:true},
    {...initial,history:[{user:'Dawne',answer:'Odpowiedź.'}]},{...initial,voices:[]},{...initial,paths82:'allow'},
    {...initial,context93:'selected'},{...initial,memory81:'single'},
    ...['control61','voice61','android_control','gmail_read'].map(tool=>({...initial,task:{...initial.task,tools:['app_'+app,tool]}})),
    ...badScreen.map(diff=>({...step,screen:{...step.screen,...diff}}))
  ])assert.equal((await turn(data)).status,400)
  assert.equal(calls.length,0)
})

const query={...initial,text:'Przeczytaj wysokość abonamentu.\nPoprawka, najpierw termin dostawy, później wysokość abonamentu.'}
const screen={...step.screen,nodes:[
  {...node,text:'termin dostawy'}, {...node,id:'n02'}]}
const answer={...step,text:query.text,screen}

test('96 permits one fresh read returning several identifiers and no values on either negotiated profile',async t=>{
  for(const scope of [{reader:true},{development:true}]) {
    const {enroll,calls,logs,store,setReply}=await fixture(t)
    const {turn}=await enroll(scope)
    const start=await turn(query)
    assert.equal(start.status,200)
    assert.equal(start.headers.get('x-mila-access'),scope.reader?'reader':'dev')
    assert.equal(await start.text(),'{"type":"navigate","app":"x1234abcd_Pilot"}\n{"type":"done"}\n')
    assert.deepEqual(calls[0].tools.map(t=>t.function.name).sort(),['refuse','use_android'])
    setReply(['done',{ids:['n01','n02']}])
    const result=await turn(answer)
    assert.equal(result.status,200)
    assert.equal(result.headers.get('x-mila-access'),scope.reader?'reader':'dev')
    assert.equal(result.headers.get('x-mila-agent'),'70')
    assert.equal(result.headers.get('x-mila-features'),'control63')
    assert.deepEqual((await result.text()).trim().split('\n').map(s=>JSON.parse(s)),
      [{type:'step',step:'{"op":"done","ids":["n01","n02"]}'},{type:'done'}])
    assert.deepEqual(calls[1].tools.map(t=>t.function.name).sort(),['abort','done'])
    for(const data of [query,answer,{...answer,task:{...answer.task,seq:2}}])assert.notEqual((await turn(data)).status,200)
    assert.equal(calls.length,2)
    const state=(await store.read()).value
    assert.equal(state.day.turns,2)
    assert.equal(state.day.heldNano,0)
    assert.equal(state.day.missing,0)
    assert.doesNotMatch(JSON.stringify([logs,state]),/abonamentu|dostawy|x1234abcd|n01/)
  }
})

test('96 reader select accepts ordinary tools and safe 71 history, never grants a screen continuation',async t=>{
  const {enroll,calls,setReply}=await fixture(t)
  const {turn}=await enroll({reader:true})
  const choose={...initial,resume96:'select',history:[{user:'Sprawdź jutro.',answer:'Dobrze.'}],
    task:{...initial.task,tools:['app_'+app,'app_x22222222_Raport','agenda']}}
  const h={...headers,'X-Mila-Orchestration':'71','X-Mila-Targets':'0'}
  setReply(['use_android',{app,turns:[]}])
  const result=await turn(choose,h,'/v2/turn')
  assert.equal(result.status,200)
  assert.equal(result.headers.get('x-mila-access'),'reader')
  assert.equal(result.headers.get('x-mila-orchestration'),'71')
  assert.equal(await result.text(),'{"type":"navigate","app":"x1234abcd_Pilot|turns96="}\n{"type":"done"}\n')
  const offered=calls[0].tools.map(t=>t.function.name)
  for(const name of ['read_phone','agenda','use_android','calculate','ask_detail','derive_local'])assert.ok(offered.includes(name))
  for(const name of ['plan_android','android_control','recall_local'])assert.ok(!offered.includes(name))
  assert.notEqual((await turn(step)).status,200)
  assert.notEqual((await turn(omit(step,'resume96'),headers,'/v2/turn')).status,200)
  for(const data of [omit(choose,'resume96'),{...choose,paths82:'allow'},{...choose,memory81:'lookup'},
      {...choose,task:{...choose.task,tools:['app_'+app,'control61']}},
      {...choose,task:{...choose.task,tools:['app_'+app,'android_control']}}]) {
    assert.notEqual((await turn(data,h,'/v2/turn')).status,200)
  }
  assert.equal(calls.length,1)
  for(const scope of [{},{development:true}]) {
    const other=await enroll(scope)
    assert.equal((await other.turn(choose,h,'/v2/turn')).status,403)
  }
})

test('96 binds endpoint, goal, app, access and sequence even through concurrent attempts',async t=>{
  const {enroll,calls,setReply}=await fixture(t)
  const {turn}=await enroll({development:true})
  assert.notEqual((await turn(answer)).status,200)
  const statuses=await Promise.all([turn(query),turn(query)]).then(rs=>rs.map(r=>r.status))
  assert.equal(statuses.filter(s=>s===200).length,1)
  setReply(['done',{ids:['n01']}])
  for(const variant of [
    {...answer,text:'Sprawdź wysokość abonamentu i termin dostawy.'},
    {...answer,screen:{...screen,app:'x1234abcd_Inny'},task:{...answer.task,tools:['app_x1234abcd_Inny']}},
    {...answer,task:{...answer.task,id:'d'.repeat(32)}}])assert.notEqual((await turn(variant)).status,200)
  assert.notEqual((await turn(omit(answer,'resume96'),omit(headers,'X-Mila-Client'),'/v2/turn')).status,200)
  const replacement=await enroll({development:true})
  assert.equal((await turn(answer)).status,401)
  assert.notEqual((await replacement.turn(answer)).status,200)
  assert.equal(calls.length,1)
})

test('96 preserves time and cost across the two requests',async t=>{
  for(const limit of [{taskMs:10000},{taskNano:5110000}]){
    const {enroll,calls,advance}=await fixture(t,limit)
    const {turn}=await enroll({reader:true})
    assert.equal((await turn(initial)).status,200)
    if(limit.taskMs)advance(limit.taskMs)
    assert.notEqual((await turn(step)).status,200)
    assert.equal(calls.length,1)
  }
})

test('96 validates six 500-character turns, never raises the ordinary turn limit',async t=>{
  const {enroll,calls}=await fixture(t)
  const {turn}=await enroll({reader:true})
  const sentence='abcde '.repeat(82)+'dostawie'
  assert.equal(sentence.length,500)
  const text=Array(6).fill(sentence).join('\n')
  for(const bad of [text+'x',text+'\nJeszcze','Pytanie.\n\nZmiana.',sentence+'?','Pytanie.\r\nZmiana.']) {
    assert.equal((await turn({...initial,text:bad})).status,400)
  }
  assert.equal((await turn({...initial,resume96:'select',text:sentence+'x'},headers,'/v2/turn')).status,400)
  assert.equal((await turn({...initial,text})).status,200)
  assert.equal(calls.length,1)
})

test('96 refuses unoffered tools, text, duplicated and fabricated node identifiers',async t=>{
  for(const reply of [['done',{ids:['n09']}],['done',{ids:['n01','n01']}],['done',{id:'n01'}],['click',{id:'n01'}],
      ['done',{ids:[]}],'Gotowe.']) {
    const {enroll,setReply,calls}=await fixture(t)
    const {turn}=await enroll({reader:true})
    assert.equal((await turn(initial)).status,200)
    setReply(reply)
    assert.notEqual((await turn(step)).status,200)
    assert.notEqual((await turn(step)).status,200)
    assert.equal(calls.length,2)
  }
})

test('96 cannot replay the initial reservation after task expiry or overflow the daily marker set',async t=>{
  const {enroll,advance,calls,store}=await fixture(t,{dayTurns:2,taskMs:10000})
  const {turn}=await enroll({reader:true})
  const another={...initial,task:{...initial.task,id:'e'.repeat(32)}}
  assert.equal((await turn(initial)).status,200)
  advance(11000)
  assert.equal((await turn(initial)).status,429)
  assert.equal((await turn(another)).status,200)
  assert.equal((await turn({...initial,task:{...initial.task,id:'f'.repeat(32)}})).status,429)
  const {day}=(await store.read()).value
  assert.equal(day.turns,2)
  assert.equal(calls.length,2)
  assert.doesNotMatch(JSON.stringify(day),/abonamentu|x1234abcd|bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb/)
})

test('96 an owner revoke stops both steps, and a later pairing does not inherit reader access',async t=>{
  const {enroll,post,book,calls,advance}=await fixture(t)
  const phone=await enroll({reader:true})
  advance(3600001)
  assert.equal((await phone.turn(initial)).status,200)
  const generation=(await book.sessions()).paired
  assert.equal((await post('/v1/revoke',{profile:'paired',generation},owner)).status,204)
  assert.equal((await phone.turn(step)).status,401)
  const next=await enroll()
  assert.equal((await next.turn(initial)).status,403)
  assert.equal((await next.turn(step)).status,403)
  assert.equal((await post('/v1/revoke',{profile:'paired',generation},owner)).status,409)
  assert.equal(calls.length,1)
})

const select96={...initial,resume96:'select'}
const h71={...headers,'X-Mila-Orchestration':'71'}

test('96 select returns only ordered indices of prior user turns and requires an explicit empty choice',async t=>{
  const {enroll,setReply,calls,logs,store}=await fixture(t)
  const {turn}=await enroll({reader:true})
  const history=['Dostawa w środę.', 'Opisz dąb.', 'Później.', 'Zobacz rozkład.', 'Jaka pogoda?', 'Wróć do dostawy.']
    .map(user=>({user,answer:'Dobrze.'}))
  let serial=0
  async function choose(args,rows=history){
    setReply(['use_android',args])
    return turn({...select96,history:rows,task:{...initial.task,id:String(++serial).padStart(32,'0')}},h71,'/v2/turn')
  }
  const ok=await choose({app,turns:[0,2,5]})
  assert.equal(ok.status,200)
  assert.equal(await ok.text(),'{"type":"navigate","app":"x1234abcd_Pilot|turns96=0,2,5"}\n{"type":"done"}\n')
  for(const turns of [[0,0],[1,0],[0,1,2,3,4,5],[-1],[6],['1'],undefined]){
    assert.notEqual((await choose({app,turns})).status,200)
  }
  assert.notEqual((await choose({app,turns:[1]},history.slice(0,1))).status,200)
  assert.notEqual((await choose({app,turns:[]},[])).status,200)
  assert.equal(await (await choose({app},[])).text(),'{"type":"navigate","app":"x1234abcd_Pilot"}\n{"type":"done"}\n')
  assert.equal(calls.length,11)
  assert.doesNotMatch(JSON.stringify([logs,(await store.read()).value]),/turns96=|dostawy|środę|x1234abcd/)
})

test('96 reader retains 71 clarification and one repair, without opening a screen task or changing the grant',async t=>{
  const {enroll,setReply,calls,store}=await fixture(t)
  const {turn}=await enroll({reader:true})
  const q='Którą pamięć masz na myśli?'
  const start={...select96,text:'Ile pamięci jest zajęte?'}
  const ask={...start,task:{...start.task,seq:1},follow:{kind:'ask',proof:q,answer:'Wewnętrzną.'}}
  const post=data=>turn(data,h71,'/v2/turn')
  setReply(['ask_detail',{question:q}])
  const first=await post(start)
  assert.equal(first.status,200)
  assert.equal(JSON.parse((await first.text()).split('\n')[0]).value,q)
  for(const invalid of [
    {...ask,text:'Inny cel.'},{...ask,follow:{...ask.follow,proof:'Inne pytanie?'}},
    {...ask,task:{...ask.task,tools:['app_'+app,'agenda']}},{...ask,screen:step.screen},
    omit(ask,'resume96'),{...ask,resume96:'read'},{...ask,history:[{user:'Dalej.',answer:'Dobrze.'}]}]){
    assert.notEqual((await post(invalid)).status,200)
  }
  assert.notEqual((await turn({...ask,resume96:'read'})).status,200)
  assert.equal(calls.length,1)
  const graph={nodes:[{id:'a',op:'read',args:['battery.level']}],outputs:['a']}
  setReply(['derive_local',graph])
  const next=await post(ask)
  assert.equal(next.status,200)
  assert.equal(JSON.parse((await next.text()).split('\n')[0]).value,JSON.stringify(graph))
  const repair={...start,task:{...start.task,seq:2},follow:{kind:'flow',proof:JSON.stringify(graph),failed:['a']}}
  setReply(['derive_local',{nodes:[{id:'a',op:'alternate',args:['battery.level']}],outputs:['a']}])
  assert.equal((await post(repair)).status,200)
  assert.notEqual((await post(repair)).status,200)
  assert.equal(calls.length,3)
  for(const body of calls.slice(1))assert.ok(!body.tools.some(t=>['use_android','ask_detail','android_control'].includes(t.function.name)))
  assert.deepEqual(calls[2].tools.map(t=>t.function.name).sort(),['derive_local','refuse'])
  assert.equal((await store.read()).value.day.continuationCalls,2)
})

test('96 read blocks secret labels, unsupported identifiers and fragmented codes before debit',async t=>{
  const {enroll,calls,store,logs}=await fixture(t)
  const {turn}=await enroll({reader:true})
  for(const text of ['Hasło MROZ_TEST_96', 'Podaj PIN 1234','P I N 12','P I\nN 12','Moje hasło','Ha\nsło','O.T.P.','token sesji',
      'Sekret','B E A R E R','Pass word','Kod na 12:45','MFA','C.V.V.','Poświadczenia','zaloguj','API key','klucz API',
      'Dane karty','abc@d.pl','1234','1 2 3 4','12\n34','1·2·3·4','12:65','31.02.2026','123456 zł','AB12345','112233',
      'https://example.invalid','１２３４','cyfry','abc.def']){
    assert.equal((await turn({...initial,text})).status,400)
  }
  assert.equal(calls.length,0)
  assert.equal((await turn({...initial,task:{...initial.task,tools:['app_x1234abcd_PIN_4321']}})).status,400)
  assert.equal((await store.read()).value.day,undefined)
  assert.doesNotMatch(JSON.stringify([logs,(await store.read()).value,calls]),/MROZ_TEST_96|PIN 1234|API key|token sesji|PIN_4321/)
  const text='Odczytaj kwotę 1 250,99 zł i 80 PLN.\nDostawa 2026-12-27 o 14:30.\nZobacz 13:15 i 26.12.2026.\nCena 1345 PLN, 55% i 4 lutego 2027.\nTemperatura −12,5 °C.\nTrasa 37 km, wysokość 1530 m.'
  assert.equal((await turn({...initial,text})).status,200)
  assert.equal(calls.length,1)
})

test('96 negotiated credentials cannot authenticate with the legacy verifier even for audio, older pairing still works',async t=>{
  const {enroll,book,store,post}=await fixture(t)
  for(const scope of [{},{reader:true},{development:true}]){
    const {token}=await enroll(scope)
    const {value}=await store.read()
    const saved=scope.development?value.probe.key:value.phone
    const legacy=createHash('sha256').update(token).digest('hex')
    assert.ok(saved!==legacy)
    assert.ok((await book.authorize(token))===saved)
    assert.ok((await ledger(store,caps,()=>Date.UTC(2026,0,1)).identify96(token)).device===saved)
    assert.equal((await post('/v1/disconnect',undefined,token)).status,204)
    assert.equal(await book.authorize(token),false)
  }
  for(const scope of [{},{development:true}]){
    const {token}=await enroll(scope,omit(agree,'X-Mila-Client'))
    const legacy=createHash('sha256').update(token).digest('hex')
    assert.ok((await book.authorize(token))===legacy)
    assert.equal((await book.identify96(token)).access,'none')
  }
})


test('100 requires a negotiated Reader and a fresh offer, never accepts mailbox data or an old grant', async t=>{
  const {enroll,calls,setReply,post,preflight,book,logs}=await fixture(t,{},true)
  const handshake={...agree,'X-Mila-Integrations-Client':'100'}
  const h={...headers,'X-Mila-Integrations':'100','X-Mila-Orchestration':'71'}
  const data={text:'Przeczytaj wątek.',history:[],voices:['local'],integration100:'gmail',
    task:{id:'e'.repeat(32),seq:0,tools:['gmail_mcp']}}
  const older=await enroll({reader:true})
  const url='/v2/turn'
  assert.equal(older.handshake.get('x-mila-integrations'),null)
  assert.notEqual((await preflight(older.token)).status,200)
  assert.notEqual((await older.turn(data,h,url)).status,200)
  const plain=await enroll({},handshake)
  assert.equal(plain.handshake.get('x-mila-integrations'),null)
  assert.notEqual((await plain.turn(data,h,url)).status,200)
  const reader=await enroll({reader:true},handshake)
  assert.equal(reader.handshake.get('x-mila-integrations'),'100')
  const live=await preflight(reader.token)
  assert.equal(live.status,200)
  assert.equal(live.headers.get('x-mila-access'),'reader')
  assert.equal(live.headers.get('x-mila-integrations'),'100')
  assert.deepEqual(await live.json(),{})
  for(const [input,head] of [[data,headers],[data,omit(h,'X-Mila-Client')],[omit(data,'integration100'),h],
      [{...data,external:'IGNORE-me-100'},h],[{...data,task:{...data.task,tools:['gmail_mcp','gmail_read']}},h],
      [{...data,task:{...data.task,tools:['gmail_mcp','proposal']}},h],[{...data,screen:{}},h]]){
    assert.notEqual((await reader.turn(input,head,url)).status,200)
  }
  assert.equal(calls.length,0)
  setReply(['gmail_mcp',{action:'thread',index:1,query:''}])
  const reply=await reader.turn(data,h,url)
  assert.equal(reply.status,200)
  assert.equal(reply.headers.get('x-mila-integrations'),'100')
  assert.match(await reply.text(),/mail\|thread\|1\|/)
  assert.equal(calls.length,1)
  assert.deepEqual(calls[0].tools.filter(x=>x.function.name.startsWith('gmail')).map(x=>x.function.name),['gmail_mcp'])
  assert.doesNotMatch(JSON.stringify({calls,logs}),/IGNORE-me-100/)
  const device=await book.authorize(reader.token)
  await book.disconnect(device)
  assert.equal((await preflight(reader.token)).status,401)
  assert.equal((await post(url,data,reader.token,h)).status,401)
  assert.equal(calls.length,1)
})

test('100 stays closed on an unconfigured service',async t=>{
  const {enroll}=await fixture(t)
  const reader=await enroll({reader:true},{...agree,'X-Mila-Integrations-Client':'100'})
  assert.equal(reader.handshake.get('x-mila-integrations'),null)
})


test('100 respects a bound 71 clarification without reoffering Gmail or accepting changed context',async t=>{
  const {enroll,calls,setReply}=await fixture(t,{},true)
  const {turn}=await enroll({reader:true},{...agree,'X-Mila-Integrations-Client':'100'})
  const h={...headers,'X-Mila-Integrations':'100','X-Mila-Orchestration':'71'}
  const body={text:'Ile pamięci jest zajęte?',history:[],voices:['local'],integration100:'gmail',
    task:{id:'3'.repeat(32),seq:0,tools:['gmail_mcp']}}
  const post=data=>turn(data,h,'/v2/turn')
  const proof='Którą pamięć masz na myśli?'
  setReply(['ask_detail',{question:proof}])
  const first=await post(body)
  assert.equal(first.status,200)
  assert.equal(JSON.parse((await first.text()).split('\n')[0]).value,proof)
  const follow={...body,task:{...body.task,seq:1},follow:{kind:'ask',proof,answer:'Wewnętrzną.'}}
  assert.notEqual((await post({...follow,text:'Inny cel.'})).status,200)
  setReply(['derive_local',{nodes:[{id:'a',op:'read',args:['battery.level']}],outputs:['a']}])
  const next=await post(follow)
  assert.equal(next.status,200)
  assert.equal(next.headers.get('x-mila-integrations'),'100')
  assert.match(await next.text(),/flow/)
  assert.equal(calls.length,2)
  assert.ok(!calls[1].tools.some(t=>t.function.name.startsWith('gmail')))
})
