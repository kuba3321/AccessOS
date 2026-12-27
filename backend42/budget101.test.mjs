import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ledger,memory} from './ledger.mjs'
import {decide70,route70} from './runtime70.mjs'
import {prepare70} from './plan.mjs'
import {launch60,screenAction,assertOffered70} from './capabilities.mjs'
import {migrationStore101} from './budget101.mjs'

const caps={openai101:true,migration101:true,taskMs:900000,taskNano:400000000,taskSteps:80,
  dayTurns:300,monthTurns:6000,dayChars:1,monthChars:1,monthNano:10e9}
const usage={usd:.005,input:700,output:100}
const task={id:'a'.repeat(32),seq:0,tools:['control61','app_clock','app_calendar']}
const goal='Fikcyjne odczyty'
const next={...task,seq:1,tools:task.tools.slice(1)}

async function setup(overrides={}) {
  const start=Date.parse('2026-12-20T13:00Z')
  let now=start
  const store=migrationStore101(memory())
  const book=ledger(store,{...caps,...overrides},()=>now)
  const device=await book.authorize(await book.exchange(await book.invite(true)))
  const denied=[]
  const options={onDenied101:code=>denied.push(code)}
  const reserve=(scope,hold,extra={})=>book.reserve(device,'turn',goal.length,scope,hold,
    scope?.seq?{app:'clock'}:null,goal,{...options,...extra})
  const begin=async (apps,control=true)=>{
    const startTask=control?task:{...task,tools:next.tools}
    const ticket=await reserve(startTask,60000000)
    assert.ok(ticket)
    const input={task:startTask,features101:true}
    const goals=apps.map((app,i)=>({id:'s'+i,app,objective:'Próba '+i,dependsOn:[]}))
    const call=goals.length===1 ? {name:'use_android',args:'{"app":"clock"}'} :
      {name:'plan_android',args:JSON.stringify({goals})}
    const info={...usage}
    const {binding}=await decide70({input,base:{},selected:{},check(){},info,
      invoke:async()=>launch60(call,startTask,input)})
    now+=23000
    assert.ok(await book.finish(ticket,info,binding))
    return ticket
  }
  return {book,store,device,denied,options,reserve,begin,start,advance:ms=>{now+=ms}}
}

const view={app:'x12345678_example',dialog:false,ops:['vision'],image:'',nodes:[],trail:[],phase:{context:[],next:''}}
const photo={...view,image:'/9j/2Q==',ops:['tap','swipe_left']}
const tree={...view,ops:['wait']}
const hold=10000000
const visualInput=(seq,screen)=>({agent70:true,features101:true,text:goal,history:[],voices:['local'],screen,
  task:{id:task.id,seq,tools:seq?['app_'+view.app]:['app_'+view.app,'control61']}})
async function settle(book,ticket,screen,name,args){
  const input=visualInput(ticket.seq,screen)
  const base=prepare70(input)
  const call={name,args:JSON.stringify(args)}
  assert.ok(assertOffered70(base,call))
  const info={...usage,images:screen?.image?1:0}
  const {binding}=await decide70({input,base,info,selected:{},check(){},invoke:async()=>
    screen?screenAction(call,screen,input.task,input):launch60(call,input.task,input)})
  assert.ok(await book.finish(ticket,info,binding))
}
async function visualTask(){
  const {book,store,device,start}=await setup()
  const take=(seq,screen)=>ledger(store,caps,()=>start).reserve(device,'turn',goal.length,
    visualInput(seq,screen).task,hold,screen,goal)
  await settle(book,await take(0),undefined,'use_android',{app:view.app})
  await settle(book,await take(1,view),view,'vision',{})
  const frame=await take(2,photo)
  assert.ok(await book.dispatch101(frame))
  return {book,device,take,frame}
}

test('DEV OpenAI offers the gesture but never a second model pass on its pixels',()=>{
  const input=visualInput(2,photo)
  const names=screen=>prepare70({...input,screen},{review:true}).tools.map(t=>t.function.name)
  assert.ok(names(photo).includes('tap'))
  assert.ok(names(tree).includes('request_review'))
  assert.ok(!names(photo).includes('request_review'))
  const fast={kind:'openai',model:'fast',endpoint:'https://test.invalid',supports:()=>true}
  const pair={fast,advanced:{...fast,model:'advanced'}}
  assert.equal(route70({input,pair,enabled:true}).review,null)
})

