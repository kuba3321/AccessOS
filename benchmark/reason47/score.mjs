import {readFileSync} from 'node:fs'
import {createHash} from 'node:crypto'
import cases from './blind.json' with {type:'json'}

// Evaluate the whole run, keeping failures and missing turns in the denominator.
// No substring credit. Give paraphrases and open questions to a human reviewer.
const models=['qwen3.8-flash','qwen3.8-max']
const corpus=createHash('sha256').update(JSON.stringify(cases)).digest('hex')
const file=process.argv[2]??0
const records=readFileSync(file,'utf8').replace(/^\uFEFF/,'').trim().split(/\r?\n/).filter(Boolean).map(line=>JSON.parse(line))
const pairs=new Map(), byKey=new Map()
for(const row of records){
  const key=row.model+'#'+row.id
  if(!models.includes(row.model)||!Number.isInteger(row.id)||row.id<1||row.id>50||byKey.has(key)||
     row.corpus!==corpus||!row.request||pairs.has(row.id)&&pairs.get(row.id)!==row.request)
    throw Error('Invalid, duplicate or unpaired request '+key)
  pairs.set(row.id,row.request)
  byKey.set(key,row)
}

function median(data){
  if(!data.length)return null
  data.sort((a,b)=>a-b)
  return (data[Math.floor((data.length-1)/2)]+data[Math.floor(data.length/2)])/2
}
for(const model of models){
  const totals={model,complete:0,correctExact:0,missing:[],failed:[],review:[],input:0,output:0,unbilled:[],usd:0}
  const elapsed=[]
  for(const [i,[,reference,goal]] of cases.flat().entries()){
    const id=i+1,row=byKey.get(model+'#'+id)
    if(!row){totals.missing.push(id);continue}
    if(Number.isFinite(row.usd)){
      totals.usd+=row.usd
      totals.input+=row.input
      totals.output+=row.output
    }else totals.unbilled.push(id)
    if(row.failure||row.status!==200||!row.events?.length){totals.failed.push(id);continue}
    totals.complete++
    elapsed.push(row.ms)
    const actual=row.events.map(e=>{
      switch(e.type){
        case 'say': return e.text
        case 'plan': return '[plan:'+e.steps+']'
        case 'voice': return 'voice:'+e.id
        default:return e.type
      }
    }).join(' ')
    const expected=goal.startsWith('voice:')||['end','refuse'].includes(goal)?goal:reference
    if(expected===actual || goal==='unsupported'&&actual==='refuse')totals.correctExact++
    else totals.review.push({id,expected,actual,reason:row.refusal})
  }
  totals.usd=Number(totals.usd.toFixed(8))
  totals.medianMs=median(elapsed)
  console.log(JSON.stringify(totals))
}
