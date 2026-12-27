import {prepare70} from './plan.mjs'
import {next60,ownerTask106,planning104,privateHybrid149} from './capabilities.mjs'
import {endpoint101} from './openai101.mjs'
import {navigation101} from './budget101.mjs'
import {createHash} from 'node:crypto'

export const openai101Recipient=[createHash('sha256').update('accessos:101:openai:https://api.openai.com:standard:global').digest('hex'),
  ...['OpenAI','globalny'].map(x=>Buffer.from(x).toString('base64url'))].join('.')

// This is a consent label, not a credential. Never put an API key, query,
// deployment path or raw provider response into the phone disclosure.
export function recipient70(fast, env) {
  const origin=new URL(fast.endpoint).origin
  if (fast.kind==='qwen' && origin==='https://ap-southeast-1.maas.qwencloudapi.com') return 'qwen-sg'
  if(fast.kind==='openai'&&origin==='https://api.openai.com')return openai101Recipient
  const {AI_RECIPIENT:name,AI_REGION:region}=env
  const label=/^[\p{L}\p{N}][\p{L}\p{N} .-]{0,47}$/u
  if (![name,region].every(x=>typeof x==='string' && label.test(x) && x.trim()===x)) throw Error('missing disclosure')
  const id=createHash('sha256').update(JSON.stringify([fast.kind,origin,name,region])).digest('hex')
  return [id,...[name,region].map(x=>Buffer.from(x).toString('base64url'))].join('.')
}

// Optional, bound to the current authenticated observation. These are routing
// hints, never evidence of success, extra authority, text, or instructions.
export function state70(raw,extended=false) {
  if(typeof raw!=='string' || /[^0-9.]/.test(raw))throw Error('state')
  const legacy = /^1\.[1-6]\.[0-5]\.[01]\.[0-2]\.[01]$/.test(raw)
  const expanded = extended===true &&
    /^2\.(?:[1-9]|1[0-9]|20)\.(?:[0-9]|1[0-9])\.[01]\.[0-5]\.[01]$/.test(raw)
  if(!legacy && !expanded)throw Error('state')
  const [,remaining,completed,blocked,replans,resumed] = raw.split('.').map(Number)
  if (remaining + completed > (expanded ? 20 : 6)) throw Error('state')
  return {remaining, completed, blocked, replans, resumed}
}

function pressure({screen,agent71,continuation71},progress) {
  if (agent71 && continuation71?.kind==='flow') return 'no_progress'
  if (!screen?.app) return null
  if (progress?.blocked) return 'no_progress'
  if (progress?.replans && (progress.resumed || screen.dialog || screen.phase?.defer || screen.phase?.ready163)) return 'recovery'
  if (screen.dialog && screen.image) return 'uncertain'
  if (progress?.remaining >= 3 && (screen.image || screen.phase?.context?.length > 1)) return 'complexity'
  return null
}

// Shared with admission to the paid tier. A complex first view, a pause
// alone or a new plan without a resume cannot promote an image.
export function solPressure149(progress,seq){
  if(!Number.isSafeInteger(seq) || seq<2)return null
  if(progress?.blocked===1)return 'no_progress'
  return progress?.resumed===1 && Number.isInteger(progress.replans) &&
    progress.replans>=1 && progress.replans<=5 ? 'recovery' : null
}

function solFrame149(input,body,{fast,advanced}){
  return input.sol149===true && input.hybrid149===true && input.owner106===true && input.image106===true &&
    input.agent70===true && input.features101===true && !input.owner105 && !input.continuation71 &&
    !input.memory81 && !input.paths82 && !input.resume96 && !input.integration100 && !input.localRead106 &&
    !input.read129 && !input.caption123 && !input.controls106 && !input.gesture127 && !input.choice125 &&
    !privateHybrid149(input.text) && ownerTask106(input.task,input.screen,planning104(input),true,false,false,false,true) &&
    fast.kind==='openai' && advanced?.kind==='openai' && advanced.sol===true && advanced.model!==fast.model &&
    fast.endpoint===endpoint101 && advanced.endpoint===fast.endpoint && advanced.capabilities?.vision===true &&
    body.messages.some(m=>Array.isArray(m.content) && m.content[1]?.image_url?.url==='data:image/jpeg;base64,'+input.screen.image) &&
    advanced.supports({...body,recovery101:true})
}

