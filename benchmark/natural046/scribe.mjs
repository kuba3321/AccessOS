// One synthetic corpus. Run only inside a single-use Cloud Run job. No payload logging.
import { readFileSync } from 'node:fs'
import { setTimeout as sleep } from 'node:timers/promises'
const corpus=JSON.parse(readFileSync('reference.json','utf8'))
const words=s=>s.toLowerCase().match(/[\p{L}\p{N}]+/gu)??[]
function distance(a,b){
 let prev=Array.from({length:b.length+1},(_,i)=>i)
 for(const x of a){
  const next=[prev[0]+1]
  b.forEach((y,i)=>next.push(Math.min(next[i]+1,prev[i+1]+1,prev[i]+(x!==y))))
  prev=next
 }
 return prev[b.length]
}
const sock=new WebSocket('wss://api.elevenlabs.io/v1/speech-to-text/realtime?model_id=scribe_v2_realtime&language_code=pl&audio_format=pcm_16000&commit_strategy=manual',
 {headers:{'xi-api-key':process.env.ELEVENLABS_API_KEY}})
let result, started, first, commit, count=0
function finish(reason) {
 console.log(JSON.stringify({reason,count}))
 process.exit(0)
}
sock.onerror=()=>finish('connection')
sock.onclose=()=>finish('closed')
sock.onmessage=({data})=>{
 const msg=JSON.parse(data), type=msg.message_type
 if(type==='session_started')return result?.()
 if(type==='partial_transcript'&&msg.text)first??=Date.now()-started
 if(type==='committed_transcript')return result?.(msg.text)
 if(type.endsWith('error')||type.includes('quota')||type.includes('limit'))finish(/^[a-z_]{1,48}$/.test(type)?type:'error')
}
await new Promise(resolve=>{result=resolve;setTimeout(()=>{if(!started)finish('start')},9000)})
for(const [id,reference] of Object.entries(corpus)){
 const audio=readFileSync(id+'.raw')
 first=null
 started=Date.now()
 for(let n=0;n<audio.length;n+=3200){
  await sleep(Math.max(0,started+(n/32)-Date.now()))
  const last=n+3200>=audio.length
  if(last)commit=Date.now()
  sock.send(JSON.stringify({message_type:'input_audio_chunk',audio_base_64:audio.subarray(n,n+3200).toString('base64'),sample_rate:16000,commit:last}))
 }
 let timer
 const answer=await new Promise(resolve=>{result=resolve;timer=setTimeout(()=>finish('timeout'),6000)})
 clearTimeout(timer)
 const a=words(reference), b=words(answer??'')
 console.log(JSON.stringify({id,words:a.length,errors:distance(a,b),first,finalMs:Date.now()-commit}))
 count++
}
finish('complete')