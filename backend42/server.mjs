import { validTask, next60 } from './capabilities.mjs'
import { providers,choose } from './providers.mjs'
import { attachAsr } from './asr.mjs'
import { ledger, storage } from './ledger.mjs'
import { createHash, timingSafeEqual } from 'node:crypto'
import { once } from 'node:events'
import { createServer } from 'node:http'
import { elevenVoices, speechText, voiceNames } from './eleven.mjs'
import { qwen, safeHistory } from './qwen.mjs'
import { qwenPlan, safePlanHistory } from './plan.mjs'

const ids = ['local', ...voiceNames]
const sha256 = s => createHash('sha256').update(s).digest()
const allowed = (value, limit) => typeof value === 'string' && value.trim() !== '' &&
  value.length <= limit && value.isWellFormed() && !/[\p{Cc}\p{Cf}]/u.test(value)
const shape = (obj, keys) => obj && typeof obj === 'object' && !Array.isArray(obj) &&
  Object.keys(obj).length === keys.length && keys.every(k => Object.hasOwn(obj,k))

export function settings(env) {
  const digest = env.DEVICE_TOKEN_SHA256
  if (!/^[a-f0-9]{64}$/.test(digest) || digest === sha256('A'.repeat(43)).toString('hex')) {
    throw Error('Invalid configuration')
  }
  const hash = Buffer.from(digest, 'hex')
  if (env.MAX_TURNS === '0') {
    if (Object.hasOwn(env, 'FAST_API_KEY') || Object.hasOwn(env, 'ADVANCED_API_KEY') || Object.hasOwn(env, 'QWEN_API_KEY') || Object.hasOwn(env, 'ELEVENLABS_API_KEY') ||
        (env.MAX_SPEECH_CHARS !== undefined && env.MAX_SPEECH_CHARS !== '0')) throw Error('Invalid configuration')
    return { maxTurns: 0, maxSpeechChars: 0, hash, voices: [] }
  }
  const maxTurns = Number(env.MAX_TURNS)
  const maxSpeechChars = Number(env.MAX_SPEECH_CHARS)
  if (((env.FAST_PROVIDER??'qwen')==='qwen' && env.QWEN_SCOPE !== 'international') ||
      !Number.isSafeInteger(maxTurns) || maxTurns < 1 ||
      !Number.isSafeInteger(maxSpeechChars) || maxSpeechChars < 0) throw Error('Invalid configuration')
  if(env.K_SERVICE && !env.USAGE_BUCKET)throw Error('Missing accounting')
  const pair=providers(env)
  const book=env.USAGE_BUCKET && ledger(storage(env.USAGE_BUCKET),{
    dayAudio:Number(env.DAY_AUDIO_SECONDS),monthAudio:Number(env.MONTH_AUDIO_SECONDS),
    dayTurns:maxTurns, dayChars:maxSpeechChars,
    taskMs:Number(env.TASK_MS??150000), taskSteps:Number(env.TASK_STEPS??8), taskNano:Number(env.TASK_NANO??40000000),
    monthNano:Number(env.MODEL_MONTH_NANO??600000000),voiceNano:Number(env.VOICE_MONTH_NANO??460003200),
    monthTurns:Number(env.MONTH_TURNS),monthChars:Number(env.MONTH_CHARS)
  })
  return { pair, ...(book ? {book} : {}), ...(book && env.DAY_AUDIO_SECONDS && env.ELEVENLABS_API_KEY ? {scribeKey:env.ELEVENLABS_API_KEY} : {}), maxTurns, maxSpeechChars, hash, apiKey: pair.fast.key,
    voices: maxSpeechChars ? elevenVoices(env) : [] }
}

function authenticated(req, hash) {
  const raw = req.headersDistinct.authorization
  if (raw?.length !== 1 || !/^Bearer [\w-]{43}$/.test(raw[0])) return false
  const token = raw[0].slice(7)
  return Buffer.from(token, 'base64url').toString('base64url') === token && timingSafeEqual(hash, sha256(token))
}

