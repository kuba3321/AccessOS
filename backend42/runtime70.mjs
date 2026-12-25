import {prepare70} from './plan.mjs'
import {next60} from './capabilities.mjs'
import {createHash} from 'node:crypto'

// This is a consent label, not a credential. Never put an API key, query,
// deployment path or raw provider response into the phone disclosure.
export function recipient70(fast, env) {
  const origin=new URL(fast.endpoint).origin
  if (fast.kind==='qwen' && origin==='https://ap-southeast-1.maas.qwencloudapi.com') return 'qwen-sg'
  const {AI_RECIPIENT:name,AI_REGION:region}=env
  const label=/^[\p{L}\p{N}][\p{L}\p{N} .-]{0,47}$/u
  if (![name,region].every(x=>typeof x==='string' && label.test(x) && x.trim()===x)) throw Error('missing disclosure')
  const id=createHash('sha256').update(JSON.stringify([fast.kind,origin,name,region])).digest('hex')
  return [id,...[name,region].map(x=>Buffer.from(x).toString('base64url'))].join('.')
}

// Optional, bound to the current authenticated observation. These are routing
// hints, never evidence of success, extra authority, text, or instructions.
export function state70(raw) {
  if (!/^1\.[1-6]\.[0-5]\.[01]\.[0-2]\.[01]$/.test(raw)) throw Error('state')
  const [,remaining,completed,blocked,replans,resumed] = raw.split('.').map(Number)
  if (remaining + completed > 6) throw Error('state')
  return {remaining, completed, blocked, replans, resumed}
}

function pressure({screen},progress) {
  if (!screen?.app) return null
  if (progress?.blocked) return 'no_progress'
  if (progress?.replans && (progress.resumed || screen.dialog || screen.phase?.defer)) return 'recovery'
  if (screen.dialog && screen.image) return 'uncertain'
  if (progress?.remaining >= 3 && (screen.image || screen.phase?.context?.length > 1)) return 'complexity'
  return null
}

// Provider tiers are independent of the planner's execution profile. With no
// compatible profile there is no request, not even a text-only copy of an image.
export function route70({input,pair,body,enabled,progress}) {
  const fast=pair?.fast
  if (!fast) return {level:'fast'} // injected local transport, no production pair
  const alt=enabled && input.agent70 && input.task && !input.screen?.interrupt && pair.advanced
  // Escalation must not silently add a data recipient or a new approved origin.
  const allowed=alt && alt.kind===fast.kind && new URL(alt.endpoint).origin===new URL(fast.endpoint).origin &&
    (alt.model!==fast.model || alt.endpoint!==fast.endpoint) && alt.supports(body)
  const base=fast.supports(body)
  const reason=base ? pressure(input,progress) : 'capability'
  if (allowed && reason) return {provider:alt,level:'advanced',reason,fallback:base?fast:null}
  if (!base) throw Error('incompatible provider')
  return {provider:fast,level:'fast',review:allowed?alt:null}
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

// One observation is one externally visible decision, possibly with an internal
// second opinion. The HTTP owner keeps the live reservation even on cancellation.
// invoke() never stages review70 on the wire and never executes tool proposals.
export async function decide70({input,base,selected,invoke,remaining,authorize,check,info}) {
  let first=base
  if (selected.review) {
    const candidate=prepare70(input,{review:true})
    if (selected.provider.supports(candidate)) first=candidate
  }
  if (selected.provider) info.tier=selected.level
  if (selected.reason) info.routing=selected.reason
  check()
  let choice=await invoke(selected.provider,first)
  if (choice?.type==='review70') {
    if (!selected.review || first===base) throw Error('unavailable review')
    const revised=reviewBody70(base,choice.reason)
    check()
    if (!selected.review.supports(revised) || remaining()<500 || !await authorize(selected.review.reserve))
      return {limited:true}
    // Unknown usage on an interrupted second call must not release its hold.
    Object.assign(info,{tier:'advanced',routing:choice.reason,fastUsd:info.usd,usd:null,
      input:undefined,output:undefined,qwenFirstMs:undefined,qwenUsageMs:undefined})
    check()
    choice=await invoke(selected.review,revised)
    if (choice?.type==='review70') throw Error('recursive review')
  }
  if(input.task) info.continueControl=next60(choice)
  if(choice?.type==='navigate') return {binding:{app:choice.app.split('|')[0]}}
  if(input.screen?.app && info.continueControl) {
    const step=JSON.parse(choice.step)
    return {binding:{app:step.op==='open'?step.app:(step.advance??input.screen.app),photo:step.op==='vision'}}
  }
  return {}
}
