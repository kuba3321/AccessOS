import {capture,instruction} from './explore.mjs'
import {strictJson} from './json.mjs'

const endpoint = 'https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1/chat/completions'
const model = 'qwen3.8-omni-flash'
export function createCloudPlanner(key) {
  let total=0, calls=0, disabled=false
  return async (request,signal)=>{
    if (disabled || calls>=60 || total>=0.05) return 'abort'
    const image=capture()
    signal.throwIfAborted()
    const content=[{type:'image_url',image_url:{url:'data:image/png;base64,'+image}},
      {type:'text',text:instruction(request)+'\nReturn a JSON object with fields answer (string) and id (one listed nNN or abort).'}]
    const start=Date.now()
    const call=++calls
    try {
      const r=await fetch(endpoint,{method:'POST',signal,redirect:'error',
        headers:{Authorization:'Bearer '+key,'Content-Type':'application/json'},
        body:JSON.stringify({model,temperature:0,enable_thinking:false,max_tokens:170,
          response_format:{type:'json_object'},messages:[{role:'user',content}]})})
      const data=await r.json()
      if (!r.ok) {
        const code=String(data.error?.code||'unknown')
        console.log(JSON.stringify({call,status:r.status,code:/^[a-zA-Z0-9._-]{1,60}$/.test(code)?code:'unknown'}))
        disabled=true
        return 'abort'
      }
      const {prompt_tokens:input,completion_tokens:output}=data.usage
      if (![input,output].every(x=>Number.isSafeInteger(x)&&x>=0)) throw Error()
      total+=(input*0.15+output*0.47)/1e6
      console.log(JSON.stringify({call,model:data.model,input,output,total,apiMs:Date.now()-start}))
      if (!data.model?.startsWith(model) || data.choices[0].finish_reason!=='stop') return 'abort'
      const out=strictJson(data.choices[0].message.content)
      const item=request.frame.nodes.find(n=>n.id===out.id)
      if (!item || typeof out.answer!=='string') return 'abort'
      if (!item.clickable) return out.answer.trim()?'done '+item.id:'abort'
      return 'click '+item.id
    } catch (e) {
      disabled=true
      console.log(JSON.stringify({call,error:e.name,code:e.cause?.code||'unknown'}))
      return 'abort'
    }
  }
}