function valid(input, route, available) {
  if (route === 'speech') return shape(input, ['text','voice']) && allowed(input.text,450) &&
    input.voice !== 'local' && available.includes(input.voice)
  const validEntry = route === 'plan' ? safePlanHistory : safeHistory
  const resume = route === 'plan' && input?.canResume === true
  const daily = route === 'plan' && input?.daily === true
  const task=route==='plan'&&input?.task
  if(task&&(!validTask(task,input.screen)||daily||input.screen&&(resume||input.history?.length!==0)))return false
  return shape(input, ['text','history','voices',...(task?['task']:[]),...(task&&input.screen?['screen']:[]),...(resume?['canResume']:[]),...(daily?['daily']:[])]) && allowed(input.text,500) &&
    Array.isArray(input.history) && input.history.length <= 6 &&
    input.history.every(h => shape(h, ['user','answer']) && allowed(h.user,500) && allowed(h.answer,900) && validEntry(h)) &&
    Array.isArray(input.voices) && input.voices.length <= ids.length &&
    input.voices.every(v => ids.includes(v)) && new Set(input.voices).size === input.voices.length &&
    input.voices.some(v => available.includes(v))
}

class InvalidInput extends Error {
  constructor(status) { super(); this.status = status }
}

async function parseBody(req) {
  if (!/^application\/json(?:\s*;\s*charset=utf-8)?$/i.test(req.headers['content-type']) ||
      req.headers['content-encoding']) throw new InvalidInput(400)
  const chunks = []
  let length = 0
  for await (const chunk of req.iterator({ destroyOnReturn: false })) {
    length += chunk.length
    if (length > (req.headers['x-mila-vision']==='1' ? 410000 : 65536)) throw new InvalidInput(413)
    chunks.push(chunk)
  }
  try {
    return JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(Buffer.concat(chunks)))
  } catch { throw new InvalidInput(400) }
}

// Time from request arrival to first response packet for successfully completed streams.
export function statistics() {
  const window = { turn: [], plan: [], speech: [] }
  return (route, outcome, ms) => {
    const samples = window[route]
    if (outcome === 'ok' && Number.isFinite(ms)) {
      samples.push(ms)
      if (samples.length > 512) samples.shift()
    }
    const result = { samples: samples.length }
    if (samples.length >= 100) {
      result.p95Ms = samples.toSorted((a, b) => a - b)[Math.ceil(samples.length * 0.95) - 1]
    }
    return result
  }
}

// One device per deployment. These allowances are process-local, not a durable spending cap.
function limits(maxTurns, maxSpeechChars) {
  const active = new Set()
  const recent = { turn: [], speech: [] }
  return {
    take(route, chars, slot=route) {
      const now = performance.now()
      const starts = recent[route]
      while (starts.length && starts[0] <= now - 60_000) starts.shift()
      if (active.has(slot) || starts.length >= (route === 'turn' ? 12 : 48)) return false
      if (route === 'turn') {
        if (maxTurns < 1) return false
        maxTurns--
      } else {
        if (maxSpeechChars < chars) return false
        maxSpeechChars -= chars
      }
      active.add(slot)
      starts.push(now)
      return true
    },
    release(route) { active.delete(route) }
  }
}

async function sendTurn(turn, options, send) {
  let count = 0, selection = null
  for await (const event of turn(options)) {
    if (selection || ++count > 4) throw Error()
    if (event.type === 'say') await send(JSON.stringify(event) + '\n')
    else if (count === 1) selection = event
    else throw Error()
  }
  if (!count) throw Error()
  if (selection) await send(JSON.stringify(selection) + '\n')
  await send('{"type":"done"}\n')
  return selection
}

async function sendSpeech(speech, options, send) {
  const source = await speech(options)
  let size = 0
  for await (const chunk of source) {
    if (!(chunk instanceof Uint8Array)) throw Error()
    size += chunk.length
    if (size > 60 * 24000 * 2) throw Error()
    if (chunk.length) await send(chunk)
  }
  if (!size || size % 2 !== 0) throw Error()
}

async function eleven(options) {
  return (await import('./eleven.mjs')).eleven(options)
}

