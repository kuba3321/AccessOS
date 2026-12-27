import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ledger,memory} from './ledger.mjs'

const app='x12345678_example',other='x23456789_other',tools=['app_'+app,'app_'+other]
const goal='Odczytaj wskazanie.',first='Chodziło mi o tytuł.',last='Odczytaj długość.'
const view={app,dialog:false,image:'/9j/2Q==',trail:[],phase:{context:[],next:''},ops:['wait'],
  nodes:[{id:'n01',role:'TextView',text:'Fikcyjna etykieta',state:'',box:[1,1,100,100],ops:[]}]}
const usage={usd:.0001,input:30,output:4,continueControl:false}
const correct={correct106:true},resume={resume106:true},pause={pause106:true}
async function fixture(){
  let now=Date.UTC(2026,1,1)
  const store=memory()
  const book=ledger(store,{owner105:true,owner106:true,migration101:true,openai101:true,
    dayTurns:100,monthTurns:100,dayChars:1000,monthChars:1000,monthNano:1e9},()=>now)
  const {token}=await book.exchangeOwner105(await book.inviteOwner105(106),106)
  const {device}=await book.identify96(token)
  const reserve=(seq,screen,text,tools,options)=>book.reserve(device,'turn',text.length,
    {id:'a'.repeat(32),seq,tools},1e6,screen,text,{owner106:true,...options})
  const finish=(ticket,binding,more=false)=>book.finish(ticket,{...usage,continueControl:more},binding)
  const start=await reserve(0,undefined,goal,[...tools,'control61'],{planning104:true})
  assert.ok(await finish(start,{app,profile101:'standard'},true))
  const voice=(seq,text,flags={},revision179=true,broad172=false)=>reserve(seq,
    {interrupt:true,pending:false,paused:seq>1,...flags},text,['voice61'],{revision179,broad172})
  const image=(seq=1,text,changes={})=>reserve(seq,{...view,...(text?{image:'/9j/Af/Z',ops:[],
    phase:{next:'',context:['Korekta użytkownika: '+text]}}:{}),...changes},goal,tools,
    {hybrid149:true,image106:true})
  return {book,store,voice,image,finish,expire:(ms=400000)=>{now+=ms}}
}

test('179 pause or correction holds the same window until resume, only the last correction survives',async()=>{
  for(const initial of [pause,correct])for(const during of [true,false]){
    const {book,store,voice,image,finish}=await fixture()
    assert.equal(await voice(1,first),false)
    const issued=await image()
    assert.ok(await book.dispatch101(issued))
    if(!during)assert.ok(await finish(issued,{app},true))
    assert.ok(await finish(await voice(1,initial===pause?'Pauza.':first),initial))
    if(during){
      assert.equal(await voice(2,last),false)
      assert.ok(await finish(issued,{app},true))
    }
    assert.equal(await image(2),false)
    assert.equal(await image(2,first),false)
    assert.ok(await finish(await voice(2,first),correct))
    assert.ok(await finish(await voice(3,last),correct))
    assert.ok(await finish(await voice(4,'Jaki jest stan?'),{status168:true}))
    assert.equal(await image(2,last),false)
    assert.ok(await finish(await voice(5,'Wznów.'),resume))
    assert.equal(await voice(6,last),false)
    const prompt=()=>voice(6,'Potwierdzam.',{pending:true,paused:false},false)
    assert.ok(await finish(await prompt(),{decision106:true}))
    assert.equal(await voice(7,'Tak.',{pending:true,paused:false},false),false)
    assert.equal(await image(2,first),false)
    assert.equal(await image(2,last,{app:other}),false)
    assert.equal(await image(2,last,{ops:['wait']}),false)
    assert.equal(await image(2,last,{trail:['Krok']}),false)
    assert.ok(await finish(await image(2,last),{terminal168:true}))
    assert.equal(await image(3,last),false)
    assert.equal(await voice(7,last),false)
    const saved=JSON.stringify((await store.read()).value)
    for(const text of [goal,first,last,app])assert.ok(!saved.includes(text))
    const bill=await book.budget101()
    assert.equal(bill.turns,9)
    assert.equal(bill.reserved,0)
  }
})

test('179 rejects a false pause, context downgrade, outstanding command and stale resume',async()=>{
  const {voice,image,finish,expire}=await fixture()
  assert.ok(await finish(await image(),{app},true))
  assert.equal(await voice(1,first,{paused:true}),false)
  assert.ok(await finish(await voice(1,first),correct))
  for(const flags of [{paused:false},{overlap:true},{pending:true,paused:false}])
    assert.equal(await voice(2,last,flags),false)
  assert.equal(await voice(2,last,{},false),false)
  assert.equal(await voice(2,'Tak.',{pending:true,paused:false},false),false)
  const correction=await voice(2,last)
  assert.equal(await voice(2,last),false)
  assert.equal(await voice(3,'Wznów.'),false)
  assert.ok(await finish(correction,correct))
  const request=await voice(3,'Wznów.')
  expire()
  assert.equal(await finish(request,resume),false)
  assert.equal(await image(2,last),false)
})

