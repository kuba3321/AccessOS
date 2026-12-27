import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ledger,memory} from './ledger.mjs'
import {migrationStore101} from './budget101.mjs'
import {makeServer,settings} from './server.mjs'
import {openai101Recipient} from './runtime70.mjs'
import {createHash} from 'node:crypto'
import {once} from 'node:events'
const env={MIGRATION_101:'trial',FAST_API_KEY:'synthetic',FAST_PROVIDER:'openai',FAST_MODEL:'gpt-6.1-terra',
 ADVANCED_API_KEY:'synthetic',ADVANCED_PROVIDER:'openai',ADVANCED_MODEL:'gpt-6.2-sol',ADVANCED_ENABLED:'true',
 MAX_TURNS:'300',MAX_SPEECH_CHARS:'0',MONTH_CHARS:'300000',MONTH_TURNS:'6000',USAGE_BUCKET:'test101',
 DEVICE_TOKEN_SHA256:'2'.repeat(64),TRIAL_OWNER_SHA256:'3'.repeat(64),MODEL_MONTH_NANO:'10000000000',INTEGRATIONS_100:'gmail'}
const caps={recipient:openai101Recipient,openai101:true,migration101:true,
 dayTurns:300,monthTurns:6000,dayChars:1,monthChars:1,taskMs:900000,taskNano:400000000,taskSteps:80,monthNano:10e9}
test('discovery is bound to the paired credential and drops with revocation',async t=>{
 const book=ledger(memory(),caps)
 const server=makeServer({...settings(env),book,log:()=>{},reading:async function*({body,onUsage}){
   const choices=body.response_format.json_schema.schema.properties.choice.enum
   assert.deepEqual(choices,['none','contact_lookup'])
   assert.doesNotMatch(body.messages[0].content,/agenda/)
   assert.match(body.messages[0].content,/contact_lookup/)
   onUsage({usd:.0001,input:30,output:4})
   yield {delta:{content:JSON.stringify({answer:'Osoba.',quotes:['Leon Mróz'],choice:'contact_lookup',anchor:body.messages[1].content.includes('Short')?'Leo':'Leon Mróz'})}}
 },plan:async function*({body,input,onUsage}){
   assert.equal(input.offers103,true)
   const tools=body.tools.map(x=>x.function.name)
   assert.ok(tools.includes('gmail_mcp') && tools.includes('contact_lookup'))
   onUsage({usd:.0001,input:30,output:4})
   yield {type:'say',text:'Dzień dobry.'}
 }})
 server.listen(0,'127.0.0.1')
 await once(server,'listening')
 t.after(()=>server.close())
 const headers={'content-type':'application/json','x-mila-agent':'70','x-mila-client':'96',
   'x-mila-recipient':openai101Recipient,'x-mila-features-client':'101','x-mila-orchestration':'71'}
 const base='http://127.0.0.1:'+server.address().port
 const post=(path,extra,payload)=>fetch(base+path,{method:'POST',headers:{...headers,...extra},body:JSON.stringify(payload)})
 const pair=await post('/v1/pair',{'x-mila-offers-client':'103','x-mila-integrations-client':'100','x-mila-identity-client':'90',
    'x-mila-memory-client':'81','x-mila-paths-client':'82','x-mila-context-client':'93'}, {pin:await book.invite(false,true)})
 assert.equal(pair.status,200)
 assert.equal(pair.headers.get('x-mila-offers'),'103')
 const {token}=await pair.json()
 const who=await book.identify96(token)
 assert.equal(who.offers103,true)
 const ask=(t,agree)=>post('/v2/agent',{authorization:'Bearer '+t,'x-mila-integrations':'100',...(agree?{'x-mila-offers':'103'}:{})},
    {offers103:true,text:'Chcę znaleźć kontakt.',history:[],voices:['local'],task:{id:'b'.repeat(32),seq:0,
     tools:['agenda','gmail_mcp','contact_lookup']},integration100:'gmail'})
 assert.ok([400,412].includes((await ask(token,false)).status))
 const answer=await ask(token,true)
 assert.equal(answer.status,200)
 assert.equal(answer.headers.get('x-mila-offers'),'103')
 const read=(tools,question='Kto?')=>post('/v1/reading',{authorization:'Bearer '+token,'x-mila-integrations':'100','x-mila-reading':'102'},
    {consent:'fictional102',mode:'question',question,fragment:'Leon Mróz.',consumers103:tools})
 for (const invalid of ['send','agenda,send','agenda,agenda','contact_lookup,agenda','',null,['agenda']])
   assert.equal((await read(invalid)).status,400)
 const ok=await read('contact_lookup')
 assert.equal(ok.status,200)
 assert.equal((await read('contact_lookup','Short')).status,502)
 assert.equal((await ok.json()).choice,'contact_lookup')
 await book.disconnect(who.device)
 assert.equal((await ask(token,true)).status,401)
 const old=await book.exchangeProfile(await book.invite(false,true),true,true,true,true,true,true)
 assert.ok([400,412].includes((await ask(old.token,true)).status))
})
