import { test } from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { ledger, memory } from './ledger.mjs'
import { migrationStore101 } from './budget101.mjs'
import { openai101Recipient as recipient } from './runtime70.mjs'
import { providers } from './providers.mjs'
import { makeServer } from './server.mjs'
import { runAdaptive102 } from '../tools/Adaptive102.mjs'

// Real HTTP validation, planner routing, ledger and revocation. Synthetic device and providers only.
async function exercise(t,{linked=true,wrong=false,refuse=false,interrupt=false,firstState}={}) {
  const book=ledger(migrationStore101(memory()),{recipient,openai101:true,migration101:true,
    dayTurns:300,monthTurns:6000,dayChars:1,monthChars:1,taskMs:900000,taskNano:400000000,taskSteps:80,monthNano:10e9})
  const pair=providers({FAST_PROVIDER:'openai',FAST_API_KEY:'synthetic',FAST_MODEL:'gpt-6.1-terra',
    ADVANCED_PROVIDER:'openai',ADVANCED_API_KEY:'synthetic',ADVANCED_MODEL:'gpt-6.2-sol'})
  const tiers=[],paths=[],states=[],ids=new Set(),holds=[],efforts=[]
  const answers=['Zespół Północne Dzwony','Album Szkło. 3 utwory.','Utwór Chmury','Próba Chmury']
  const server=makeServer({book,pair,recipient,hash:Buffer.alloc(32),migration101:true,
    maxTurns:300,maxSpeechChars:0,voices:[],advancedEnabled:true,log:()=>{},
    plan:async function*({input,onUsage,provider,body}){
      holds.push(provider.quote(body))
      efforts.push(provider.adapt(body).reasoning.effort)
      assert.equal((await book.budget101()).reserved,holds.at(-1))
      tiers.push(provider.model)
      ids.add(input.task.id)
      onUsage({usd:.0001,input:30,output:4})
      if(!input.screen) {
        const goals=['calendar','music','music','calendar'].map((app,i)=>({
          id:'cel'+i,app,objective:'Odczyt '+i,dependsOn:i && linked?['cel'+(i-1)]:[]
        }))
        yield refuse?{type:'refuse'}:{type:'navigate',app:'calendar|'+JSON.stringify(goals)}
      } else {
        const s=input.screen
        const n=input.task.seq-1
        assert.equal(s.image,'')
        assert.equal(s.phase.context.length,n && linked?2:1)
        if(n && linked)assert.ok(s.phase.context[1].includes(answers[n-1]))
        const match=s.nodes.find(row=>row.text.includes(answers[n]))
        assert.ok(match)
        yield {type:'step',step:JSON.stringify({op:'done',id:wrong?'n99':match.id,
          ...(s.phase.next?{advance:s.phase.next}:{})})}
      }
    }})
  server.listen(0,'127.0.0.1')
  await once(server,'listening')
  t.after(()=>server.close())
  const pin=await book.invite(true)
  const cancel=new AbortController()
  const report=await runAdaptive102(pin,async(url,init)=>{
    const target=new URL(url)
    assert.equal(target.origin,'https://oai-voice101---mila-example.invalid')
    assert.equal(init.redirect,'error')
    const h=new Headers(init.headers)
    assert.equal(h.has('x-mila-trial-tier'),false)
    if(h.has('x-mila-state')) {
      if(firstState && !states.length)h.set('x-mila-state',firstState)
      states.push(h.get('x-mila-state'))
    }
    paths.push(target.pathname)
    const response=await fetch('http://127.0.0.1:'+server.address().port+target.pathname,{...init,headers:h})
    if(interrupt && target.pathname==='/v2/agent')cancel.abort()
    return response
  },cancel.signal)
  assert.equal(report.disconnected,true)
  assert.equal((await book.sessions()).development,null)
  assert.equal(ids.size,1)
  assert.equal(paths[0],'/v1/pair')
  assert.equal(paths.at(-1),'/v1/disconnect')
  assert.ok(paths.slice(1,-1).every(p=>p==='/v2/agent'))
  return {report,tiers,states,meter:await book.budget101(),holds,efforts}
}

for(const [reason,firstState] of [['no_progress','2.4.0.1.0.0'],['recovery','2.4.0.0.1.1']]) {
  test(`automatic ${reason} reserves the actual xhigh request before dispatch`,async t=>{
    const {report,tiers,efforts,meter}=await exercise(t,{linked:false,firstState})
    assert.equal(report.status,200)
    assert.equal(report.verified,4)
    assert.equal(tiers[1],'gpt-6.2-sol')
    assert.equal(efforts[1],'xhigh')
    assert.equal(meter.advancedCalls,1)
    assert.equal(meter.reserved,0)
    assert.equal(meter.trial,500000)
  })
}

test('existing router escalates on a dependency actually chosen by the planner',async t=>{
  const {report,tiers,states,meter,holds}=await exercise(t)
  t.diagnostic('Synthetic request upper bounds in nano-USD, no reviews: '+holds.join(', '))
  assert.equal(report.verified,4)
  assert.equal(report.ok,true)
  assert.deepEqual(tiers,['gpt-6.1-terra','gpt-6.1-terra','gpt-6.2-sol','gpt-6.1-terra','gpt-6.1-terra'])
  assert.deepEqual(states,['2.4.0.0.0.0','2.3.1.0.0.0','2.2.2.0.0.0','2.1.3.0.0.0'])
  assert.equal(meter.advancedCalls,1)
  assert.equal(meter.reserved,0)
})

test('independent goals do not invent evidence or force higher tier',async t=>{
  const {report,tiers,meter}=await exercise(t,{linked:false})
  assert.equal(report.verified,4)
  assert.equal(meter.advancedCalls,0)
  assert.ok(tiers.every(m=>m==='gpt-6.1-terra'))
})

test('unexpected step stops the synthetic task and releases DEV',async t=>{
  const {report,tiers}=await exercise(t,{wrong:true})
  assert.equal(report.ok,false)
  assert.equal(tiers.length,2)
})

test('refusal is terminal, no new task is started',async t=>{
  const {report,tiers}=await exercise(t,{refuse:true})
  assert.equal(report.ok,false)
  assert.equal(tiers.length,1)
})

test('operator cancellation stops at the current decision and still disconnects',async t=>{
  const {report,tiers}=await exercise(t,{interrupt:true})
  assert.equal(report.ok,false)
  assert.equal(tiers.length,1)
})

test('bad input does not make a request or expose the rejected value',async()=>{
  let calls=0
  const report=await runAdaptive102('incorrect-pin',()=>{calls++})
  assert.equal(calls,0)
  assert.equal(report.ok,false)
  assert.ok(!JSON.stringify(report).includes('incorrect-pin'))
})
