// Paid QA only via the Windows credential launcher. No production endpoint, device or private input.
import { once } from 'node:events'
import { randomBytes, createHash } from 'node:crypto'
import { mkdirSync, appendFileSync, writeFileSync, rmSync } from 'node:fs'
import { isDeepStrictEqual } from 'node:util'
import { makeServer } from '../backend42/server.mjs'
import { qwenPlan } from '../backend42/plan.mjs'
import tasks from './tasks045.json' with { type: 'json' }

const [name, flag] = process.argv.slice(2)
const counts = {natural:12, challenge:12, device:6, revised:10, final:10, regression:4, repeat:6}
const cases = tasks[name]
if (!Object.hasOwn(counts,name) || cases?.length !== counts[name]) throw Error('Unknown batch')
const dry = name === 'device' && flag === '--rehearse'
if (!dry && flag !== '--approved') {
  console.log('Offline. Maximum requests: ' + cases.length)
  process.exit(0)
}
if (!dry) throw Error('Paid 045 series completed. No further calls authorized.')
if (!dry && (process.env.QWEN_SCOPE !== 'international' || !process.env.QWEN_API_KEY)) throw Error('Missing configuration')
const device = name === 'device' || name === 'repeat'
const dir = new URL('../.local/probe045-' + (dry ? 'rehearsal' : name) + '.started/', import.meta.url)
mkdirSync(dir,{recursive:dry})
const token = randomBytes(32).toString('base64url')
const hash = createHash('sha256').update(token).digest()
let at = 0, events = [], history = [], thread, started = false, finish
const finished = new Promise(resolve => {finish = resolve})
function expected() {
  const [topic,text] = cases[at]
  if (thread !== topic) { history = []; thread = topic }
  return {text,history,voices:['local']}
}
async function* fixed(options) {
  // Do not forward even correctly authenticated arbitrary questions. Only a fixed corpus
  // and a reconstruction of preceding QA replies from this process are permitted.
  if (at >= cases.length || started || !isDeepStrictEqual(options.input,expected())) throw Error('Unapproved')
  started = true
  if (dry) {
    const want = cases[at][2]
    const event = want === 'refuse' ? {type:'refuse'} : {type:'plan',steps:want}
    events.push(event)
    yield event
    return
  }
  for await (const event of qwenPlan({...options,input: expected(), fetchImpl: async (url, opts) => {
    const response = await fetch(url,opts)
    if (response.ok) {
      // Classify-only diagnostic on approved synthetic QA. Never store headers or raw model output.
      const idx = at + 1
      response.clone().text().then(stream => {
        const chunks = stream.split('\n').filter(l=>l.startsWith('data: {')).map(l=>JSON.parse(l.slice(6)))
        const replies = chunks.map(c=>c.choices[0]?.delta?.content ?? '').join('')
        const classification = replies.includes('[plan:') ? 'copied_marker' : replies ? 'free_text' : 'no_text'
        appendFileSync(new URL('kind.jsonl',dir), JSON.stringify({idx,classification}) + '\n')
      }).catch(()=>{})
    }
    return response
  }})) {
    events.push(event)
    yield event
  }
}
function record(stats) {
  if (!started) return finish(false)
  const [topic,text,want] = cases[at]
  const first = events[0]
  const got = first?.steps ?? first?.type ?? 'error'
  const answer = got === 'say' ? events.map(x => x.text).join(' ') :
    first?.type === 'plan' ? '[plan:' + got + ']' : null
  const ok = stats.outcome === 'ok' && (dry || Number.isFinite(stats.usd))
  if (ok && answer) history = [...history,{user:text,answer}].slice(-6)
  const row = {simulation:dry,n:++at,topic,text,want,got,events,...stats}
  appendFileSync(new URL('results.jsonl',dir), JSON.stringify(row) + '\n')
  console.log([at,stats.outcome,got,stats.refusal ?? '-',stats.elapsedMs,stats.usd].join(' '))
  events = []
  started = false
  if (at === cases.length || !ok) finish(ok)
}
const server = makeServer({hash,apiKey:process.env.QWEN_API_KEY, maxTurns:cases.length, maxSpeechChars:0,
  voices:[],plan:fixed,turn:async function*(){throw Error('disabled')},log:record})
delete process.env.QWEN_API_KEY
const ready = new URL('qa.json',dir)
try {
  server.listen(device ? 18795 : 0,'127.0.0.1')
  await once(server,'listening')
  if (device) {
    // Temporary, random loopback access only. Not a provider or deployment credential.
    writeFileSync(ready,JSON.stringify({token,texts:cases.map(x=>x[1])}),{flag:'wx'})
    const timer=setTimeout(()=>finish(false),150000)
    try { if (!(await finished)) process.exitCode = 1 } finally {clearTimeout(timer)}
  } else {
    for(let i=0;i<cases.length;i++) {
      const result = await fetch('http://127.0.0.1:' + server.address().port + '/v2/turn',{
        method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},
        body:JSON.stringify(expected()),redirect:'error',signal:AbortSignal.timeout(25000)
      })
      const stream = await result.text()
      if (result.status === 502) throw Error("Provider response failed")
      if (result.status !== 200 || !stream.endsWith('{"type":"done"}\n') || at !== i+1) {
        console.log('Transport stopped ' + result.status)
        process.exitCode=1
        break
      }
    }
  }
} finally {
  rmSync(ready,{force:true})
  server.close()
  server.closeIdleConnections()
}