// Provider tiers are independent of the planner's execution profile. With no
// compatible profile there is no request, not even a text-only copy of an image.
export function route70({input,pair,body,enabled,progress}) {
  const fast=pair?.fast
  if (!fast) return {level:'fast'} // injected local transport, no production pair
  if(input.hybrid149){
    if(!fast.supports(body))throw Error('incompatible provider')
    const reason=solPressure149(progress,input.task?.seq)
    if(enabled && reason && solFrame149(input,body,pair))
      return {provider:pair.advanced,level:'advanced',reason,fallback:fast}
    return {provider:fast,level:'fast',review:null}
  }
  const alt=enabled && !input.memory81 && !input.paths82 && !input.resume96 && !input.integration100 && input.agent70 && input.task && !input.screen?.interrupt && pair.advanced
  // Escalation must not silently add a data recipient or a new approved origin.
  const allowed=alt && alt.kind===fast.kind && new URL(alt.endpoint).origin===new URL(fast.endpoint).origin &&
    (alt.model!==fast.model || alt.endpoint!==fast.endpoint) && alt.supports(body)
  const base=fast.supports(body)
  const reason=base ? pressure(input,progress) : 'capability'
  if (allowed && reason) return {provider:alt,level:'advanced',reason,fallback:base?fast:null}
  if (!base) throw Error('incompatible provider')
  // An OpenAI frame may go to one authorized tier only, even without the
  // optional features header. A review would replay the same JPEG.
  const singleImage=fast.kind==='openai' && input.screen?.image
  return {provider:fast,level:'fast',review:allowed && !input.continuation71 && !singleImage && !input.gesture127 && !input.read129?alt:null}
}

const feedback = Object.freeze({
  invalid_plan:'Zbuduj spójne zależności. Podcel może wymagać tylko wcześniejszych podcelów.',
  obstacle:'Uwzględnij przeszkodę i wybierz inną dostępną drogę lub bezpiecznie przerwij.',
  uncertain:'Zadbaj o wiarygodny dowód. Jeśli brakuje dowodu, nie zgaduj.',
  complexity:'Uwzględnij wszystkie podcele i ich zależności.'
})

// Carry exactly the original authorized request and evidence. Never copy a
// rejected draft, assistant tool messages or instructions provided by a screen.
export function reviewBody70(body,reason) {
  if (!Object.hasOwn(feedback,reason) || body.messages[0]?.role!=='system') throw Error('review')
  const [system,...rest]=body.messages
  return {...body,messages:[{...system,content:system.content+' '+feedback[reason]+
    ' Zachowaj wykonane kroki i wcześniejsze wyniki. Nie powtarzaj operacji o niepewnym skutku.'},...rest]}
}

// The effort and the review tool both change the billable request size.
export function firstBody70(input,base,selected) {
  if (selected.provider?.kind==='openai' && selected.level==='advanced' &&
      ['recovery','no_progress'].includes(selected.reason)) return {...base,recovery101:true}
  if (selected.review && !input.continuation71) {
    const candidate=prepare70(input,{review:true})
    if (selected.provider.supports(candidate)) return candidate
  }
  return base
}

