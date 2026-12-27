import {test} from 'node:test'
import assert from 'node:assert/strict'
import {PassThrough,Readable} from 'node:stream'
import {ledger,memory} from './ledger.mjs'
import {makeServer} from './server.mjs'
import {providers} from './providers.mjs'
import {assertOffered70,launch60,screenAction} from './capabilities.mjs'
import {openai101Recipient as recipient} from './runtime70.mjs'

const flags={recipient,migration101:true,owner105:true,owner106:true}
const app='x12345678_example'
const hybrid={'x-mila-image':'106','x-mila-vision':'1','x-mila-hybrid':'149'}
const blocked='2.1.0.1.0.0'
const clear='2.1.0.0.0.0'
const view={app,dialog:false,image:'/9j/2Q==',ops:['wait'],trail:[],phase:{context:[],next:''},
  nodes:[{id:'n01',role:'TextView',text:'Fikcyjny wpis',state:'',box:[1,1,100,100],ops:[]}]}
const terra='gpt-6.1-terra', sol='gpt-6.2-sol'

// Exercise authorization, routing, OpenAI encoding and settlement without a socket.
async function fixture(proposal){
  const book=ledger(memory(),{...flags,openai101:true,dayTurns:12,monthTurns:12,dayChars:1,monthChars:1,
    monthNano:1e9,taskSteps:35,taskNano:1e8,taskAdvanced:2})
  const {token}=await book.exchangeOwner105(await book.inviteOwner105(106),106)
  const pair=providers({FAST_PROVIDER:'openai',FAST_API_KEY:'synthetic',FAST_MODEL:terra,
    ADVANCED_PROVIDER:'openai',ADVANCED_API_KEY:'synthetic',ADVANCED_MODEL:sol})
  const calls=[]
  const server=makeServer({...flags,book,pair,advancedEnabled:true,hash:Buffer.alloc(32),voices:[],maxTurns:12,log(){},
    async *plan({provider,body,input,onUsage}){
      const {task,screen}=input
      const request=provider.adapt(body)
      const content=request.input.flatMap(m=>Array.isArray(m.content)?m.content:[])
      calls.push({seq:task.seq,model:request.model,sol:input.sol149===true})
      assert.equal(input.owner106,true)
      assert.equal(input.hybrid149===true,!!screen)
      assert.equal(request.store,false)
      assert.deepEqual(content.filter(p=>p.type==='input_image'),screen?
        [{type:'input_image',image_url:'data:image/jpeg;base64,'+view.image,detail:'high'}]:[])
      if(screen)assert.ok(!request.tools.some(t=>t.name==='request_review'))
      const call=!screen?{name:'use_android',args:JSON.stringify({app})}:
        task.seq===1?(proposal??{name:'wait',args:'{}'}):{name:'done',args:'{"id":"n01"}'}
      assert.ok(assertOffered70(body,call))
      onUsage({usd:.0001,input:30,output:4})
      yield screen?screenAction(call,screen,task,input):launch60(call,task,input)
    }})
  const [handler]=server.listeners('request')
  async function send(seq,state,extra={},fields={}){
    const task={id:'a'.repeat(32),seq,tools:seq?['app_'+app]:['app_'+app,'control61']}
    const body={text:proposal?'Przytrzymaj niebieskie koło.':'Odczytaj wskazania.',history:[],voices:['local'],task,screen:seq?view:undefined,...fields}
    const headers={'content-type':'application/json',authorization:'Bearer '+token,'x-mila-agent':'70',
      'x-mila-recipient':recipient,'x-mila-features-client':'101','x-mila-client':'96','x-mila-owner':'106',
      ...(seq?hybrid:{'x-mila-planning':'104','x-mila-orchestration':'71'}),
      ...(state?{'x-mila-state':state}:{}),...extra}
    const req=Object.assign(Readable.from([Buffer.from(JSON.stringify(body))]),{method:'POST',url:'/v2/agent',
      headers,headersDistinct:{authorization:[headers.authorization]},complete:true})
    const res=Object.assign(new PassThrough(),{headers:{},
      setHeader(k,v){this.headers[k.toLowerCase()]=v},
      writeHead(status){this.status=status;this.headersSent=true;return this}})
    await handler(req,res)
    return {status:res.status,headers:res.headers,body:res.read()?.toString()}
  }
  assert.equal((await send(0)).status,200)
  if(!proposal)assert.equal((await send(1,blocked)).status,200)
  return {send,calls,book}
}