export function makeServer({ hash, apiKey, pair, book, scribeKey, maxTurns, maxSpeechChars, voices, turn = qwen, plan = qwenPlan, speech = eleven,
  turnMs = 20_000, speechMs = 30_000, log = entry => console.log(JSON.stringify(entry)) }) {
  const checkOnly = maxTurns === 0
  const available = ['local', ...voices.filter(v => !checkOnly && maxSpeechChars && v !== 'local' && ids.includes(v))]
  const slots = book ? limits(Infinity, Infinity) : limits(maxTurns, maxSpeechChars)
  const attempts = []
  let firstRequest=true
  const record = statistics()
  const server=createServer({ headersTimeout: 8000, requestTimeout: 10_000 }, async (req, res) => {
    const start = performance.now()
    res.setHeader('Cache-Control', 'no-store')
    res.setHeader('X-Content-Type-Options', 'nosniff')
    function fail(status) {
      if (res.destroyed || res.writableEnded) return
      if (res.headersSent) return res.destroy()
      res.writeHead(status, { 'Content-Length': '0', Connection: 'close' })
      res.end()
    }
    const cold=firstRequest
    firstRequest=false
    if(book && cold)log({event:'instance_start',uptimeMs:Math.round(process.uptime()*1000)})
    let device=authenticated(req,hash)?'owner':false
    if(book && !checkOnly){
      const respond=value=>{
        res.writeHead(200,{'Content-Type':'application/json'})
        res.end(JSON.stringify(value))
      }
      try {
        const pair=req.method==='POST' && req.url==='/v1/pair'
        if(!device){
          const raw=req.headersDistinct.authorization
          if(!pair && (raw?.length!==1 || !/^Bearer [a-zA-Z0-9_-]{43}$/.test(raw[0])))return fail(401)
          const now=Date.now()
          while(attempts.length && attempts[0]<now-60000)attempts.shift()
          if(attempts.length>=30)return fail(429)
          if(pair){
            attempts.push(now)
            const data=await parseBody(req)
            if(!shape(data,['pin'])||typeof data.pin!=='string'||!/^\d{8}$/.test(data.pin))return fail(400)
            const token=await book.exchange(data.pin)
            return token ? respond({token}) : fail(401)
          }
          device=await book.authorize(raw[0].slice(7))
          if(!device)attempts.push(now)
        }
        if(device && req.method==='POST' && req.url==='/v1/invite'){
          if(device!=='owner')return fail(403)
          const data=await parseBody(req)
          if(!shape(data,[])&&!(shape(data,['development'])&&data.development===true))return fail(400)
          return respond({pin:await book.invite(data.development===true)})
        }
      }catch(e){return fail(e instanceof InvalidInput?e.status:503)}
    }
    if(res.destroyed || (req.destroyed && !req.complete))return
    if (!device) return fail(401)
    if (req.method === 'GET' && req.url === '/v1/voices') {
      if (checkOnly) res.setHeader('X-Mila-Mode', 'check')
      res.writeHead(200, { 'Content-Type': 'application/json' })
      return res.end(JSON.stringify({ voices: available }))
    }
    if (req.method !== 'POST' || !['/v1/turn','/v2/turn','/v1/speech'].includes(req.url)) return fail(404)
    if (checkOnly) return fail(403)
    const route = req.url === '/v2/turn' ? 'plan' : req.url.slice(4)
    const isTurn = route !== 'speech'
    const budget = isTurn ? 'turn' : 'speech'
    const controller = new AbortController()
    const { signal } = controller
    let slot=budget
    let upstream, ticket, acquired = false, firstMs, outcome = 'error'
    const info = isTurn ? { usd: null } : { reportedChars: null }
    const deadline = setTimeout(() => {
      outcome = 'timeout'
      controller.abort()
      fail(504)
    }, isTurn ? turnMs : speechMs)
    res.once('close', () => {
      if (!res.writableFinished && !signal.aborted) {
        outcome = 'cancel'
        controller.abort()
      }
    })
    async function send(data) {
      signal.throwIfAborted()
      if (!res.headersSent) {
        firstMs = Math.round(performance.now() - start)
        if(book)info.upstreamMs=Math.round(performance.now()-upstream)
        if(route==='plan'){
          res.setHeader('X-Mila-Control','62')
          res.setHeader('X-Mila-Features','control63')
        }
        res.writeHead(200, { 'Content-Type': isTurn ? 'application/x-ndjson; charset=utf-8' : 'audio/pcm' })
      }
      if (!res.write(data)) await once(res, 'drain', { signal })
    }
    try {
      const input = await parseBody(req)
      signal.throwIfAborted()
      if (!valid(input, route, available)) return fail(400)
      if (!isTurn) {
        input.text = speechText(input.text)
        if (!allowed(input.text, 450)) return fail(400)
      }
      if (book && input.screen?.interrupt===true)slot='voice61'
      if (!slots.take(budget, input.text.length,slot)) return fail(429)
      acquired = true
      const provider=isTurn?choose(pair,input):null
      if(book){
        ticket=await book.reserve(device,budget,input.text.length,input.task,provider?.reserve??0,input.screen,input.text)
        if(!ticket){outcome='limit';return fail(429)}
        signal.throwIfAborted()
      }
      const pending=[]
      let binding
      upstream=performance.now()
      if (isTurn) {
        input.voices = input.voices.filter(v => available.includes(v))
        const choice=await sendTurn(route === 'plan' ? plan : turn, { input, signal, apiKey, provider,
          onQwenError: stage => {
            if (['fetch','http','stream','frame','delta','finish','usage','plan','done'].includes(stage)) info.qwenError = stage
          },
          onRefusal: category => {
            if (['source', 'claim', 'end', 'model', 'format'].includes(category)) info.refusal = category
          },
          onUsage: ({ usd, input, output, qwenFirstMs, qwenUsageMs }) => Object.assign(info, { usd, input, output, qwenFirstMs, qwenUsageMs })
        }, input.task&&book?async chunk=>pending.push(chunk):send)
        if(input.task)info.continueControl=next60(choice)
        if(choice?.type==='navigate')binding={app:choice.app.split('|')[0]}
        if(input.screen?.app && info.continueControl){
          const step=JSON.parse(choice.step)
          binding={app:step.op==='open'?step.app:(step.advance??input.screen.app),photo:step.op==='vision'}
        }
      } else {
        info.requestedChars = input.text.length
        await sendSpeech(speech, { ...input, signal,
          onUsage: ({ characters }) => { info.reportedChars = characters }
        }, send)
      }
      signal.throwIfAborted()
      if(ticket){
        info.accounted=await book.finish(ticket,info,binding).catch(()=>false)
        ticket=null
        signal.throwIfAborted()
      }
      if(pending.length){
        if(!info.accounted)return fail(503)
        for(const chunk of pending)await send(chunk)
      }
      res.end()
      outcome = 'ok'
    } catch (e) {
      controller.abort()
      fail(e instanceof InvalidInput ? e.status : 502)
    } finally {
      clearTimeout(deadline)
      if (acquired) {
        slots.release(slot)
        if(ticket)info.accounted=await book.finish(ticket,info).catch(()=>false)
        log({ route, outcome, firstMs, ...(book ? {cold} : {}), elapsedMs: Math.round(performance.now() - start),
          ...record(route, outcome, firstMs), ...info })
      }
    }
  })
  // Only accept Scribe in this revision. A different audio recipient needs new consent.
  if(book && scribeKey && !checkOnly)attachAsr(server,{
    scribeKey,log,reserve:book.reserveAudio,
    async authorize(req){
      if(authenticated(req,hash))return 'owner'
      const raw=req.headersDistinct.authorization
      if(raw?.length!==1 || !/^Bearer [a-zA-Z0-9_-]{43}$/.test(raw[0]))return null
      const now=Date.now()
      while(attempts.length && attempts[0]<now-60000)attempts.shift()
      if(attempts.length>=30)return null
      attempts.push(now)
      return await book.authorize(raw[0].slice(7))
    }
  })
  return server
}

if (import.meta.main) {
  try {
    const server = makeServer(settings(process.env))
    server.listen(Number(process.env.PORT ?? 8080), '0.0.0.0')
    process.once('SIGTERM', () => { server.close(); server.closeAllConnections() })
  } catch {
    console.error('Configuration unavailable')
    process.exitCode = 1
  }
}
