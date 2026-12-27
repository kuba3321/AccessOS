// Responses API, standard processing. No provider-side conversations, external
// tools or paid hosted storage. Bill in nano-USD, including cache writes.
export const endpoint101='https://api.openai.com/v1/responses'
const check=x=>{if(!x)throw Error('Responses contract')}
const integer=(n,max)=>Number.isSafeInteger(n)&&n>=0&&n<=max
export function openaiConfig(prefix,get){
 const sol=prefix==='ADVANCED'
 const model=sol?'gpt-6.2-sol':'gpt-6.1-terra'
 check(get('MODEL')===model && (!get('ENDPOINT') || get('ENDPOINT')===endpoint101))
 const input=sol?2000:1000, output=input*5
 return {kind:'openai',model,endpoint:endpoint101,input,output,sol,max:4096,temp:0,
   maxBilled:8192,context:73728,maxInput:65536,reserve:65536*input*2.5+8192*output,
   capabilities:Object.freeze({tools:true,vision:true,streaming:true,structured:true})}
}
function message(m){
 if(m.responseTo)return {type:'function_call_output',call_id:m.responseTo,output:m.content}
 if(m.call)return {type:'function_call',call_id:m.call.id,name:m.call.name,arguments:m.call.arguments}
 if(m.jpeg)return {role:'user',content:[{type:'input_text',text:m.content},
  {type:'input_image',image_url:'data:image/jpeg;base64,'+m.jpeg,detail:'high'}]}
 return {role:m.role,content:m.content}
}
export const responses101={
 auth:'bearer',
 encode({model,messages,tools,toolChoice,schema,maxOutput},body){
   const sol=model==='gpt-6.2-sol'
   const effort=sol?(body.recovery101?'xhigh':'high'):body.simple101?'medium':'high'
   // Responses enforces a single total (reasoning included). Bound the actual
   // one-step request, never just its quote. Keep full space for long plans.
   const step=tools.length && toolChoice==='required' && !schema && maxOutput<=320
   const visible=step?maxOutput:body.simple101?512:schema?2048:tools.length?1536:4096
   const reasoning=step?(sol?1024:768):(sol?4096:2048)
   return {model,input:messages.map(message),store:false,stream:true,service_tier:'default',
     reasoning:{effort},max_output_tokens:visible+reasoning,
     ...(tools.length?{tools:tools.map(({name,description,parameters})=>({
       type:'function',name,description,parameters,strict:false
     })),tool_choice:toolChoice,parallel_tool_calls:false}:{}),
     ...(schema?{text:{format:{type:'json_schema',...schema}}}:{})}
 },
 quote(encoded,p){
   const raw=JSON.stringify(encoded, (k,v)=>k==='image_url'?'':v)
   // Upper bound uses UTF-8 bytes, per-item framing and a separate image
   // allowance. Assume most expensive cache writes even without a hit.
   const input=Buffer.byteLength(raw)+1024+64*(encoded.input.length+(encoded.tools?.length??0))+
     (encoded.input.some(m=>Array.isArray(m.content))?4096:0)
   check(input<=p.maxInput && encoded.max_output_tokens<=p.maxBilled)
   return input*p.input*2.5+encoded.max_output_tokens*p.output
 },
 cost(usage,p){
   const {input_tokens:input,output_tokens:output,total_tokens:total,input_tokens_details:i,output_tokens_details:o}=usage
   const cached=i?.cached_tokens??0, written=i?.cache_write_tokens??0, reasoning=o?.reasoning_tokens??0
   check(integer(input,p.maxInput)&&input>0&&integer(output,p.maxBilled)&&output>0&&total===input+output&&
     integer(cached,input)&&integer(written,input-cached)&&integer(reasoning,output))
   const duration=i?.cache_write_tokens_details
   const longer=duration?.['12h']??0
   check(integer(longer,written))
   const usd=((input-cached-written)*p.input+cached*p.input/20+
     (written-longer)*p.input*1.25+longer*p.input*2.5+output*p.output)/1e9
   return {input,output,cached,written,reasoning,usd}
 },
 decode(event,validate,p){
   validate('frame',typeof event.type==='string' && event.type.startsWith('response.') &&
     !['response.incomplete','response.failed','response.refusal.delta','response.refusal.done'].includes(event.type))
   if(event.type!=='response.completed')return null
   const r=event.response
   validate('finish',r?.status==='completed' && !r.error && !r.incomplete_details &&
     (r.model===p.model || r.model?.startsWith(p.model+'-')) && Array.isArray(r.output))
   // A partial stream, a mixed text/tool answer or a second call cannot
   // authorize an operation. Check the final typed output exactly once.
   const actions=r.output.filter(item=>item.type!=='reasoning')
   validate('finish',actions.length===1)
   const [a]=actions
   if(a.type==='function_call'){
     validate('delta',typeof a.call_id==='string'&&typeof a.name==='string'&&typeof a.arguments==='string')
     return {call:{id:a.call_id,name:a.name,arguments:a.arguments},finish:'tool',usage:r.usage}
   }
   validate('delta',a.type==='message' && a.role==='assistant' && Array.isArray(a.content) &&
      a.content.every(c=>c.type==='output_text'&&typeof c.text==='string'))
   return {text:a.content.map(c=>c.text).join(''),finish:'text',usage:r.usage}
 }
}
