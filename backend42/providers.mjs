// Trusted deployment configuration only. No origin, secrets or rates from the handset.
const singapore='https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1/chat/completions'
function integer(v,min,max){
  const n=Number(v)
  if(!Number.isSafeInteger(n)||n<min||n>max)throw Error('invalid provider limit')
  return n
}
export function providers(env){
  function read(prefix){
    const val=name=>env[prefix+'_'+name]
    const normal=prefix==='FAST'&&(val('PROVIDER')??'qwen')==='qwen'&&(!val('MODEL')||val('MODEL')==='qwen3.8-flash')&&(!val('ENDPOINT')||val('ENDPOINT')===singapore)
    const endpoint=val('ENDPOINT')??(normal?singapore:'')
    const kind=val('PROVIDER')??'qwen'
    const model=val('MODEL')??(normal?'qwen3.8-flash':'')
    const key=val('API_KEY')??(normal?env.QWEN_API_KEY:null)
    const url=new URL(endpoint)
    if(!['compatible','qwen'].includes(kind)||typeof key!=='string'||!key.trim()||key.length>512||/[^!-~]/.test(key)||!/^[a-zA-Z0-9._/-]{1,100}$/.test(model)||
      url.protocol!=='https:'||url.port||url.search||url.hash||url.username||url.password||
      (!normal&&url.origin!==val('APPROVED_ORIGIN'))|| !url.pathname.endsWith('/chat/completions'))throw Error('provider configuration')
    const input=integer(val('INPUT_NANO')??(normal?150:null),1,1000000)
    const output=integer(val('OUTPUT_NANO')??(normal?470:null),1,1000000)
    const max=integer(val('MAX_OUTPUT')??384,96,384)
    const temp=integer(val('TEMPERATURE_PERCENT')??20,0,100)
    return Object.freeze({kind,model,endpoint,key,input,output,max,temp,
      reserve:32768*input+394*output,
      adapt(body){
        const next={...body,model,temperature:body.temperature===0?0:temp/100,
          max_completion_tokens:Math.min(body.max_completion_tokens??max,max)}
        if(kind==='compatible')delete next.enable_thinking
        return next
      }})
  }
  return {fast:read('FAST'),advanced:env.ADVANCED_MODEL?read('ADVANCED'):null}
}
// Escalation affects only a new observation after verified steps, never retries a side effect.
export function choose(pair,input){
  if(!pair)return undefined
  return pair.advanced && input.screen && !input.screen.interrupt && input.task.seq>=4 ? pair.advanced : pair.fast
}
