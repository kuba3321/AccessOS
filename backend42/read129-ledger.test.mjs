import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ledger,memory} from './ledger.mjs'

const app='x12345678_example',other='x23456789_other'
const grants=['app_'+app,'app_'+other]
const id='a'.repeat(32),goal='Odczytaj wskazanie.',correction='Chodziło mi o tytuł.'
const context='Korekta użytkownika: '+correction
const view={app,dialog:false,image:'',trail:[],phase:{context:[],next:''},ops:[],
  nodes:[{id:'n01',role:'TextView',text:'Fikcyjna etykieta',state:'',box:[1,1,100,100],ops:[]}]}
const usage={usd:.0001,input:30,output:4,continueControl:false}
const done={done129:true},correct={correct106:true}
async function fixture({target=app,tools=grants,plan=false,caps={}}={}){
  let now=Date.UTC(2026,1,1)
  const store=memory()
  const book=ledger(store,{owner105:true,owner106:true,migration101:true,openai101:true,
    dayTurns:100,monthTurns:100,dayChars:1000,monthChars:1000,monthNano:1e9,...caps},()=>now)
  const {token}=await book.exchangeOwner105(await book.inviteOwner105(106),106)
  const {device}=await book.identify96(token)
  const reserve=(seq,screen,text,offered,options={},key=id)=>book.reserve(device,'turn',text.length,
    {id:key,seq,tools:offered},1e6,screen,text,{owner106:true,read129:true,...options})
  const first=await reserve(0,undefined,goal,[...tools,'control61'],{read129:false,planning104:true})
  assert.ok(first)
  assert.ok(await book.finish(first,{...usage,continueControl:true},{app:target,profile101:'standard',planning104:plan}))
  const screen=(seq,changes={},options={},text=goal,catalog=tools)=>reserve(seq,{...view,app:target,
    phase:{context:seq===1?[]:[context],next:''},...changes},text,catalog,options)
  const voice=(changes={},options={},text=correction,seq=1,key=id)=>reserve(seq,
    {interrupt:true,pending:false,paused:false,...changes},text,['voice61'],options,key)
  const finish=(ticket,binding,info=usage)=>book.finish(ticket,info,binding)
  return {book,store,screen,voice,finish,advance:ms=>{now+=ms},expire:()=>{now+=400000}}
}

test('read129 binds one corrected read in both settlement orders, including early voice',async()=>{
  for(const early of [false,true])for(const voiceFirst of [false,true]){
    const {book,store,screen,voice,finish}=await fixture()
    const a=await (early?voice():screen(1)),b=await (early?screen(1):voice())
    assert.ok(a && b)
    const [v,s]=early?[a,b]:[b,a]
    assert.equal(await voice(),false)
    assert.ok(await (voiceFirst?finish(v,correct):finish(s,done)))
    assert.equal(await screen(2),false)
    assert.ok(await (voiceFirst?finish(s,done):finish(v,correct)))
    const saved=JSON.stringify((await store.read()).value)
    for(const text of [goal,correction,context,app,view.nodes[0].text])assert.ok(!saved.includes(text))
    for(const changes of [{app:other},{phase:{context:[],next:''}},{phase:{context:[context+'!'],next:''}},
      {ops:['wait']},{nodes:[{...view.nodes[0],ops:['click']}]}])assert.equal(await screen(2,changes),false)
    assert.equal(await screen(2,{},{read129:false}),false)
    assert.equal(await screen(2,{},{},goal+'!'),false)
    assert.equal(await screen(2,{},{},goal,[grants[0]]),false)
    const results=await Promise.all([screen(2),screen(2)])
    assert.equal(results.filter(Boolean).length,1)
    assert.ok(await finish(results.find(Boolean),done))
    assert.equal(await screen(2),false)
    assert.equal(await screen(3),false)
    assert.equal(await voice(),false)
    const budget=await book.budget101()
    assert.equal(budget.reserved,0)
    assert.equal(budget.turns,4)
  }
})

test('read129 voice may settle before screen reservation but cannot authorize a different protocol',async()=>{
  const {voice,screen,finish}=await fixture()
  assert.ok(await finish(await voice(),correct))
  assert.equal(await screen(1,{},{read129:false}),false)
  assert.ok(await finish(await screen(1),done))
  assert.ok(await finish(await screen(2),done))
})

test('read129 concurrent reservations and receipts spend the original budget only once',async()=>{
  const {voice,screen,finish,book}=await fixture()
  const [s,v]=await Promise.all([screen(1),voice()])
  assert.ok(s && v)
  assert.deepEqual(await Promise.all([finish(s,done),finish(v,correct)]),[true,true])
  assert.ok(await finish(await screen(2),done))
  assert.equal((await book.budget101()).trial,400000)
})

test('read129 failure without usage leaves the hold and disables a late second leg',async()=>{
  for(const early of [false,true]){
    const {book,screen,voice,finish}=await fixture()
    const failed=await (early?voice():screen(1))
    assert.ok(failed)
    assert.equal(await finish(failed,undefined,{}),false)
    assert.equal(await (early?screen(1):voice()),false)
    assert.equal(await screen(2),false)
    assert.equal((await book.budget101()).reserved,1e6)
  }
})

