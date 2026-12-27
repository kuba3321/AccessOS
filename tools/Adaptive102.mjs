// Offline preview by default. A paid run requires --run and a new DEV PIN via stdin.
// Synthetic views only. Never opens Android, reads files, performs a gesture or logs model text.
import { randomBytes } from 'node:crypto'
import { openai101Recipient as recipient } from '../backend42/runtime70.mjs'
import { launch60, validTask } from '../backend42/capabilities.mjs'
import { parseObject96 } from '../backend42/registry70.mjs'

const origin='https://oai-voice101---mila-example.invalid'
const request='W Kalendarzu znajdź nazwę zespołu grającego w sobotę w sali Fala. Następnie w Muzyce ustal, '+
  'który album tego zespołu ma najwięcej utworów. Na tej płycie znajdź najkrótszy utwór, po czym w Kalendarzu '+
  'sprawdź, o której odbędzie się próba tego właśnie utworu. Odczytaj kolejno nazwę zespołu, tytuł płyty, '+
  'nazwę utworu i godzinę próby. Tylko odczyt, nic nie zmieniaj.'
const labels={
  calendar:[
    'Sobota. Sala Port. Zespół Szary Las.',
    'Próba Pociąg. Piątek o 17:20.',
    'Sobota. Sala Fala. Zespół Północne Dzwony.',
    'Próba Chmury. Piątek o 16:40.',
    'Niedziela. Sala Fala. Zespół Kamienie.'
  ],
  music:[
    'Zespół Północne Dzwony. Album Papier. 2 utwory.',
    'Album Szkło. Utwór Pociąg. 3 minuty 10 sekund.',
    'Zespół Szary Las. Album Most. 5 utworów.',
    'Album Papier. Utwór Noc. 1 minuta 12 sekund.',
    'Album Szkło. Utwór Chmury. 2 minuty 42 sekundy.',
    'Zespół Północne Dzwony. Album Szkło. 3 utwory.',
    'Album Szkło. Utwór Kotwica. 2 minuty 55 sekund.',
    'Album Papier. Utwór Woda. 4 minuty 30 sekund.'
  ]
}
// Local assertions only. The model never gets the expected solution or a scripted plan.
const expected=[labels.calendar[2],labels.music[5],labels.music[4],labels.calendar[3]]
const grants=Object.keys(labels).map(app=>'app_'+app)
const check=ok=>{if(!ok)throw Error('contract')}
const common={'X-Mila-Agent':'70','X-Mila-Recipient':recipient,'Content-Type':'application/json'}
const initial=id=>({text:request,history:[],voices:['local'],task:{id,seq:0,tools:[...grants,'control61']}})
function view(app){
  return labels[app].map((text,i)=>({id:'n'+String(i+1).padStart(2,'0'),role:'TextView',
    text,state:'',box:[30,30+i*110,970,120+i*110],ops:[]}))
}
async function bounded(response) {
  let text=''
  const decoder=new TextDecoder('utf-8',{fatal:true})
  for await(const chunk of response.body) {
    text+=decoder.decode(chunk,{stream:true})
    check(text.length<=24576)
  }
  return text+decoder.decode()
}
function goalsFrom(frame,start) {
  check(frame.type==='navigate' && typeof frame.app==='string' && frame.app.length<=8256)
  const split=frame.app.indexOf('|')
  check(split>0)
  const goals=JSON.parse(frame.app.slice(split+1))
  check(Array.isArray(goals) && goals.length===expected.length)
  const validated=launch60({name:'plan_android',args:JSON.stringify({goals})},start.task,{features101:true})
  check(validated.app===frame.app)
  return goals
}

