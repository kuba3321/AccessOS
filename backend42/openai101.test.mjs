import test from 'node:test'
import assert from 'node:assert/strict'
import {providers} from './providers.mjs'
import {prepare70} from './plan.mjs'
const pair=()=>providers({FAST_PROVIDER:'openai',FAST_MODEL:'gpt-6.1-terra',FAST_API_KEY:'synthetic',
  ADVANCED_PROVIDER:'openai',ADVANCED_MODEL:'gpt-6.2-sol',ADVANCED_API_KEY:'synthetic'})
const body={messages:[{role:'system',content:'Pomóż.'},{role:'user',content:'Dzień dobry'}]}
test('one screen decision reserves its actual Responses ceiling, including reasoning and worst-case input',()=>{
 const {fast,advanced}=pair()
 const input={text:'Odczytaj próbę.',history:[],voices:['local'],agent70:true,agent71:true,features101:true,
   task:{id:'e'.repeat(32),seq:1,tools:['app_clock']},
   screen:{app:'clock',dialog:false,ops:['wait','back','vision'],image:'',trail:[],phase:{context:['Ustal wygląd.'],next:''},
     nodes:Array.from({length:40},(_,i)=>({id:'n'+String(i+1).padStart(2,'0'),role:'Button',
       text:'Fikcyjna funkcja '+i,state:'',box:[1,2,100,210],ops:['click']}))}}
 const screen=prepare70(input)
 for(const [provider,limit] of [[fast,1088],[advanced,1344]]) {
   const encoded=provider.adapt(screen)
   assert.equal(encoded.max_output_tokens,limit)
   assert.equal(encoded.reasoning.effort,'high')
   const bytes=Buffer.byteLength(JSON.stringify(encoded))
   const bound=bytes+1024+64*(encoded.input.length+encoded.tools.length)
   assert.equal(provider.quote(screen),bound*provider.input*2.5+limit*provider.output)
   assert.ok(provider.quote(screen)+20000000<=100000000)
   const image=prepare70({...input,screen:{...input.screen,image:'/9j/2Q=='}})
   assert.ok(provider.quote(image)>=provider.quote(screen)+4096*provider.input*2.5)
 }
 const recovery=advanced.adapt({...screen,recovery101:true})
 assert.equal(recovery.reasoning.effort,'xhigh')
 assert.equal(recovery.max_output_tokens,1344)
 const plan=prepare70({...input,screen:undefined,task:{...input.task,seq:0,tools:['app_clock','control61']}})
 assert.equal(advanced.adapt(plan).max_output_tokens,5632)
})
test('Responses only, store off and actual request sized holds',()=>{
 const {fast,advanced}=pair()
 assert.equal(fast.adapt(body).store,false)
 assert.equal(advanced.adapt({...body,recovery101:true}).reasoning.effort,'xhigh')
 assert.ok(fast.quote(body)<fast.quote({...body,messages:[{role:'user',content:'x'.repeat(5000)}]}))
 assert.throws(()=>providers({FAST_PROVIDER:'openai',FAST_MODEL:'gpt-6.2-sol',FAST_API_KEY:'synthetic'}))
})
test('completed SSE only, inclusive reasoning and cache charge',async()=>{
 const p=pair().fast
 let bill
 const run=async(status)=>{
 const data={type:'response.'+status,response:{model:p.model,status,output:[{type:'reasoning'},{type:'message',role:'assistant',content:[{type:'output_text',text:'Cześć.'}]}],usage:{input_tokens:1000,output_tokens:100,total_tokens:1100,input_tokens_details:{cached_tokens:100,cache_write_tokens:100},output_tokens_details:{reasoning_tokens:80}}}}
 const fetchImpl=async()=>new Response('event: response.'+status+'\ndata: '+JSON.stringify(data)+'\n\n',{headers:{'Content-Type':'text/event-stream'}})
 const seq=[]
 for await(const part of p.chunks({fetchImpl,signal:new AbortController().signal,onUsage:q=>bill=q},body))seq.push(part)
 return seq
 }
 await assert.rejects(run('incomplete'))
 assert.equal((await run('completed'))[0].delta.content,'Cześć.')
 assert.equal(bill.usd,.00143)
 assert.equal(bill.reasoning,80)
})
