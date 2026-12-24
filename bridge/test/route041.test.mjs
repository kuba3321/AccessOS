import test from 'node:test'

import assert from 'node:assert/strict'

import {route} from '../navigation.mjs'

const fake = field => async (_,req) => {

  const b=JSON.parse(req.body)

  assert.ok(!b.images && b.format.properties.step.enum.includes('android'))

  return {ok:true,text:async()=>JSON.stringify({model:b.model,done:true,done_reason:'stop',response:JSON.stringify({step:field})})}

}

test('only a requested, enumerated field can cross the bridge',async()=>{

 const signal=new AbortController().signal

 assert.equal(await route('Jaki Android?',signal,fake('android')),'android')

 await assert.rejects(route('Jaki Android?',signal,fake('raw')))

 assert.equal(await route('Usuń dane',signal,fake('model')),'abort')

})


test('route rejects contradictory or stale local responses',async()=>{
 for(const bad of [{done:'false'},{error:'bad'},{tool_calls:[]},{message:{}}]){
  await assert.rejects(route('Jaki Android?',new AbortController().signal,async (...args)=>{
   const data=await (await fake('android')(...args)).text()
   return {ok:true,text:async()=>JSON.stringify({...JSON.parse(data),...bad})}
  }))
 }
 const ctrl=new AbortController()
 await assert.rejects(route('Jaki Android?',ctrl.signal,(...args)=>{ctrl.abort(); return fake('android')(...args)}))
})

test('explicit calendar cannot fall through to the Android date',async()=>{
 const signal=new AbortController().signal
 assert.equal(await route('Jaki dzień widzę w kalendarzu?',signal,fake('date')),'abort')
})