test('DEV image review cannot spend or replace the hold after uncertain dispatch',async()=>{
  const {book,device,take,frame}=await visualTask()
  const before=await book.budget101()
  assert.equal(await book.review(device,frame,{...usage,images:1},hold),false)
  assert.equal(await book.finish(frame,{}),false)
  assert.equal(await take(2,photo),false)
  assert.equal(await take(3,tree),false)
  assert.deepEqual(await book.budget101(),before)
  assert.equal(before.reserved,hold)
})

test('DEV gesture binds a tree across restart and permanently consumes the image offer for that task',async()=>{
  const {book,take,frame}=await visualTask()
  const info={...usage,continueControl:true}
  await settle(book,frame,photo,'tap',{box:[100,100,200,200],value:'Ikona'})
  assert.equal(await take(3,photo),false)
  assert.equal(await take(3,view),false)
  await settle(book,await take(3,tree),tree,'wait',{})
  assert.equal(await take(4,view),false)
  assert.equal(await book.finish(await take(4,tree),info,{app:view.app,photo:true}),false)
  assert.equal(await take(5,photo),false)
  const totals=await book.budget101()
  assert.deepEqual([totals.images,totals.turns,totals.reserved],[1,5,0])
})

test('the verified plan tightens both the original grant ceiling and deadline without restarting them',async()=>{
  for(const [apps,steps,ms,nano,control] of [
    [['clock'],12,120000,40000000,false],
    [['clock'],35,300000,100000000,true],
    [['clock','clock'],35,300000,100000000],
    [['clock','calendar'],80,900000,400000000],
    [Array(11).fill('clock'),80,900000,400000000]
  ]) {
    const {begin,store,start,reserve,denied,book}=await setup()
    const ticket=await begin(apps,control)
    const state=(await store.read()).value
    const item=state.work[ticket.taskKey]
    assert.deepEqual([item.steps101,item.until,item.ceiling101,ticket.until],[steps,start+ms,nano,start+ms])
    assert.ok(!JSON.stringify(state).includes('Próba'))
    assert.equal(await reserve(next,nano-5000000+1),false)
    assert.deepEqual(denied,['task_cost'])
    assert.equal((await book.budget101()).trial,5000000)
    assert.ok(await reserve(next,nano-5000000))
  }
})

test('an oversized quote cannot grant a higher profile for one offered app',async()=>{
  const {reserve,denied,book}=await setup()
  const one={...task,tools:['control61','app_clock']}
  assert.equal(await reserve(one,100000001),false)
  assert.deepEqual(denied,['task_cost'])
  assert.equal((await book.budget101()).turns,0)
  assert.ok(await reserve(one,100000000))
})

test('progress can never add replans, time or steps to an active plan',async()=>{
  const {begin,reserve,denied,advance}=await setup()
  await begin(['clock','clock'])
  assert.equal(await reserve(next,1000000,{progress101:{remaining:2,completed:0,replans:4}}),false)
  assert.equal(await reserve(next,1000000,{progress101:{remaining:9,completed:2,replans:0}}),false)
  advance(277000)
  assert.equal(await reserve(next,1000000),false)
  assert.deepEqual(denied,['task_progress','task_progress','task_time'])
})

test('a refused review preserves its active hold and reports only a fixed reason',async()=>{
  const {book,device,denied,options,reserve,begin}=await setup()
  await begin(['clock','clock'])
  const held=await reserve(next,33000000)
  assert.equal(await book.review(device,held,usage,90000001,options.onDenied101),false)
  assert.deepEqual(denied,['task_cost'])
  assert.equal((await book.budget101()).reserved,33000000)
  assert.equal((await book.budget101()).trial,38000000)
  assert.ok(await book.finish(held,usage))
  assert.equal((await book.budget101()).trial,10000000)
})

test('budget refusals distinguish advanced allowance, trial balance and the shared monthly ceiling',async()=>{
  const a=await setup({taskAdvanced:0})
  assert.equal(await a.reserve(task,1000000,{advanced:true}),false)
  assert.deepEqual(a.denied,['advanced_calls'])
  for(const [monthNano,reason] of [[10e9,'trial_cost'],[200000000,'monthly_cost']]) {
    const {reserve,denied,book}=await setup({monthNano})
    const hold=Math.min(1e9,monthNano)
    assert.ok(await reserve(null,hold))
    assert.equal(await reserve(null,1),false)
    assert.deepEqual(denied,[reason])
    assert.equal((await book.budget101()).reserved,hold)
  }
})