test('179 cannot revive a terminal read or reuse a revoked or malformed command',async()=>{
  for(const reason of ['terminal','cancel','secret','wrong','missing']){
    const {voice,image,finish}=await fixture()
    const issued=await image()
    assert.ok(await finish(await voice(1,first),correct))
    const terminal=reason==='terminal'
    assert.ok(await finish(issued,terminal?{terminal168:true}:{app},!terminal))
    if(!terminal){
      const ticket=await voice(2,reason==='secret'?'Otwórz konto.':last)
      const binding={cancel:{cancel106:true},secret:correct,wrong:{decision106:true}}[reason]
      assert.equal(await finish(ticket,binding),reason==='cancel')
    }
    assert.equal(await voice(terminal?2:3,'Wznów.'),false)
    assert.equal(await image(2,last),false)
    assert.equal(await image(2,first),false)
  }
})

test('179 an overtaken or late command cannot pause or correct a finished read',async()=>{
  for(const early of [false,true])for(const binding of [pause,correct,{status168:true}]){
    const {book,voice,image,finish}=await fixture()
    const issued=await image()
    const pending=early && await voice(1,first)
    assert.ok(await finish(issued,{terminal168:true}))
    const receipt=pending || await voice(1,first)
    assert.ok(await book.dispatch101(receipt))
    assert.equal(receipt.late168,true)
    assert.equal(await finish(receipt,binding),binding.status168===true)
    assert.equal(await voice(2,last),false)
    assert.equal(await image(2,first),false)
  }
})

test('179 pause alone returns only the original slot, a legacy correction still supports manual consent',async()=>{
  for(const legacy of [false,true]){
    const {voice,image,finish}=await fixture()
    assert.ok(await finish(await image(),{app},true))
    assert.ok(await finish(await voice(1,first,{},!legacy),legacy?correct:pause))
    if(!legacy)assert.ok(await finish(await voice(2,'Wznów.'),resume))
    assert.equal(await image(2,legacy?undefined:first),false)
    assert.ok(await finish(await image(2,legacy?first:undefined),{terminal168:true}))
  }
})

async function finalRead({legacy=false,prompt=false}={}){
  const f=await fixture()
  const {voice,image,finish}=f
  assert.ok(await finish(await image(),{app},true))
  assert.ok(await finish(await voice(1,last,{},!legacy),correct))
  if(!legacy)assert.ok(await finish(await voice(2,'Wznów.'),resume))
  let seq=legacy?2:3
  if(prompt)assert.ok(await finish(await voice(seq++,'Tak.',{paused:false,pending:true},false),{decision106:true}))
  const plain=(flags={},revision=false,broad=false,n=seq)=>voice(n,'Jaki jest stan?',{paused:false,...flags},revision,broad)
  const photo=await image(2,last)
  assert.ok(await f.book.dispatch101(photo))
  return {...f,plain,photo,seq}
}

test('179 final read has only one restricted interrupt, including a late or overtaken receipt',async()=>{
  for(const order of ['voice','image','late'])for(const binding of [{status168:true},{cancel106:true},{unclear168:true}]){
    const {book,image,finish,plain,photo,seq}=await finalRead({prompt:order==='late'})
    if(order==='late')assert.ok(await finish(photo,{terminal168:true}))
    for(const flags of [{pending:true},{paused:true},{paused:true,overlap:true}])
      assert.equal(await plain(flags),false)
    assert.equal(await plain({},true),false)
    assert.equal(await plain({},false,true),false)
    const command=await plain()
    assert.ok(command?.late168)
    assert.equal(await plain({},false,false,seq+1),false)
    if(order==='image')assert.ok(await finish(photo,{terminal168:true}))
    assert.ok(await book.dispatch101(command))
    assert.equal(await book.dispatch101(command),false)
    assert.ok(await finish(command,binding))
    if(order==='voice')assert.equal(await finish(photo,{terminal168:true}),!binding.cancel106)
    assert.equal(await plain(),false)
    assert.equal(await plain({},false,false,seq+1),false)
    assert.equal(await image(3,last),false)
    const bill=await book.budget101()
    assert.equal(bill.turns,seq+3)
    assert.equal(bill.reserved,0)
  }
})

test('179 final voice cannot authorize anything or release a result after an uncertain command',async()=>{
  for(const binding of [pause,correct,resume,{decision106:true},{revoke172:true},{status168:true,cancel106:true},undefined]){
    const {finish,plain,photo}=await finalRead()
    const command=await plain()
    assert.ok(command?.late168)
    assert.equal(await finish(command,binding),false)
    assert.equal(await finish(photo,{terminal168:true}),false)
  }
  const {book,finish,plain,photo}=await finalRead({legacy:true})
  assert.equal(await plain(),false)
  assert.ok(await finish(photo,{terminal168:true}))
  assert.equal(await plain(),false)
  assert.equal((await book.budget101()).reserved,0)
})

test('179 final read cannot outlive its late window or race a lost image or voice receipt',async()=>{
  for(const reason of ['timeout','voice','image','continuation']){
    const {book,finish,plain,photo,expire}=await finalRead()
    const command=await plain()
    assert.ok(command)
    if(reason==='voice'){
      assert.equal(await book.finish(command,{}),false)
      assert.equal(await finish(photo,{terminal168:true}),false)
    }else{
      if(reason==='timeout'){
        assert.ok(await finish(photo,{terminal168:true}))
        expire(5000)
      }else if(reason==='image')assert.equal(await book.finish(photo,{}),false)
      else assert.equal(await finish(photo,{app},true),false)
      assert.equal(await book.dispatch101(command),false)
      assert.equal(await finish(command,{status168:true}),false)
    }
    assert.equal((await book.budget101()).reserved,['voice','image'].includes(reason)?1e6:0)
  }
})
