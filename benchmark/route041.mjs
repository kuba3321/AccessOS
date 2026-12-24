// Closed-loop local routing only. This is not a measurement of Android or speech.
import { readFileSync } from 'node:fs'
import { route } from '../bridge/navigation.mjs'
const cases = JSON.parse(readFileSync(new URL('./accept041.json', import.meta.url))).slice(0,8)
const times=[]
let correct=0
for(let round=0; round<13; ++round) {
  for(const [expected,question] of cases){
    const start=performance.now()
    const field=await route(question,AbortSignal.timeout(10000))
    times.push(Math.round(performance.now()-start))
    if(field===expected) correct++
  }
}
times.sort((a,b)=>a-b)
console.log(JSON.stringify({kind:'warm-local-router-repeated',n:times.length,correct,
  medianMs:(times[51]+times[52])/2,p95Ms:times[98],maxMs:times.at(-1),apiCost:0,times}))