test('read129 refuses expired, untagged, unrelated, paused and repeated voice',async()=>{
  const {voice,screen,finish,advance}=await fixture()
  for(const bad of [{pending:true},{paused:true},{paused:true,overlap:true}])assert.equal(await voice(bad),false)
  for(const text of ['', ' ', 'a'.repeat(136)])assert.equal(await voice({},{},text),false)
  assert.equal(await voice({},{},correction,1,'b'.repeat(32)),false)
  const first=await screen(1)
  assert.equal(await voice({},{read129:false}),false)
  assert.ok(await finish(first,done))
  // A transcription can arrive after the first result. Only the tagged
  // correction may reserve a slot, strictly before the 12-second cutoff.
  assert.equal(await voice({},{read129:false}),false)
  advance(12000)
  assert.equal(await voice(),false)
  assert.equal(await screen(2),false)
  const old=await fixture()
  const normal=await old.screen(1,{},{read129:false})
  assert.equal(await old.voice(),false)
  assert.ok(await old.finish(normal,undefined))
})

test('read129 one late transcription joins only its original done and cannot trigger review',async()=>{
  const {book,voice,screen,finish,advance}=await fixture()
  const first=await screen(1)
  assert.equal(await book.review(first.device,first,usage,1e6),false)
  advance(20000)
  assert.ok(await finish(first,done))
  advance(11999)
  assert.equal(await screen(2),false)
  assert.equal(await voice({pending:true}),false)
  assert.equal(await voice({},{},correction,1,'b'.repeat(32)),false)
  const replies=await Promise.all([voice(),voice()])
  assert.equal(replies.filter(Boolean).length,1)
  advance(2000)
  assert.ok(await finish(replies.find(Boolean),correct))
  assert.equal(await voice(),false)
  assert.equal(await screen(2,{phase:{context:[context+'!'],next:''}}),false)
  const second=await screen(2)
  assert.ok(second)
  assert.equal(await book.review(second.device,second,usage,1e6),false)
  assert.ok(await finish(second,done))
  assert.equal(await screen(2),false)
  assert.equal(await voice(),false)
  assert.equal((await book.budget101()).turns,4)
})

test('read129 late admission requires a certain done and ends with the original task or STOP',async()=>{
  for(const reason of ['abort','uncertain','deadline','revoke','cancel','status']){
    const {book,voice,screen,finish,advance}=await fixture({caps:{taskMs:10000}})
    const first=await screen(1)
    if(reason==='uncertain')assert.equal(await finish(first,undefined,{}),false)
    else assert.ok(await finish(first,reason==='abort'?undefined:done))
    if(reason==='deadline')advance(10000)
    if(reason==='revoke')assert.ok(await book.revoke('owner',(await book.sessions()).owner))
    if(reason==='cancel' || reason==='status'){
      const late=await voice()
      assert.ok(late)
      assert.ok(await finish(late,reason==='cancel'?{cancel106:true}:{}))
    }
    assert.equal(await voice(),false)
    assert.equal(await screen(2),false)
  }
})

test('read129 requires both terminal done and correction, never status, pause, consent, failure or STOP',async()=>{
  for(const voiceFirst of [true,false])for(const [v,s] of [[correct,undefined],[{},done],[undefined,done],
    [{pause106:true},done],[{...correct,pause106:true},done],[{decision106:true},done],[{cancel106:true},done]]){
    const {voice,screen,finish,book}=await fixture()
    const read=await screen(1),reply=await voice()
    assert.ok(read && reply)
    if(voiceFirst){await finish(reply,v);await finish(read,s)}
    else {await finish(read,s);await finish(reply,v)}
    assert.equal(await screen(2),false)
    assert.equal(await voice({},{},correction,2),false)
    assert.equal((await book.budget101()).reserved,0)
  }
})

test('read129 rejects non-passive screens, clocks, plans and scope changes',async()=>{
  const {screen}=await fixture()
  for(const bad of [{ops:['wait']},{trail:['tekst']},{dialog:true},{app:other},
    {phase:{context:[context],next:''}},{nodes:[{...view.nodes[0],ops:['click']}]}])assert.equal(await screen(1,bad),false)
  for(const options of [{planning104:true},{image106:true},{controls106:true},{caption123:true},{choice125:true}])
    assert.equal(await screen(1,{},options),false)
  for(const config of [{target:'clock',tools:['app_clock']},{plan:true}]){
    const blocked=await fixture(config)
    assert.equal(await blocked.voice(),false)
    assert.equal(await blocked.screen(1),false)
  }
})

test('read129 retains the deadline, revocation and original task limits',async()=>{
  for(const reason of ['expire','revoke','budget']){
    const f=await fixture(reason==='budget'?{caps:{taskNano:1250000}}:{})
    const read=await f.screen(1)
    assert.ok(read)
    if(reason==='budget'){assert.equal(await f.voice(),false);continue}
    const v=await f.voice()
    assert.ok(await f.finish(read,done))
    if(reason==='expire')f.expire()
    else assert.ok(await f.book.revoke('owner',(await f.book.sessions()).owner))
    assert.equal(await f.finish(v,correct),false)
    assert.equal(await f.screen(2),false)
  }
})