export async function runAdaptive102(pin,send=fetch,stop=new AbortController().signal) {
  const report={synthetic:true,ok:false,stage:'input',verified:0,dependencies:[],disconnected:false}
  let token
  async function post(path,headers,body){
    const cleanup=path==='/v1/disconnect'
    const timeout=AbortSignal.timeout(cleanup?12000:30000)
    const result=await send(origin+path,{
      method:'POST',redirect:'error',signal:cleanup?timeout:AbortSignal.any([stop,timeout]),
      headers:{...headers,...(token?{Authorization:'Bearer '+token}:{})},
      ...(body?{body:JSON.stringify(body)}:{})
    })
    return result
  }
  async function turn(input,progress){
    const {task,screen}=input
    check(validTask(task,screen,true))
    stop.throwIfAborted()
    const headers={...common,'X-Mila-Features-Client':'101',
      ...(screen?{'X-Mila-State':progress}:{'X-Mila-Orchestration':'71'})}
    const result=await post('/v2/agent',headers,input)
    report.status=result.status
    check(result.status===200 && result.headers.get('x-mila-agent')==='70' &&
      result.headers.get('x-mila-control')==='62' && result.headers.get('x-mila-features')==='control63' &&
      result.headers.get('x-mila-features-server')==='101' && (screen || result.headers.get('x-mila-orchestration')==='71') &&
      result.headers.get('content-type')?.split(';')[0]==='application/x-ndjson')
    const lines=(await bounded(result)).split('\n')
    check(lines.length===3 && lines[1]==='{"type":"done"}' && lines[2]==='')
    return parseObject96(lines[0])
  }
  try {
    check(typeof pin==='string' && /^\d{8}$/.test(pin))
    stop.throwIfAborted()
    report.stage='pair'
    const pair=await post('/v1/pair',{...common,'X-Mila-Identity-Client':'90','X-Mila-Client':'96'},{pin})
    report.status=pair.status
    check(pair.status===200)
    const data=parseObject96(await bounded(pair))
    check(typeof data.token==='string' && /^[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]$/.test(data.token))
    token=data.token
    check(pair.headers.get('x-mila-identity')==='90' && pair.headers.get('x-mila-access')==='dev' &&
      pair.headers.get('x-mila-recipient')===recipient)
    const start=initial(randomBytes(16).toString('hex'))
    report.stage='plan'
    const goals=goalsFrom(await turn(start),start)
    const evidence=new Map()
    for(const [index,goal] of goals.entries()){
      report.stage='read-'+(index+1)
      const next=goals[index+1]?.app??''
      const context=[goal.objective,...goal.dependsOn.map(id=>{
        check(evidence.has(id))
        return id+' — '+evidence.get(id)
      })]
      const screen={app:goal.app,dialog:false,nodes:view(goal.app),ops:['wait'],image:'',trail:[],phase:{context,next}}
      const task={id:start.task.id,seq:index+1,tools:grants}
      // Progress70 uses actual open and finished goals. No invented failure, retry or resume.
      const state=[2,goals.length-evidence.size,evidence.size,0,0,0].join('.')
      report.dependencies.push(goal.dependsOn.length)
      const decision=await turn({...start,task,screen},state)
      check(decision.type==='step')
      const step=parseObject96(decision.step)
      check(step.op==='done' && (step.advance??'')===next && Object.keys(step).length===(next?3:2))
      const item=view(goal.app).find(node=>node.id===step.id)
      check(item && item.text===expected[index])
      evidence.set(goal.id,item.text)
      report.verified=evidence.size
    }
    report.stage='complete'
    report.ok=true
    report.results=[...evidence.values()]
  } catch {
    // Deliberately omit credentials, exception messages, user text and HTTP payloads.
    report.ok=false
  } finally {
    if(token) {
      try {
        const response=await post('/v1/disconnect',{})
        report.disconnected=response.status===204
      } catch {}
      if(!report.disconnected)report.ok=false
    }
  }
  return report
}

if(import.meta.main) {
  const args=process.argv.slice(2)
  if(!args.length) {
    console.log(JSON.stringify({synthetic:true,offline:true,request,origin,profile:'DEV',tasks:1,
      maxRequests:5,maxModelCalls:7,maxUsd:0.4,proof:'Sprawdź model i powód wyboru w zbiorczych metrykach serwera.'}))
  } else if(args.length===1 && args[0]==='--run' && !process.stdin.isTTY) {
    const cancel=new AbortController()
    process.on('SIGINT',()=>cancel.abort())
    process.on('SIGTERM',()=>cancel.abort())
    try {
      let value=''
      for await(const chunk of process.stdin) {
        value+=chunk.toString('utf8')
        check(value.length<=16)
      }
      const result=await runAdaptive102(value.trim(),fetch,AbortSignal.any([cancel.signal,AbortSignal.timeout(120000)]))
      console.log(JSON.stringify(result))
      if(!result.ok)process.exitCode=1
    } catch { console.error('Nie uruchomiono próby. Sprawdź wejście.');process.exitCode=1 }
  } else {
    console.error('Próba wymaga --run i świeżego kodu DEV w potoku stdin.')
    process.exitCode=1
  }
}