test('operator174 ends the live task on a single proposal without admitting replay or a later image',async()=>{
  const ops=['tap_image','hold_image','swipe_up','swipe_down','swipe_left','swipe_right','drag_slider']
  const args={box:[200,150,310,250],value:'Niebieskie koło'}
  const {send,calls,book}=await fixture({name:'hold_image',args:JSON.stringify(args)})
  const screen={...view,ops,nodes:[]}
  assert.equal((await send(1,blocked,{}, {screen:{...screen,ops:ops.slice(0,-1)}})).status,403)
  assert.equal((await send(1,blocked,{'x-mila-gesture':'127'},{screen})).status,403)
  const reply=await send(1,blocked,{}, {screen})
  assert.equal(reply.status,200)
  assert.deepEqual(JSON.parse(JSON.parse(reply.body.split('\n')[0]).step),{op:'hold_image',...args})
  assert.notEqual((await send(1,blocked,{}, {screen})).status,200)
  assert.notEqual((await send(2,blocked)).status,200)
  assert.deepEqual(calls.map(c=>c.model),[terra,terra])
  const bill=await book.budget101()
  assert.equal(bill.images,1)
  assert.equal(bill.advancedCalls,0)
  assert.equal(bill.reserved,0)
})

for(const [state,useSol] of [
  [blocked,true],['2.1.0.0.1.1',true], // resumed with a replan
  ['2.1.0.0.0.1',false],['2.1.0.0.1.0',false],[clear,false],[undefined,false]
]){
  test('OWNER106 hybrid149 at seq 2 with state '+(state??'absent')+' dispatches once to '+(useSol?sol:terra),async()=>{
    const {send,calls,book}=await fixture()
    const result=await send(2,state)
    assert.equal(result.status,200)
    assert.equal(result.headers['x-mila-recipient'],recipient)
    for(const [key,value] of Object.entries(hybrid))assert.equal(result.headers[key],value)
    const event=JSON.parse(result.body.split('\n')[0])
    assert.deepEqual(JSON.parse(event.step),{op:'done',id:'n01'})
    assert.notEqual((await send(2,state)).status,200)
    assert.deepEqual(calls,[
      {seq:0,model:terra,sol:false},
      {seq:1,model:terra,sol:false},
      {seq:2,model:useSol?sol:terra,sol:useSol}
    ])
    const bill=await book.budget101()
    assert.equal(bill.images,2)
    assert.equal(bill.advancedCalls,useSol?1:0)
    assert.equal(bill.trial,300000)
    assert.equal(bill.reserved,0)
  })
}

test('hybrid149 refuses client-selected Sol, invalid state, wrong profile and recipient before dispatch',async()=>{
  const {send,calls,book}=await fixture()
  assert.notEqual((await send(2,clear,{},{sol149:true})).status,200)
  assert.equal((await send(2,'2.1.0.2.0.0')).status,400)
  assert.notEqual((await send(2,blocked,{'x-mila-owner':'105'})).status,200)
  assert.notEqual((await send(2,blocked,{'x-mila-recipient':'qwen-sg'})).status,200)
  assert.equal(calls.length,2)
  const bill=await book.budget101()
  assert.equal(bill.images,1)
  assert.equal(bill.advancedCalls,0)
  assert.equal(bill.reserved,0)
})