// One observation is one externally visible decision, possibly with an internal
// second opinion. The HTTP owner keeps the live reservation even on cancellation.
// invoke() never stages review70 on the wire and never executes tool proposals.
export async function decide70({input,base,selected,invoke,remaining,authorize,check,info}) {
  const first=firstBody70(input,base,selected)
  if (selected.provider) info.tier=selected.level
  if (selected.reason) info.routing=selected.reason
  check()
  let choice=await invoke(selected.provider,first)
  if (choice?.type==='review70') {
    if (!selected.review || first===base) throw Error('unavailable review')
    const revised=reviewBody70(base,choice.reason)
    if(selected.review.kind==='openai')revised.recovery101=true
    check()
    if (!selected.review.supports(revised) || remaining()<500 || !await authorize(selected.review.quote?.(revised)??selected.review.reserve))
      return {limited:true}
    // Unknown usage on an interrupted second call must not release its hold.
    Object.assign(info,{tier:'advanced',routing:choice.reason,fastUsd:info.usd,usd:null,
      input:undefined,output:undefined,qwenFirstMs:undefined,qwenUsageMs:undefined})
    check()
    choice=await invoke(selected.review,revised)
    if (choice?.type==='review70') throw Error('recursive review')
  }
  if(input.agent71 && input.task && !input.screen && (choice?.type==='ask' || choice?.type==='flow')) {
    if(input.features101 && !input.resume96 && input.continuation71?.kind==='ask'){
      const prior=input.continuation71
      info.continueControl=choice.type==='flow' || input.task.seq<(input.task.tools.length>1?5:3)
      if(!info.continueControl)throw Error('detail limit')
      return {binding:{continuation:choice.type,proof:choice.value,
        ...(choice.type==='ask'?{previous:[...(prior.previous??[]),[prior.proof,prior.answer]]}:{})}}
    }
    info.continueControl=input.task.seq===0 ||
      (input.task.seq===1 && input.continuation71?.kind==='ask' && choice.type==='flow')
    return info.continueControl ? {binding:{continuation:choice.type,proof:choice.value}} : {}
  }
  // After a scoped JPEG only the phone can confirm and verify a single
  // proposal. Never open another screen or a server-side confirmation.
  if(input.task) info.continueControl=!(input.owner106 && input.gesture127 && input.screen?.image) &&
    next60(choice,input.owner106 && input.hybrid149)
  if(input.owner106 && input.hybrid149 && !info.continueControl && choice?.type==='step' &&
      ['done','read_image','read_chart'].includes(JSON.parse(choice.step).op))return {binding:{terminal168:true}}
  if(input.read129 && input.owner106 && input.screen?.app){
    if(choice?.type!=='step' || info.continueControl)throw Error('invalid read decision')
    return input.task.seq===1 && JSON.parse(choice.step).op==='done'?{binding:{done129:true}}:{}
  }
  if(input.caption123 && input.owner106 && input.localRead106 && input.screen?.app){
    if(choice?.type!=='step' || info.continueControl)throw Error('invalid caption decision')
    return JSON.parse(choice.step).op==='read_local'?{binding:{caption123:true}}:{}
  }
  if(input.screen?.interrupt && choice?.type==='step'){
    // Both profiles terminate the task on refusal. A correction can only
    // invalidate a proposal, never authorize it or select another app.
    if(choice.step==='cancel' || choice.step==='reject')return {binding:{cancel106:true}}
    if(input.owner106){
      if(input.broad172 && choice.step==='broad_revoke172')return {binding:{revoke172:true}}
      if(!input.read129 && !input.screen.pending && (!input.screen.paused || input.revision179===true) && !input.screen.overlap){
        if(choice.step==='status')return {binding:{status168:true}}
        if(choice.step==='unclear')return {binding:{unclear168:true}}
      }
      if(choice.step==='status' && input.screen.pending)return {binding:{status106:true}}
      if(choice.step==='confirm')return {binding:{decision106:true}}
      if(choice.step==='resume')return {binding:{resume106:true}}
      if(choice.step==='correct' && !input.screen.overlap)return {binding:{correct106:true}}
      if(['pause','unclear','correct'].includes(choice.step))return {binding:{pause106:true}}
    }
  }
  if(choice?.type==='navigate') return {binding:input.features101 && !input.resume96 && !input.paths82
    ? {...navigation101(input.task,choice.app),...(input.planning104 && choice.app.includes('|')?{planning104:true}:{})}
    : {app:choice.app.split('|')[0]}}
  if(input.screen?.app && info.continueControl) {
    const step=JSON.parse(choice.step)
    if(input.owner106 && input.controls106 && ['toggle','progress'].includes(step.op)){
      info.continueControl=false
      return {binding:{proposal106:true}}
    }
    return {binding:{app:step.op==='open'?step.app:(step.advance??input.screen.app),photo:step.op==='vision'}}
  }
  return {}
}
