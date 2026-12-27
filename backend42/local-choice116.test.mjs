import {test} from 'node:test'
import assert from 'node:assert/strict'
import {PassThrough,Readable} from 'node:stream'
import {ledger,memory} from './ledger.mjs'
import {makeServer} from './server.mjs'
import {providers} from './providers.mjs'
import {assertOffered70,launch60,screenAction} from './capabilities.mjs'
import {openai101Recipient as recipient} from './runtime70.mjs'

const app='x12345678_example'
const view={app,dialog:false,image:'',ops:['read_local','vision'],nodes:[],trail:[],phase:{context:[],next:''}}
const local={'x-mila-local-read':'106'}
const image={'x-mila-image':'106'}
const jpeg={...view,image:'/9j/2Q==',ops:[]}
const flags={recipient,migration101:true,owner105:true,owner106:true}

// Invoke the request handler on streams without binding a socket. Only the
// provider's decision is synthetic. Inspect the actual encoded tool offer.
async function fixture(owner,choice){
  const book=ledger(memory(),{...flags,openai101:true,dayTurns:12,monthTurns:12,dayChars:1,monthChars:1,
    monthNano:1e9,taskSteps:35,taskNano:1e8})
  const {token}=owner?await book.exchangeOwner105(await book.inviteOwner105(106),106):
    await book.exchangeProfile(await book.invite(true),true,false,true,false,true)
  const calls=[]
  const pair=providers({FAST_PROVIDER:'openai',FAST_API_KEY:'synthetic',FAST_MODEL:'gpt-6.1-terra'})
  const server=makeServer({...flags,book,pair,hash:Buffer.alloc(32),voices:[],maxTurns:12,log(){},
    async *plan({provider,body,input,onUsage}){
      calls.push(provider.adapt(body))
      const {task,screen}=input
      const call=screen?{name:screen.image?'abort':choice,args:'{}'}:{name:'use_android',args:JSON.stringify({app})}
      assert.ok(assertOffered70(body,call))
      onUsage({usd:.0001,input:30,output:4})
      yield screen?screenAction(call,screen,task,input):launch60(call,task,input)
    }})
  const [handler]=server.listeners('request')
  async function send(seq,screen,extra){
    const task={id:'a'.repeat(32),seq,tools:seq?['app_'+app]:['app_'+app,'control61']}
    const body={text:'Opisz planszę.',task,history:[],voices:['local'],screen}
    const headers={'content-type':'application/json',authorization:'Bearer '+token,'x-mila-agent':'70',
      'x-mila-recipient':recipient,'x-mila-features-client':'101',
      ...(owner||!seq||extra?.['x-mila-local-read']?{'x-mila-client':'96'}:{}),
      ...(owner?{'x-mila-owner':'106'}:{}),...(screen?{'x-mila-state':'2.1.0.0.0.0'}:{}),...extra}
    const req=Object.assign(Readable.from([Buffer.from(JSON.stringify(body))]),{method:'POST',url:'/v2/agent',
      headers,headersDistinct:{authorization:[headers.authorization]},complete:true})
    const res=Object.assign(new PassThrough(),{headers:{},
      setHeader(k,v){this.headers[k.toLowerCase()]=v},
      writeHead(status){this.status=status;this.headersSent=true;return this}})
    await handler(req,res)
    return {status:res.status,headers:res.headers,events:res.read()?.toString().trim().split('\n').map(s=>JSON.parse(s))}
  }
  assert.equal((await send(0,undefined,{'x-mila-planning':'104','x-mila-orchestration':'71'})).status,200)
  return {send,calls,book}
}

for(const choice of ['read_local','vision']){
  test('DEV can choose '+choice+' before a frame is disclosed',async()=>{
    const {send,calls,book}=await fixture(false,choice)
    assert.equal((await send(1,view,{})).status,403)
    assert.equal((await send(1,view,{...local,'x-mila-vision':'1'})).status,403)
    assert.notEqual((await send(1,{...view,image:jpeg.image},local)).status,200)
    const result=await send(1,view,local)
    assert.equal(result.status,200)
    assert.equal(result.headers['x-mila-local-read'],'106')
    assert.equal(result.headers['x-mila-image'],undefined)
    assert.deepEqual(result.events,[{type:'step',step:JSON.stringify({op:choice})},{type:'done'}])
    assert.equal(calls.length,2)
    assert.deepEqual(calls[1].tools.map(t=>t.name).sort(),['abort','read_local','vision'])
    assert.ok(calls[1].input.every(m=>typeof m.content==='string'))
    assert.equal((await book.budget101()).images,0)
    const next=await send(2,jpeg,{})
    assert.equal(next.status,choice==='vision'?200:429)
    assert.equal((await book.budget101()).images,choice==='vision'?1:0)
  })

  test('OWNER106 requires its separate '+choice+' offer',async()=>{
    const {send,calls}=await fixture(true,choice)
    for(const headers of [local,image,{...local,...image}])
      assert.equal((await send(1,view,headers)).status,403)
    const result=await send(1,{...view,ops:[choice]},choice==='vision'?image:local)
    assert.equal(result.status,200)
    assert.equal(calls.length,2)
    assert.deepEqual(calls[1].tools.map(t=>t.name).sort(),['abort',choice])
  })
}
