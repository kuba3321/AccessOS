import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ledger,memory} from './ledger.mjs'
import {prepare70} from './plan.mjs'
import {launch60,screenAction,ownerEvent106,assertOffered70} from './capabilities.mjs'
import {decide70,openai101Recipient as recipient,state70} from './runtime70.mjs'

const app='x12345678_example', goal='Odczytaj wskazania.'
const node={id:'n01',role:'TextView',text:'Fikcyjny wpis',state:'',box:[1,1,100,100],ops:[]}
const control={...node,role:'Switch',text:'Tryb nocny',state:'checked=false',ops:['toggle']}
const view=(phase={context:[],next:''},item=node)=>({app,dialog:false,image:'',ops:['wait'],trail:[],phase,nodes:[item]})
const voice=(pending=false,paused=false)=>({interrupt:true,pending,paused})
const goals=[{id:'one',app,objective:'Odczytaj nazwę',dependsOn:[]},
  {id:'two',app,objective:'Odczytaj wynik',dependsOn:['one']}]

// Wire60 and Voice61Turn share the task ID, never the sequence or app list.
// Exercise the real offer, decoder, continuation binding and ledger without HTTP.
async function fixture(owner106,planned=true){
  const store=memory()
  const book=ledger(store,{recipient,openai101:true,migration101:true,owner105:true,owner106:true,
    dayTurns:100,monthTurns:200,dayChars:1000,monthChars:2000,taskSteps:80,taskNano:400000000,
    monthNano:10e9,taskMs:900000})
  const pair=owner106?await book.exchangeOwner105(await book.inviteOwner105(106),106):
    await book.exchangeProfile(await book.invite(true),true,false,true,false,true)
  const {device}=await book.identify96(pair.token)
  async function reserve(seq,screen,text=screen?.interrupt?'Popraw cel.':goal){
    const tools=screen?.interrupt?['voice61']:seq?['app_'+app]:['app_'+app,'control61']
    const task={id:'a'.repeat(32),seq,tools}
    const planning104=!screen || planned && !screen.interrupt
    const controls106=owner106 && !!screen?.nodes?.some(n=>n.ops.includes('toggle'))
    const input={task,text,screen,history:[],voices:['local'],features101:true,agent70:true,
      owner106,planning104,controls106,...(!seq?{agent71:true,relations71:[],targets71:[]}:{})}
    const progress101=screen?.app?state70(planned?
      (seq===1?'2.2.0.0.0.1':'2.1.1.0.0.0'):'2.1.0.0.0.1',true):undefined
    const ticket=await book.reserve(device,'turn',text.length,task,1000,screen,text,
      {owner106,planning104,controls106,progress101})
    if(!ticket)return null
    assert.ok(await book.dispatch101(ticket))
    const base=prepare70(input)
    return async(name,args={})=>{
      const call={name,args:JSON.stringify(args)}
      assert.ok(assertOffered70(base,call))
      const event=screen?screenAction(call,screen,task,input):launch60(call,task,input)
      if(owner106)assert.ok(ownerEvent106(input,event))
      const info={input:3,output:1,usd:0.0000001}
      const {binding}=await decide70({input,base,info,selected:{},check(){},invoke:async()=>event})
      return book.finish(ticket,info,binding)
    }
  }
  const start=await reserve(0)
  assert.ok(await start(planned?'plan_android':'use_android',planned?{goals}:{app}))
  return {reserve,store,book}
}

for(const owner of [false,true]){
  const name=owner?'OWNER106':'DEV'
  test(name+' cancellation stops a concurrent screen response but settles both debits',async()=>{
    const {reserve,store}=await fixture(owner)
    const read=await reserve(1,view({context:['Nazwa'],next:app}))
    const stop=await reserve(1,voice(),'Anuluj.')
    assert.ok(await stop('cancel'))
    assert.equal(await read('done',{id:'n01'}),false)
    assert.equal(await reserve(2,view()),null)
    assert.equal(await reserve(2,voice()),null)
    const {month}= (await store.read()).value
    assert.deepEqual([month.missing,month.heldNano,month.nanoUsd],[0,0,300])
  })

  test(name+' correction during playback followed by explicit resume keeps the original goal',async()=>{
    const {reserve}=await fixture(owner)
    assert.ok(await (await reserve(1,{...voice(false,true),overlap:true}))('correct'))
    assert.ok(await (await reserve(2,voice(false,true),'Wznów.'))('resume'))
    const page=view({context:['Odczytaj nazwę. Korekta użytkownika: Popraw cel.'],next:app})
    assert.equal(await reserve(1,page,'Inny cel.'),null)
    assert.ok(await (await reserve(1,page))('done',{id:'n01'}))
    assert.ok(await (await reserve(2,view({context:['Wynik','one — Fikcyjny wpis'],next:''})))('done',{id:'n01'}))
    assert.equal(await reserve(3,voice()),null)
  })

  test(name+' rejecting a pending question cancels the rest of the task',async()=>{
    const {reserve}=await fixture(owner)
    assert.ok(await (await reserve(1,voice(true),'Nie.'))('reject'))
    assert.equal(await reserve(1,view()),null)
  })
}

test('OWNER106 correction of an unissued proposal requires a fresh screen, never a stale confirmation',async()=>{
  const {reserve}=await fixture(true,false)
  assert.ok(await (await reserve(1,view(undefined,control)))('toggle',{id:'n01'}))
  assert.equal(await reserve(2,view()),null)
  assert.ok(await (await reserve(1,voice(true)))('correct'))
  assert.equal(await reserve(2,voice(true)),null)
  const fresh=view({context:['Korekta użytkownika: Popraw cel.'],next:''})
  assert.equal(await reserve(2,fresh,'Inny cel.'),null)
  assert.ok(await (await reserve(2,fresh))('done',{id:'n01'}))
  assert.equal(await reserve(3,view()),null)
})

test('OWNER106 pause invalidates a proposal and only explicit resume permits another observation',async()=>{
  const {reserve}=await fixture(true,false)
  assert.ok(await (await reserve(1,view(undefined,control)))('toggle',{id:'n01'}))
  assert.ok(await (await reserve(1,voice(true),'Wstrzymaj.'))('pause'))
  assert.equal(await reserve(2,voice(true)),null)
  assert.equal(await reserve(2,view()),null)
  assert.ok(await (await reserve(2,voice(false,true),'Wznów.'))('resume'))
  assert.ok(await (await reserve(2,view(undefined,control)))('toggle',{id:'n01'}))
  assert.ok(await (await reserve(3,voice(true),'Tak.'))('confirm'))
  assert.equal(await reserve(3,view()),null)
  assert.equal(await reserve(4,voice(true)),null)
})

test('revoking the generation while correcting a proposal settles usage without reopening it',async()=>{
  const {reserve,store,book}=await fixture(true,false)
  assert.ok(await (await reserve(1,view(undefined,control)))('toggle',{id:'n01'}))
  const correct=await reserve(1,voice(true))
  assert.ok(await book.revoke('owner',(await book.sessions()).owner))
  assert.equal(await correct('correct'),false)
  assert.equal(await reserve(2,view()),null)
  const {month,work}= (await store.read()).value
  assert.deepEqual([month.missing,month.heldNano,month.nanoUsd],[0,0,300])
  const [task]=Object.values(work)
  assert.ok(!task.pendingControl106 && !task.ready && !task.voiceActive && !task.next && !task.scope)
})
