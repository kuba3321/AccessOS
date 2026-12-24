import {setTimeout as delay} from 'node:timers/promises'
import {createHash} from 'node:crypto'
import {qwenPlan, safePlanHistory} from '../../backend42/plan.mjs'
import cases from './blind.json' with {type:'json'}

const models = ['qwen3.8-flash','qwen3.8-max']
const prices = [[0.15,0.47],[2,6]]
const voices = ['local','elara','lira','hekate']
const inputs=cases.flatMap(dialog=>dialog.map(([text],i)=>({
  text,voices,history:dialog.slice(0,i).map(([user,answer])=>({user,answer}))
})))
const hash = data=>createHash('sha256').update(JSON.stringify(data)).digest('hex')
const [mode,from='1',to='50',interval='5100'] = process.argv.slice(2)
const first=Number(from),last=Number(to),ms=Number(interval)
if(cases.length!==10||cases.some(group=>group.length!==5)||inputs.some(x=>!x.history.every(safePlanHistory))) throw Error('Invalid corpus')
if(![first,last,ms].every(Number.isSafeInteger)||first<1||last>50||last<first||ms<0||ms>60000)throw Error('Invalid range')
const corpus=hash(cases)
if(mode !== '--run'){
  console.log(JSON.stringify({corpus,models,first,last,ms,calls:2*(last-first+1),live:false}))
  process.exit(0)
}
if(!process.env.QWEN_API_KEY)throw Error('Missing credential')
let next=0
for(let id=first;id<=last;id++){
  let previous
  for(const index of id%2 ? [0,1] : [1,0]){
    const model=models[index]
    const row={corpus,id,model}
    await delay(Math.max(0,next-performance.now()))
    const started=performance.now()
    next=started+ms
    const signal=AbortSignal.timeout(18000)
    const options={
      apiKey:process.env.QWEN_API_KEY, signal,input:inputs[id-1],
      onUsage:({input,output,qwenFirstMs,qwenUsageMs})=>{
        const [i,o]=prices[index]
        Object.assign(row,{input,output,qwenFirstMs,qwenUsageMs,usd:(input*i+output*o)/1e6})
      },
      onRefusal:reason=>row.refusal=reason,
      onQwenError:stage=>row.failure=stage,
      fetchImpl:async(url,params)=>{
        const body=JSON.parse(params.body)
        row.request=hash(body)
        if(previous && previous!==row.request)throw Error('Mismatched pair')
        previous=row.request
        const res=await fetch(url,{...params,body:JSON.stringify({...body,model})})
        row.status=res.status
        return res
      }
    }
    try { row.events=await Array.fromAsync(qwenPlan(options)) }
    catch { row.failure=signal.aborted?'timeout':row.failure??'contract' }
    row.ms=Math.round(performance.now()-started)
    console.log(JSON.stringify(row))
    if([400,401,403,404,429].includes(row.status)) process.exit(2)
  }
}
