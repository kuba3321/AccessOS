import {otherMeter101,profiles101,profile101,notice101,usage101} from './budget101.mjs'
import {ownerTask105,ownerTask106,imageRequest106,privateHybrid149,correction169,safeCorrection169} from './capabilities.mjs'
import {solPressure149} from './runtime70.mjs'
import {createHash, randomBytes, randomInt, timingSafeEqual} from 'node:crypto'

const digest = key => createHash('sha256').update(key).digest('hex')
const matches = (a,b) => !!a && timingSafeEqual(Buffer.from(a,'hex'),Buffer.from(digest(b),'hex'))
// The prefix cannot be a bearer. Legacy HTTP and ASR hash only the raw
// bearer, so a negotiated 96 generation is unusable on older revisions.
const versioned96=(profile,key)=>'mila96:'+profile+':'+key
const authenticates=(stored,profile,key)=>matches(stored,versioned96(profile,key)) || matches(stored,key)

// Minimal compare-and-swap interface, shared by every revision. Tests only.
export function memory() {
  let value={}, generation=0
  return {
    read:async()=>({value:structuredClone(value),generation}),
    write:async(v,g)=>{ if(g!==generation)return false; value=structuredClone(v);generation++;return true }
  }
}

export function storage(bucket) {
  if(!/^[a-z0-9-]{3,63}$/.test(bucket)) throw Error('bucket')
  let token, expires=0
  async function request(url, options={}) {
    if(Date.now()>expires){
      const response=await fetch('http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token',
        {redirect:'error',headers:{'Metadata-Flavor':'Google'},signal:AbortSignal.timeout(2000)})
      if(!response.ok)throw Error('identity')
      const data=await response.json()
      token=data.access_token
      expires=Date.now()+Math.max(0,data.expires_in-120)*1000
    }
    return fetch('https://storage.googleapis.com/'+url,{...options,redirect:'error',signal:AbortSignal.timeout(3000),
      headers:{authorization:'Bearer '+token,'Cache-Control':'no-cache','Content-Type':'application/json'}})
  }
  const path='storage/v1/b/'+bucket+'/o'
  return {
    async read(){
      const r=await request(path+'/state.json?alt=media')
      const generation=r.headers.get('x-goog-generation')
      if(!r.ok||!generation)throw Error('ledger read')
      const value=await r.json()
      if(value.version!==1)throw Error('unknown state')
      return {value,generation}
    },
    async write(v,g){
      const r=await request('upload/'+path+'?uploadType=media&name=state.json&ifGenerationMatch='+g,
        {method:'POST',body:JSON.stringify(v)})
      await r.body?.cancel()
      if(r.status===412)return false
      if(!r.ok)throw Error('ledger write')
      return true
    }
  }
}

function counter(period) {
  return {period,turns:0,chars:0,input:0,output:0,credits:0,nanoUsd:0,missing:0}
}
const calendar = new Intl.DateTimeFormat('sv-SE',{timeZone:'Europe/Warsaw',dateStyle:'short'})
const continuationScope=(key,tools,goal)=>Array.isArray(tools) && typeof goal==='string'
  ? digest(JSON.stringify([key,'tools71',tools,goal])) : null
// Use a separate binding for 82 and 96. A rolled-back server must not accept a
// stripped continuation as an ordinary step of the same task.
const appScope=(key,grants,goal,paths82,resume96)=>digest(JSON.stringify(
  resume96 ? [key,'resume96',resume96,grants,goal] :
  paths82 ? [key,'paths82',grants,goal] : [key,grants,goal]))
// A two-step frame must follow its explicit image offer. Hybrid 149 uses
// the current screen slot with independent per-request permission instead.
// Keep existing DEV and navigation continuations byte-for-byte compatible.
// Bind only the next JPEG to the exact scope negotiated before disclosure.
const screenKey=(key,app,photo,image106,gesture127)=>digest(key+':'+app+':'+Boolean(photo)+
  (photo && image106?':image106':'')+(photo && gesture127?':gesture127':''))
const prefix129='Korekta użytkownika: '
const correctionKey129=(key,text)=>digest(JSON.stringify([key,'correction129',text]))
// A legacy server cannot consume either of these as an ordinary screen key.
const readKey129=(key,appKey,correction)=>digest(JSON.stringify([key,'read129',appKey,correction]))
// A correction narrows an existing next-screen key. Neither an older server
// nor another grant in the route can consume it as an ordinary frame.
const revisionKey169=(key,appKey,correction)=>digest(JSON.stringify([key,'revision169',appKey,correction]))
// A paused key is neither an ordinary window nor a consumable 169 correction.
// Only the matching resume receipt can unwrap the original same-app slot.
const pausedKey179=(key,item)=>digest(JSON.stringify([key,'paused179',item.hybrid169,item.paused179.key]))
function revise179(task,ticket,binding){
  if(!task.hybrid169 || task.revision169 || ticket.paused179!==!!task.paused179)return false
  if(binding.status168===true || binding.unclear168===true || binding.cancel106===true ||
     ticket.broad172 && binding.revoke172===true)return true
  if(binding.resume106===true){
    if(!task.paused179 || task.debit || !task.ready || task.next!==pausedKey179(ticket.taskKey,task))return false
    const {key}=task.paused179
    delete task.paused179
    task.next=task.hybrid169
    if(key){
      task.revision169={key,resumed179:true}
      task.next=revisionKey169(ticket.taskKey,task.next,key)
    }
    return true
  }
  if(binding.correct106===true && ticket.spoken169)task.paused179={key:ticket.spoken169}
  else if(binding.pause106===true && ticket.plain168)task.paused179={}
  else return false
  // A concurrent image must still settle with a nonterminal same-app result.
  if(!task.debit)task.next=pausedKey179(ticket.taskKey,task)
  return true
}
function passive129(task,screen,goal){
  if(screen.interrupt)return task.seq===1 && !screen.pending && !screen.paused && !screen.overlap &&
    typeof goal==='string' && goal.trim().length>0 && goal.length<=135
  const {context,next}=screen.phase
  return screen.app.startsWith('x') && !screen.dialog && !screen.image && !screen.trail.length &&
    !screen.ops.length && screen.nodes.every(n=>!n.ops.length) && !next && !screen.phase.defer && !screen.phase.ready163 && !screen.phase.split104 &&
    (task.seq===1 && !context.length || task.seq===2 && context.length===1 && context[0].startsWith(prefix129))
}
function stopTask106(task){
  task.stopped106=true
  task.ready=task.voiceActive=task.voiceAllowed=false
  delete task.pendingControl106
  delete task.awaitControl106
  delete task.read129
  delete task.late168
  delete task.hybrid169
  delete task.revision169
  delete task.paused179
  delete task.scope
  delete task.next
}
function continuationKey(key,seq,{continuation,proof,previous}) {
  if (!['ask','flow'].includes(continuation) || typeof proof!=='string' || proof.length<1 || proof.length>1024) return null
  // Share the single-use next slot with screen bindings. Older revisions cannot
  // mistake a pending continuation for an unrestricted legacy control step.
  if(previous!==undefined && (!Array.isArray(previous) || previous.length!==seq-1 || continuation!=='ask'))return null
  return digest(JSON.stringify([key,'next71',seq,continuation,proof,...(previous?[previous]:[])]))
}
export function ledger(store, caps, clock=Date.now) {
  const migrationLimit=caps.close172===true && caps.starter102 && caps.voiceTrial101 ? 1.5e9 : 1e9
  const other=s=>caps.migration101?s[otherMeter101]:s.migration101
  const blocked=s=>!!(s.billingBlocked101 || other(s)?.billingBlocked101)
  function shared(s,period){
    if(!caps.openai101)return 0
    const row=other(s)?.month
    if(!row)return 0
    if(!row.period || row.period>period)return Infinity
    if(row.period!==period)return 0
    const debit=row.nanoUsd+(row.heldNano??0)
    return Number.isSafeInteger(debit) && debit>=0?debit:Infinity
  }
  const taskAdvanced=caps.taskAdvanced??2
  if (!Number.isInteger(taskAdvanced) || taskAdvanced<0 || taskAdvanced>24) throw Error('advanced budget')
  if(caps.taskMs!==undefined&&(!Number.isInteger(caps.taskMs)||caps.taskMs<10000||caps.taskMs>(caps.openai101?900000:600000)))throw Error('task time')
  for (const key of ['dayTurns','monthTurns','dayChars','monthChars'])
    if(!Number.isSafeInteger(caps[key])||caps[key]<=0) throw Error('invalid cap')
  for(const key of ['taskSteps','taskNano','monthNano','voiceNano','charNano','secondNano']){
    if(caps[key]!=null&&(!Number.isSafeInteger(caps[key])||caps[key]<=0))throw Error('invalid budget')
  }
  const voiceCost=(r,chars,sec)=>((r.chars??0)+chars)*(caps.charNano??40000)+((r.audioSeconds??0)+sec)*(caps.secondNano??61112)
  // Upper bounds, not a provider invoice. Round up to one credit per
  // UTF-16 unit and two per reserved Scribe second, including failed starts.
  const credit102=r=>(r?.chars??0)+2*(r?.audioSeconds??0)
  function reserveSharedVoice(s,day,chars,seconds){
    if(!caps.migration101)return true
    if(!caps.voiceTrial101 || blocked(s))return false
    return s[otherMeter101]?.chargeVoice?.(outer=>{
      for(const [k,period] of [['day',day],['month',day.slice(0,7)]]){
        if(outer[k] && (typeof outer[k].period!=='string'||outer[k].period>period))return false
        if(outer[k]?.period!==period)outer[k]=counter(period)
        const row=outer[k]
        const c=row.chars+chars,a=(row.audioSeconds??0)+seconds
        if(!Number.isSafeInteger(c)||!Number.isSafeInteger(a)||c<0||a<0||
           c>caps[k+'Chars']||a>caps[k+'Audio']||k==='month'&&voiceCost(row,chars,seconds)>caps.voiceNano)return false
        if(caps.starter102 && k==='month'){
          const prior=s.month?.period===period?s.month:undefined
          const dev=credit102(prior)+credit102(row.development)+chars+2*seconds
          const total=c+2*a
          const devCap=caps.close172===true ? 7000 : caps.shift170===true ? 5500 : 5000
          if(!Number.isSafeInteger(dev)||dev<0||dev>devCap||total<dev||total-dev>24000-devCap||total>24000)return false
        }
        row.chars=c
        row.audioSeconds=a
      }
      return true
    })===true
  }
  const streams=new Map()
  function retire(key,status){
    for(const cancel of streams.get(key)??[])cancel(status)
  }
  async function update(change){
    for(let i=0;i<6;i++) {
      const {value,generation}=await store.read()
      const phone=value.phone, probe=value.probe?.key, pilot=value.pilot105?.key
      const result=change(value,clock())
      if(result===undefined)return false
      let written
      try {
        written=await store.write(value,generation)
        if(written)return result
      } finally {
        // A lost write acknowledgement may have removed the credential. Stop
        // the old streams even in that case, never announce a successful CAS.
        if(written!==false){
          if(phone && value.phone!==phone)retire(phone,written?401:503)
          if(probe && value.probe?.key!==probe)retire(probe,written?401:503)
          if(pilot && value.pilot105?.key!==pilot)retire(pilot,written?401:503)
        }
      }
    }
    throw Error('contention')
  }
  const recipient=caps.recipient??'qwen-sg'
  // The HTTP administrator named 'owner' is never a handset. Keep the new
  // credential out of the namespaces understood by earlier server revisions.
  const owner105=caps.owner105===true && caps.openai101===true && caps.migration101===true
  const owner106=owner105 && caps.owner106===true
  // Keep the existing single handset slot, including generation checks and
  // revocation across rollbacks. Versioned digests make 106 opaque to 105.
  const pilotSlot=s=>owner105 && s.pilot105?.recipient===recipient &&
    (s.pilot105.version===undefined || s.pilot105.version===106) ? s.pilot105.key : null
  const pilotKey=s=>s.pilot105?.version===106 && !owner106 ? null : pilotSlot(s)
  const readerAllowed=recipient==='qwen-sg'||caps.openai101===true
  const matchesPolicy=id=>(id??'qwen-sg')===recipient
  const identity=(s,device,now)=>device==='owner'?'owner':
    device && device===pilotKey(s)?'pilot105':
    s.phone&&device===s.phone&&matchesPolicy(s.phoneRecipient)?'paired':
    s.probe?.expires>now&&device===s.probe.key&&matchesPolicy(s.probe.recipient)?'development':null
  const access96=(s,device,profile)=>!readerAllowed?'none':
    profile==='pilot105'?'owner':
    profile==='paired' && s.reader96===device?'reader':
    profile==='development' && s.probe?.read96===true?'dev':'none'
  async function identify96(key){
    if(typeof key!=='string' || !/^[a-zA-Z0-9_-]{43}$/.test(key))return null
    const {value}=await store.read()
    const pilot=pilotKey(value)
    const version=value.pilot105?.version??105
    if(pilot && matches(pilot,'pilot'+version+':'+key))
      return {device:pilot,access:'owner',...(version===106?{owner106:true}:{})}
    if(matchesPolicy(value.phoneRecipient)&&authenticates(value.phone,'paired',key))
      return {device:value.phone,access:access96(value,value.phone,'paired'),
        ...(value.offers103===value.phone ? {offers103:true}:{}),
        ...(value.integrations100===value.phone ? {integrations100:true} : {})}
    if(value.probe?.expires>clock()&&matchesPolicy(value.probe.recipient)&&authenticates(value.probe.key,'development',key))
      return {device:value.probe.key,access:access96(value,value.probe.key,'development'),...(value.probe.offers103===true ? {offers103:true}:{})}
    return null
  }
  // The local abort path also covers an idle provider. A different process
  // shares only durable state, so re-read it at every disclosure boundary and
  // while waiting. A failed read cannot extend an existing authorization.
  function watch(device,stop) {
    if(device==='owner')return
    const listeners=streams.get(device)??new Set()
    streams.set(device,listeners)
    let timer
    function release(){
      clearTimeout(timer)
      if(listeners.delete(cancel) && !listeners.size)streams.delete(device)
    }
    function cancel(status){
      if(!listeners.has(cancel))return
      release()
      stop(status)
    }
    async function check(until){
      if(!listeners.has(cancel))return false
      let value
      try { value=(await store.read()).value }
      catch { cancel(503);return false }
      if(!listeners.has(cancel))return false
      const now=clock()
      const profile=identity(value,device,now)
      if(!profile){cancel(401);return false}
      if(until!=null && now>=until){cancel(503);return false}
      clearTimeout(timer)
      const remaining=profile==='development'?value.probe.expires-now:Infinity
      timer=setTimeout(remaining<=1000?()=>cancel(401):check,Math.min(remaining,1000))
      return true
    }
    listeners.add(cancel)
    return {check,release}
  }
  // Owner approvals bind to a single credential, not to the storage generation
  // (which changes on every debit). Never expose a credential or its verifier.
  const generation=(profile,device)=>digest('revoke90:'+profile+':'+device)
  function current(s,profile,now) {
    // Disabling 106 may not hide its generation from the revocation panel.
    // Only the authentication path checks whether the slot can be used.
    if(profile==='pilot105')return pilotSlot(s)
    const key=profile==='paired'?s.phone:s.probe?.key
    return key && identity(s,key,now)===profile ? key : null
  }
  function unlink(s,profile) {
    if(profile==='pilot105'){
      delete s.pilot105
      delete s.invite105
    }else if(profile==='paired'){
      delete s.phone
      delete s.phone81
      delete s.phone93
      delete s.reader96
      delete s.integrations100
      delete s.offers103
      delete s.phoneRecipient
    }else delete s.probe
    // Keep sequence, debit and amount to settle a late authenticated receipt.
    // Earlier revisions have untagged work, already bound to the removed key.
    for(const item of Object.values(s.work??{})){
      if(item.profile90!==profile)continue
      item.ready=item.voiceActive=item.voiceAllowed=false
      delete item.pendingControl106
      delete item.awaitControl106
      delete item.read129
      delete item.late168
      delete item.hybrid169
      delete item.revision169
      delete item.paused179
      delete item.next
      delete item.tools71
      delete item.scope
      delete item.paths82
    }
    return true
  }
  const exchangeProfile=(pin,protocol81=false,client82=false,identity90=false,client93=false,client96=false,client100=false,client103=false)=>update((s,now)=>{
    if(!s.invite||!matchesPolicy(s.invite.recipient)||s.invite.expires<=now||!s.invite.attempts)return
    const reader=s.invite.reader===true
    const negotiated=client96===true && identity90===true
    const read96=negotiated && readerAllowed
    if(reader && (!read96 || s.invite.development))return
    --s.invite.attempts
    if(!matches(s.invite.digest,reader?'reader96:'+pin:pin))return false
    const development=s.invite.development
    delete s.invite
    const token=randomBytes(32).toString('base64url')
    const paths82=development===true && protocol81===true && client82===true
    const context93=protocol81===true && identity90===true && client93===true
    const offers103=!!(client103 && client96 && protocol81 && identity90 && caps.openai101 && caps.migration101)
    const profile=development?'development':'paired'
    const key=digest(negotiated?versioned96(profile,token):token)
    unlink(s,profile)
    if(development)s.probe={key,expires:now+3600000,recipient,protocol81:protocol81===true,paths82,context93,read96,offers103}
    else {
      s.phone=key
      s.phoneRecipient=recipient
      // Bind to this credential even across a rollback to older pairing code.
      if(protocol81===true)s.phone81=s.phone
      else delete s.phone81
      if(context93)s.phone93=s.phone
      if(reader)s.reader96=s.phone
      // Protocol support, never a Gmail credential or an account grant.
      if(reader && client100===true)s.integrations100=s.phone
      if(offers103)s.offers103=s.phone
    }
    return {token,paths82,context93,access96:reader?'reader':development&&read96?'dev':'none'}
  })
  return {
    watch,
    active:ticket=>!!ticket && !ticket.closed && (ticket.until==null || clock()<ticket.until),
    disconnect:device=>update((s,now)=>{
      const profile=identity(s,device,now)
      if(!profile || profile==='owner')return
      return unlink(s,profile)
    }),
    async dispatch101(ticket){
      if(!caps.openai101 || ticket?.route!=='turn' || ticket.closed)return false
      // The durable seq/debit blocks another HTTP request. Also consume
      // this request's only dispatch before yielding to a storage read.
      if(ticket.hybrid149 || ticket.final179){
        if(ticket.dispatched149)return false
        ticket.dispatched149=true
      }
      const {value}=await store.read()
      const now=clock()
      if (blocked(value) || ticket.closed || (ticket.until!=null && now>=ticket.until) ||
          calendar.format(now)!==ticket.day || identity(value,ticket.device,now)!==ticket.who)return false
      if(!ticket.taskKey)return true
      const item=value.work?.[ticket.taskKey]
      if(ticket.interrupt && item?.late168?.seq===ticket.seq){
        ticket.until=Math.min(ticket.until,item.late168.until)
        if(!ticket.plain168 || now>=ticket.until)return false
        ticket.late168=true
      }else if(ticket.late168 || ticket.hybridVoice169 && (!item?.voiceActive || ticket.revision179 && !item.hybrid169))return false
      return !!item && !item.stopped106 && !!ticket.debit && (ticket.interrupt ?
        item.voiceDebits?.[ticket.seq]===ticket.debit : item.seq===ticket.seq && item.debit===ticket.debit)
    },
    async budget101(){
      const {value}=await store.read()
      const m=value.month??{}
      return {blocked:blocked(value),otherMeterNano:shared(value,calendar.format(clock()).slice(0,7)),overrun:value.excess101??0,nano:m.nanoUsd??0,reserved:m.heldNano??0,limit:caps.monthNano,
        trial:caps.migration101?value.migrationSpent101??0:null,warning:m.warned101??0,
        advancedCalls:m.advancedCalls??0,turns:m.turns??0,input:m.input??0,output:m.output??0,cached:m.cached??0,written:m.written??0,
        reasoning:m.reasoning??0,images:m.images??0}
    },
    async sessions() {
      const {value}=await store.read()
      const now=clock()
      const id=profile=>{
        const key=current(value,profile,now)
        return key?generation(profile,key):null
      }
      return {paired:id('paired'),development:id('development'),...(owner105?{owner:id('pilot105')}:{})}
    },
    revoke:(profile,expected)=>update((s,now)=>{
      if(profile==='owner' && owner105)profile='pilot105'
      const key=current(s,profile,now)
      if(!key || generation(profile,key)!==expected)return
      return unlink(s,profile)
    }),
    inviteOwner105:(version=105)=>update((s,now)=>{
      if(!owner105 || version!==105 && !(owner106 && version===106))return
      const pin=String(randomInt(100000000)).padStart(8,'0')
      s.invite105={digest:digest('invite'+version+':'+pin),expires:now+300000,attempts:5,recipient,
        ...(version===106?{version}:{})}
      return pin
    }),
    exchangeOwner105:(pin,version=105)=>update((s,now)=>{
      const invite=s.invite105
      if(!owner105 || !invite || invite.recipient!==recipient || invite.expires<=now || !invite.attempts)return
      if(version!==105 && !(owner106 && version===106) || (invite.version??105)!==version)return
      --invite.attempts
      if(!matches(invite.digest,'invite'+version+':'+pin))return false
      const token=randomBytes(32).toString('base64url')
      unlink(s,'pilot105')
      s.pilot105={key:digest('pilot'+version+':'+token),recipient,...(version===106?{version}:{})}
      return {token}
    }),
    invite:(development=false,reader=false)=>update((s,now)=>{
      if(reader && (development || !readerAllowed))return
      const pin=String(randomInt(100000000)).padStart(8,'0')
      // Older revisions must not consume a scoped invite as an ordinary pair.
      s.invite={digest:digest(reader?'reader96:'+pin:pin),expires:now+300000,attempts:5,development,recipient,reader}
      return pin
    }),
    exchange:async(pin,protocol81=false)=>(await exchangeProfile(pin,protocol81))?.token??false,
    exchangeProfile,
    identify96,
    authorize:async key=>{
      const identified=await identify96(key)
      return identified?.access==='owner'?false:identified?.device??false
    },
    reserveAudio:(device,seconds,options={})=>update((s,now)=>{
      const who=identity(s,device,now)
      if(!who || (who==='pilot105')!==(options.owner106===true) ||
          who==='pilot105' && (s.pilot105.version!==106 || !caps.starter102))return
      if(!Number.isSafeInteger(seconds)||seconds<=0||seconds>10)return
      const day=calendar.format(now)
      if(!reserveSharedVoice(s,day,0,seconds))return
      for(const [k,period] of [['day',day],['month',day.slice(0,7)]]){
        if(s[k]?.period>period)return
        if(s[k]?.period!==period)s[k]=counter(period)
        if(k==='month'&&voiceCost(s[k],0,seconds)>caps.voiceNano)return
        const limit=caps[k+'Audio']
        const totals=s[k], user=totals[who]??=counter(period)
        for(const row of [totals,user]){
          const next=(row.audioSeconds??0)+seconds
          if(!Number.isSafeInteger(limit)||!Number.isSafeInteger(next)||next>limit)return
          row.audioSeconds=next
        }
      }
      return true
    }),
    reserve:(device,route,chars,task=null,hold=0,screen,goal,options={})=>update((s,now)=>{
      const who=identity(s,device,now)
      if(!who)return
      // Only fixed codes leave this operation. Returning undefined discards the
      // entire candidate snapshot, including any partially staged debits.
      const deny=reason=>{if(caps.openai101)options.onDenied101?.(reason)}
      if(options.memory81 && !(who==='paired' && s.phone81===device ||
        who==='development' && s.probe?.protocol81===true))return
      const context93=options.context93===true
      if(context93 && (options.memory81!=='single' || options.advanced || options.paths82 ||
          task?.seq!==0 || task.tools?.length!==0 || screen ||
          !(who==='paired' && s.phone93===device || who==='development' && s.probe?.context93===true)))return
      const day=calendar.format(now), month=day.slice(0,7)
      if(route==='speech' && (!Number.isSafeInteger(chars)||chars<1||!reserveSharedVoice(s,day,chars,0)))return
      const bucket=route==='turn'?'turns':'chars'
      const cost=route==='turn'?1:chars
      if(!Number.isSafeInteger(hold)||hold<0||route==='turn'&&caps.monthNano&&!hold)return
      if(route==='turn'&&caps.openai101 && blocked(s))return deny('billing_blocked')
      let taskKey,debit,controlSeq106,until=who==='development'?s.probe.expires:undefined
      const interrupt=screen?.interrupt===true
      const {advanced=false,continuation,proof}=options
      const paths82=options.paths82===true
      const {resume96}=options
      const access=access96(s,device,who)
      const pilot106=who==='pilot105' && s.pilot105.version===106
      const broad172=options.broad172===true
      if(broad172 && (!pilot106 || !interrupt || options.read129 || screen.pending || screen.overlap))return
      const plain168=pilot106 && interrupt && !options.read129 && !screen.pending && !screen.paused &&
        !screen.overlap && typeof goal==='string' && goal.trim().length>0 && goal.length<=135
      const revision179=options.revision179===true
      if(revision179 && (!pilot106 || !interrupt || options.read129 || screen.pending || screen.overlap ||
          typeof goal!=='string' || !goal.trim() || goal.length>135))return
      const paused179=revision179 && screen.paused
      let late168=false,voiceSeq168,final179=false
      const pilot105=who==='pilot105' && !pilot106
      if(pilot106!==(options.owner106===true) || pilot105!==(options.owner105===true))return
      if(options.image106===true && (!pilot106 || route!=='turn' || !task || !screen || interrupt))return
      const controls106=options.controls106===true
      if(controls106 && (!pilot106 || route!=='turn' || !task || !screen || interrupt || options.localRead106))return
      const localRead106=Array.isArray(screen?.ops) && screen.ops.includes('read_local')
      if(localRead106!==(options.localRead106===true) || localRead106 && (!owner106 || !task ||
          !pilot106 && access!=='dev' || route!=='turn' || paths82 || resume96 ||
          options.memory81 || options.integration100 || continuation || interrupt))return
      if(pilot105 && (route!=='turn' || !ownerTask105(task,screen) || options.memory81 ||
          options.context93 || paths82 || resume96 || options.offers103 || options.planning104 ||
          options.integration100 || options.reading102 || continuation || advanced))return
      const planning104=options.planning104===true
      const choice125=options.choice125===true
      if(choice125 && (!pilot106 || !localRead106 || options.caption123))return
      const gesture127=options.gesture127===true
      const hybrid149=options.hybrid149===true
      // Sol consumes the current screen reservation, with the same single dispatch as Fast.
      if(options.sol149===true && (!hybrid149 || !advanced))return
      if(hybrid149 && (!pilot106 || !caps.openai101 || route!=='turn' || options.image106!==true ||
          advanced && (options.sol149!==true || !solPressure149(options.progress101,task?.seq)) ||
          options.caption123 || localRead106 || options.read129 || privateHybrid149(goal)))return
      if(gesture127 && (!pilot106 || options.image106!==true || options.caption123 || localRead106!==choice125))return
      const caption123=options.caption123===true
      if(caption123 && (!pilot106 || !localRead106 || planning104 || options.image106 || controls106 ||
          screen.ops.length!==1 || screen.image!=='' || !Array.isArray(screen.nodes) ||
          screen.nodes.some(n=>n?.ops?.length!==0)))return
      if(pilot106 && ((route==='speech'? !caps.starter102 || !!task || !!screen || planning104 :
          route!=='turn' || !ownerTask106(task,screen,planning104,options.image106===true,controls106,choice125,gesture127,hybrid149)) ||
          options.memory81 || options.context93 || paths82 || resume96 || options.offers103 ||
          options.integration100 || options.reading102 || continuation))return
      const corrected169=hybrid149 && correction169(screen)!==undefined
      let spoken169,prompt169=false,hybridVoice169=false
      const read129=options.read129===true
      if(read129 && (!pilot106 || route!=='turn' || !screen || planning104 || options.image106 ||
          localRead106 || choice125 || gesture127 || caption123 || controls106 || !passive129(task,screen,goal)))return
      if(planning104 && (!caps.openai101 || access!=='dev' && !pilot106 || !task || paths82 || resume96 ||
          options.memory81 || continuation || interrupt || (task.seq ? !screen?.app : !task.tools?.includes('control61'))))return
      if(options.offers103 && !(caps.openai101 && caps.migration101 && task && !screen &&
          (who==='paired' && s.offers103===device || who==='development' && s.probe?.offers103===true)))return
      if(task?.tools?.includes('gmail_mcp') && task.tools.includes('contact_lookup') && !options.offers103)return
      if(options.reading102 && (!caps.migration101 || !caps.openai101 || access!=='reader' ||
         s.integrations100!==device || route!=='turn' || task || screen || options.advanced))return
      if(options.integration100 || task?.tools?.includes('gmail_mcp')){
        if(options.integration100!=='gmail' || access!=='reader' || s.integrations100!==device ||
          !task?.tools?.includes('gmail_mcp') || (task.seq!==0 && !options.continuation) || options.advanced ||
          options.paths82 || options.memory81 || screen || task.tools.some(k=>['gmail_read','proposal'].includes(k)))return
      }
      if(resume96!==undefined && (!task || !['select','read'].includes(resume96) || access==='none' ||
          options.memory81 || paths82 || advanced || interrupt ||
          (resume96==='read' && continuation!==undefined) ||
          (resume96==='select' && (access!=='reader'||screen || (task.seq!==0 && !continuation)))))return
      if(paths82 && (who!=='development' || s.probe?.protocol81!==true || s.probe.paths82!==true ||
        !task || options.memory81 || interrupt || advanced || continuation!==undefined))return
      if (typeof advanced!=='boolean' || (advanced && (!task || !hold || interrupt))) return
      if (continuation===undefined ? proof!==undefined : (!task?.seq || screen!=null)) return
      if(task){
        if(route!=='turn'||!/^[a-f0-9]{32}$/.test(task.id)||!Number.isInteger(task.seq)||task.seq<0)return
        if(task.seq>(caps.taskSteps??8))return deny('task_steps')
        const work=s.work??={}
        taskKey=digest(device+':'+task.id)
        if(task.seq && work[taskKey]?.until<=now)return deny('task_time')
        for(const [key,item] of Object.entries(work))if(item.until<=now)delete work[key]
        let item=work[taskKey]
        if(item?.stopped106)return
        if(item?.paused179 && !revision179)return
        if(interrupt && item?.hybrid169 && Object.keys(item.voiceDebits??{}).length)return
        if(revision179 && !item?.late168){
          if(!item?.hybrid169 || !item.voiceActive || !item.voiceAllowed || item.revision169 ||
              paused179!==!!item.paused179)return
          if(item.debit){
            // Only the initial interruption can race the outstanding frame.
            if(paused179)return
          }else if(!item.ready || item.next!==(paused179?pausedKey179(taskKey,item):item.hybrid169))return
        }
        if(corrected169 && !item?.revision169)return
        if(item?.revision169 && !corrected169){
          // Approval is checked locally (button or voice). At most one
          // additional command may answer the new consent question.
          if(!interrupt || !screen.pending || screen.paused || screen.overlap ||
             item.debit || !item.ready || !item.next || item.revision169.prompt)return
          item.revision169.prompt=true
          prompt169=true
        }
        if(item?.read129 && !read129)return
        if(read129){
          if(!item?.voiceAllowed || item.planning104 || !item.scope)return
          if(!item.read129){
            // The only non-dynamic OWNER target is clock. A tagged voice
            // reservation may win the race with screen one after navigate.
            if(item.seq!==0 || !item.ready || !item.voiceActive || item.controls || !item.next ||
                item.next===screenKey(taskKey,'clock',false))return
            item.read129={appKey:item.next}
            item.next=readKey129(taskKey,item.next)
            item.voiceActive=false
          }
          if(interrupt){
            const late=item.read129.done && now<item.read129.voiceUntil
            if(item.seq!==0 && !(item.seq===1 && (item.debit || late)))return
            // Spend the admission in the same transaction as the voice debit.
            delete item.read129.voiceUntil
          }
        }
        // A later header cannot upgrade an old task or a single-app use_android.
        if(task.seq && planning104 && !item?.planning104)return
        if(pilot106 && screen?.app && !!item?.planning104!==planning104)return
        const grants=task.tools?.filter(t=>t.startsWith('app_'))??[]
        if(access==='reader' && task.tools?.some(t=>['voice61','control61','android_control'].includes(t)))return
        if(resume96){
          if(!grants.length || grants.length>8 || grants.some(g=>!g.startsWith('app_x')))return
          if(resume96==='read' && (grants.length!==1 || task.tools.length!==1 || task.seq>1 ||
            (task.seq===0 ? screen!=null : !screen?.app || screen.image || screen.interrupt)))return
        }else if(grants.length&&who!=='development'&&who!=='pilot105')return
        if(paths82 && (grants.length!==1 || (task.seq ? !screen?.app || task.tools.length!==1 :
          screen!=null || task.tools.length!==2 || !task.tools.includes('control61'))))return
        if(interrupt){
          if(!item || who!=='development' && !pilot106 || task.seq!==(item.controls??0)+1 || task.seq>8)return
          hybridVoice169=pilot106 && !!item.hybrid169
          if(hybridVoice169 && (plain168 || revision179) && safeCorrection169(goal))spoken169=correctionKey129(taskKey,goal)
          if(!read129 && !item.voiceActive){
            // The increment below spends this one slot atomically with the
            // usual debit. No new screen, app, deadline or confirmation.
            if(!plain168 || item.ready || item.next || item.late168?.seq!==task.seq || !(now<item.late168.until))return
            final179=item.late168.final179===true
            if(final179 ? revision179 || broad172 : item.debit || !item.voiceAllowed)return
            late168=true
            until=item.late168.until
          }
          if(item.pendingControl106?.caption123 && (!pilot106 || screen.pending!==true ||
              screen.paused || screen.overlap || Object.keys(item.voiceDebits??{}).length))return
          if(screen.pending && (item.awaitCaption123 || item.awaitControl106?.seq===item.seq ||
              item.pendingControl106?.invalid))return
          if(pilot106 && item.pendingControl106 && !item.debit)controlSeq106=item.seq
          // A live interruption may race the proposal, but a reply to an
          // earlier question cannot authorize or withdraw this screen.
          if(pilot106 && item.debit && item.awaitControl106?.seq===item.seq &&
              item.awaitControl106.voice===task.seq && !screen.pending && !screen.paused && !screen.overlap)
            controlSeq106=item.seq
          item.controls=task.seq
        }else if(!task.seq){
          if(item||Object.keys(work).length>=50)return
          const profile=caps.openai101?profiles101[profile101(task,hold)]:null
          item=work[taskKey]={...(profile?{ceiling101:Math.min(profile.nano,caps.taskNano??40000000),steps101:profile.steps}:{}),seq:0,profile90:who,until:now+Math.min(profile?.ms??Infinity,caps.taskMs??150000),nano:0,voiceAllowed:Boolean(grants.length&&task.tools.includes('control61'))}
          if(profile && grants.length)item.started101=now
          if(options.offers103)item.offers103=true
          if(paths82)item.paths82=true
          if(resume96)item.resume96=resume96
          if(grants.length)item.scope=appScope(taskKey,grants,goal,paths82,resume96)
        }else {
          if(!item||!item.ready||task.seq!==item.seq+1||(item.paths82===true)!==paths82||item.resume96!==resume96)return
          if(continuation!==undefined) {
            if ((item.offers103===true)!==(options.offers103===true) || !item.next || item.next!==continuationKey(taskKey,task.seq,options) ||
                !item.tools71 || item.tools71!==continuationScope(taskKey,task.tools,goal)) return
            delete item.next
            delete item.tools71
          }else if(item.next || grants.length || screen?.app){
            // A hybrid frame spends an ordinary authorized screen slot, never
            // the one-image capability created by a separate vision decision.
            if(hybrid149 && (item.pendingControl106 || item.awaitCaption123))return
            if((hybrid149 || item.hybrid169) && Object.keys(item.voiceDebits??{}).length)return
            if(hybrid149 && !corrected169 && item.voiceActive && item.voiceAllowed)voiceSeq168=(item.controls??0)+1
            const appKey=screenKey(taskKey,screen?.app,!hybrid149 && screen?.image,options.image106===true,gesture127)
            const expected=read129?readKey129(taskKey,appKey,task.seq===2?
              correctionKey129(taskKey,screen.phase.context[0]):undefined):
              corrected169?revisionKey169(taskKey,appKey,correctionKey129(taskKey,correction169(screen))):appKey
            if(!item.next||!screen?.app||!grants.includes('app_'+screen.app)||
              appScope(taskKey,grants,goal,paths82,resume96)!==item.scope||
              expected!==item.next)return
            if(corrected169){
              // Only explicit resume can retain the original one-shot status
              // slot. Filter the tools even when voice wins the race with JPEG.
              const seq=(item.controls??0)+1
              if(item.revision169.resumed179 && item.voiceActive && item.voiceAllowed && seq<=8){
                voiceSeq168=seq
                item.late168={seq,until:item.until,final179:true}
              }
              delete item.revision169
              item.voiceActive=item.voiceAllowed=false
            }
            if(hybrid149 && !planning104 && !corrected169)item.hybrid169=appKey
            else delete item.hybrid169
            // Gesture approval is local only. Do not mix in a voice
            // intervention before, during, or after the image exchange.
            if(gesture127){
              if(item.controls || Object.keys(item.voiceDebits??{}).length)return
              item.voiceActive=item.voiceAllowed=false
            }
            // Spend the single export atomically with the hold, before any
            // uncertain dispatch. Only the step number survives a restart.
            if(item.imageSeq101!==undefined && imageRequest106(screen))return
            if(caps.openai101 && (who==='development' || gesture127) && screen.image)item.imageSeq101=task.seq
            delete item.next
          }
        }
        const progress=options.progress101
        if(progress && item.profile101) {
          const limits=profiles101[item.profile101]
          if(progress.remaining+progress.completed>limits.goals || progress.replans>limits.replans)
            return deny('task_progress')
        }
        if(advanced) {
          if ((item.advancedCalls??0)>=taskAdvanced) return deny('advanced_calls')
          item.advancedCalls=(item.advancedCalls??0)+1
        }
        if(item.nano+hold>(item.ceiling101??caps.taskNano??40000000))return deny('task_cost')
        if(task.seq>(item.steps101??Infinity))return deny('task_steps')
        item.nano+=hold
        // Bind settlement to one in-flight debit even after a lost CAS response
        // or a new task reusing the same id after expiry.
        debit=randomBytes(16).toString('hex')
        until=Math.min(until??Infinity,item.until)
        if(!interrupt){
          item.seq=task.seq;item.ready=false;item.debit=debit
          delete item.awaitControl106
          if(controls106 && item.voiceActive && !Object.keys(item.voiceDebits??{}).length)
            item.awaitControl106={seq:task.seq,voice:(item.controls??0)+1}
        }else (item.voiceDebits??={})[task.seq]=debit
        // Keep ordinary STOP available in flight, without offering confirmation yet.
        if(caption123)item.awaitCaption123=true
      }
      for(const [k,period] of [['day',day],['month',month]]) {
        if(s[k]?.period>period)return
        if(s[k]?.period!==period)s[k]=counter(period)
        const limit=caps[k+(route==='turn'?'Turns':'Chars')]
        const totals=s[k], user=totals[who]??=counter(period)
        // A 96 start is spent even after work expiry, across restarts and
        // concurrent writers. Store only a credential-bound digest of the
        // random task id in today's existing, bounded accounting bucket.
        if(k==='day' && task && task.seq===0){
          const used=totals.started96??[]
          if(!Array.isArray(used) || used.includes(taskKey))return
          if(resume96||caps.openai101){
            if(used.length>=limit)return deny('day_turns')
            totals.started96=[...used,taskKey]
          }
        }
        if(k==='month'){
          if(route==='speech'&&voiceCost(totals,chars,0)>caps.voiceNano)return
          if(route==='turn'&&caps.migration101 && (s.migrationSpent101??0)+hold>migrationLimit)return deny('trial_cost')
          if(route==='turn'&&totals.nanoUsd+(totals.heldNano??0)+hold+shared(s,month)>caps.monthNano)return deny('monthly_cost')
          if(route==='turn'&&caps.openai101)totals.openai101=true
        }
        if(totals[bucket]+cost>limit||user[bucket]+cost>limit)return deny(k==='day'?'day_calls':'month_calls')
        for(const row of [totals,user]) {
          row[bucket]+=cost;row.missing++
          if(route==='turn'){
            const field=interrupt?'voiceCommands':continuation?'continuationCalls':task?.seq?'screenCalls':'tasks'
            row[field]=(row[field]??0)+1
            if(advanced)row.advancedCalls=(row.advancedCalls??0)+1
            row.heldNano=(row.heldNano??0)+hold
          }
        }
      }
      if(route==='turn' && caps.migration101)s.migrationSpent101=(s.migrationSpent101??0)+hold
      if(route==='turn' && caps.openai101)notice101(s.month,caps.monthNano,shared(s,s.month.period))
      const recent=(s[route]??[]).filter(ts=>ts>now-60000)
      if(recent.length>=(route==='turn'?12:48))return deny('minute_calls')
      s[route]=[...recent,now]
      return {day,month,who,route,hold,taskKey,seq:task?.seq,interrupt,device,debit,until,advanced,continuation,context93,resume96,planning104,
        plain168,late168,voiceSeq168,spoken169,prompt169,corrected169,hybridVoice169,broad172,
        revision179,paused179,final179,
        read129,correction129:read129 && interrupt?correctionKey129(taskKey,prefix129+goal):undefined,
        gesture127,hybrid149,imageOffer106:options.image106===true && !screen.image,
        caption123,controls106,controlSeq106,controlReturn106:controls106?screenKey(taskKey,screen.app,false):undefined,
        tools71:task && (task.seq===0||continuation)?continuationScope(taskKey,task.tools,goal):null}
    }),
    // Replace a settled Fast hold atomically. This is a new billed model call,
    // never a new task, screen step, grant or dispatch. A CAS loser gets no work.
    async review(device,ticket,usage,hold,onDenied101) {
      const deny=reason=>{if(caps.openai101)onDenied101?.(reason)}
      if (!ticket?.taskKey || ticket.route!=='turn' || ticket.closed || ticket.review || ticket.context93 || ticket.resume96 ||
          ticket.interrupt || ticket.gesture127 || ticket.read129 || ticket.hybrid149 || ticket.advanced || ticket.continuation ||
          !Number.isSafeInteger(hold) || hold<=0) return false
      const spent=Math.round(usage.usd*1e9)
      if (!Number.isFinite(usage.usd) || spent>ticket.hold ||
          ![spent,usage.input,usage.output].every(n=>Number.isSafeInteger(n)&&n>=0)) return false
      const next=await update((s,now)=>{
        const who=identity(s,device,now), item=s.work?.[ticket.taskKey]
        if (caps.openai101 && blocked(s))return deny('billing_blocked')
        if (ticket.closed || device!==ticket.device || !who || who==='pilot105' && s.pilot105.version!==106 || who!==ticket.who ||
            !item || item.stopped106 || item.paths82 || !ticket.debit || ticket.debit!==item.debit || item.ready || item.seq!==ticket.seq ||
            item.imageSeq101===ticket.seq || item.reviewedSeq===ticket.seq || calendar.format(now)!==ticket.day) return
        if(item.until<=now)return deny('task_time')
        const delta=spent-ticket.hold+hold
        if(caps.migration101){
          if(s.migrationSpent101+delta>migrationLimit)return deny('trial_cost')
          s.migrationSpent101+=delta
        }
        const recent=(s.turn??[]).filter(ts=>ts>now-60000)
        if(recent.length>=12)return deny('minute_calls')
        if(item.nano+delta>(item.ceiling101??caps.taskNano??40000000))return deny('task_cost')
        if((item.advancedCalls??0)>=taskAdvanced)return deny('advanced_calls')
        for (const k of ['day','month']) {
          const totals=s[k]
          if (totals?.period!==ticket[k] || !totals[who]) return
          if (k==='month' && totals.nanoUsd+totals.heldNano+delta+shared(s,ticket.month)>caps.monthNano)return deny('monthly_cost')
          for (const row of [totals,totals[who]]) {
            if(row.turns>=caps[k+'Turns'])return deny(k==='day'?'day_calls':'month_calls')
            if(row.missing<1 || row.heldNano<ticket.hold)return
            row.turns++
            row.reviews=(row.reviews??0)+1
            row.advancedCalls=(row.advancedCalls??0)+1
            row.heldNano+=hold-ticket.hold
            row.nanoUsd+=spent
            if(caps.openai101)usage101(row,usage)
            row.input+=usage.input
            row.output+=usage.output
          }
        }
        if(caps.openai101)notice101(s.month,caps.monthNano,shared(s,s.month.period))
        s.turn=[...recent,now]
        item.nano+=delta
        item.advancedCalls=(item.advancedCalls??0)+1
        item.reviewedSeq=ticket.seq
        item.debit=randomBytes(16).toString('hex')
        return {...ticket,hold,review:true,debit:item.debit}
      }).catch(error=>{
        // Unknown persistence outcome. Never refund a reservation on speculation.
        ticket.closed=true
        throw error
      })
      if (next) ticket.closed=true
      return next
    },
    // Reservations are never refunded on timeout or restart. Accounting failure leaves "missing" visible.
    finish:async(ticket,info,binding)=>{
      if(ticket.closed)return false
      ticket.closed=true
      const release=await update((s,now)=>{
        const speech=ticket.route==='speech'
        const task=s.work?.[ticket.taskKey]
        if(speech ? !Number.isFinite(info.reportedChars) :
            !Number.isFinite(info.usd) || info.usd<0 ||
            ![info.input,info.output].every(n=>Number.isSafeInteger(n)&&n>=0)){
          if(!(ticket.read129 && task?.read129 || task?.late168?.final179) || !ticket.debit ||
             (ticket.interrupt?task.voiceDebits?.[ticket.seq]:task.debit)!==ticket.debit)return
          // A missing receipt is not a live request. Keep the debit for reconciliation.
          stopTask106(task)
          return false
        }
        if(!speech&&caps.openai101){
          if(Math.round(info.usd*1e9)>ticket.hold){
            // Preserve a reconciliation marker and inhibit all further charges.
            s.billingBlocked101=true
            s.excess101=(s.excess101??0)+Math.round(info.usd*1e9)-ticket.hold
            if(caps.migration101)s.migrationSpent101+=Math.round(info.usd*1e9)-ticket.hold
            return false
          }
          if(caps.migration101)s.migrationSpent101+=Math.round(info.usd*1e9)-ticket.hold
        }
        let current=identity(s,ticket.device,now)===ticket.who
        if(ticket.taskKey){
          if(!task || !ticket.debit) return
          if(ticket.interrupt) {
            if (task.voiceDebits?.[ticket.seq]!==ticket.debit) return
            delete task.voiceDebits[ticket.seq]
            if(task.late168?.seq===ticket.seq){
              // The command can already be in flight when the read ends.
              // Never release a correction, pause, consent or resume here.
              ticket.until=Math.min(ticket.until,task.late168.until)
              const final179=task.late168.final179
              delete task.late168
              current=current && ticket.plain168 && task.controls===ticket.seq && !task.ready && !task.next &&
                now<ticket.until && info.continueControl===false && !!binding && Object.keys(binding).length===1 &&
                (binding.cancel106===true || binding.status168===true || binding.unclear168===true)
              if(final179 && !current)stopTask106(task)
            }else current=current && (ticket.read129?task.voiceAllowed:task.voiceActive) && task.controls===ticket.seq &&
              (!ticket.revision179 || !!task.hybrid169)
          } else {
            if(task.seq!==ticket.seq || task.debit!==ticket.debit) return
            delete task.debit
          }
          current=current && !task.stopped106 && now<task.until
          if(ticket.read129 && (!task.read129 || info.continueControl!==false))current=false
          task.nano=task.nano-ticket.hold+Math.round(info.usd*1e9)
          if(ticket.corrected169 && info.continueControl!==false)current=false
          if(current && ticket.interrupt && task.hybrid169){
            const one=info.continueControl===false && binding && Object.keys(binding).length===1
            if(ticket.revision179){
              if(!one || !revise179(task,ticket,binding)){
                stopTask106(task)
                current=false
              }
            }else if(ticket.prompt169){
              if(!one || binding.decision106!==true)stopTask106(task)
            }else if(binding?.correct106){
              if(!one || !ticket.spoken169 || task.revision169 || !task.debit && task.next!==task.hybrid169){
                stopTask106(task)
              }else{
                task.revision169={key:ticket.spoken169}
                if(!task.debit)task.next=revisionKey169(ticket.taskKey,task.next,ticket.spoken169)
              }
            }
          }
          // A voice debit may predate the panel reservation. Reject its
          // confirmation both while the panel is in flight and after selection.
          if(ticket.interrupt && task.awaitCaption123 && binding?.decision106)current=false
          if(ticket.interrupt && task.pendingControl106?.caption123 && ticket.controlSeq106!==task.seq &&
              !binding?.cancel106 && !binding?.status106)current=false
          if(current && ticket.interrupt && task.debit && ticket.controlSeq106===task.seq &&
              task.awaitControl106?.seq===task.seq && task.awaitControl106.voice===ticket.seq &&
              info.continueControl===false && binding && Object.keys(binding).length===1 &&
              (binding.correct106===true || binding.pause106===true || binding.unclear168===true)){
            // The voice receipt won the race. Keep only the disposition, not
            // the words or an app key. No screen authority until settlement.
            task.awaitControl106.correct=binding.correct106===true
          }
          if(current && ticket.interrupt && !task.debit && task.pendingControl106 && ticket.controlSeq106===task.seq){
            const pending=task.pendingControl106
            // Only a status check keeps a caption question open.
            if(pending.caption123 ? !binding?.status106 : binding?.decision106 && !pending.invalid){
              task.voiceActive=false
              delete task.pendingControl106
            }else if(pending.next && !task.ready && !task.debit){
              // Only an unissued OWNER proposal can return to the same
              // non-image screen. Keep the original deadline, scope and seq.
              if(binding?.pause106 || binding?.unclear168)pending.invalid=true
              if(binding?.correct106 || pending.invalid && binding?.resume106){
                pending.invalid=true
                task.next=pending.next
                task.ready=true
              }
            }
          }
          // A voice cancellation can overtake a screen request on the other
          // slot. Keep pending debits for settlement, never release their steps.
          // A broad revocation requires a live ticket. It cannot stand in for
          // cancel106 during the late status/cancellation grace period.
          if(binding?.revoke172 && !ticket.broad172)current=false
          if(current && ticket.interrupt && (binding?.cancel106 || binding?.revoke172) &&
              (ticket.who==='development' || ticket.who==='pilot105' && s.pilot105.version===106)){
            stopTask106(task)
          }
          if(!ticket.interrupt){
            // Tighten once, on the validated planner result. Count initial
            // planning time and actual cost, including a settled first review.
            if(caps.openai101 && binding?.profile101!==undefined){
              const profile=profiles101[binding.profile101]
              if(!profile || !task.scope || ticket.seq!==0 || !Number.isSafeInteger(task.started101) ||
                 profile.steps>task.steps101 || !binding.app)current=false
              else {
                task.profile101=binding.profile101
                if(ticket.planning104 && binding.planning104===true)task.planning104=true
                task.ceiling101=Math.min(task.ceiling101,profile.nano)
                task.steps101=profile.steps
                task.until=Math.min(task.until,task.started101+profile.ms)
                ticket.until=Math.min(ticket.until,task.until)
                current=current && now<task.until && task.nano<=task.ceiling101
              }
            }
            // Only start → ask → flow or start → flow may continue without
            // a screen. No continuation can create control or voice authority.
            if(ticket.resume96!=='read' && !ticket.context93 && info.continueControl===true && (ticket.continuation || binding?.continuation!==undefined)) {
              const next=binding && continuationKey(ticket.taskKey,ticket.seq+1,binding)
              const allowed=ticket.seq===0 || ticket.continuation==='ask' && (
                ticket.seq===1 && binding?.continuation==='flow' ||
                caps.openai101 && !ticket.resume96 && ticket.seq<=5 && (binding?.continuation==='flow' ||
                  ticket.seq<5 && binding?.continuation==='ask' && binding.previous?.length===ticket.seq))
              if (!allowed || !ticket.tools71 || !next || binding.app!==undefined || binding.photo!==undefined) current=false
              if (current) {task.next=next;task.tools71=ticket.tools71}
            }
            const canContinue=!ticket.resume96 || (ticket.resume96==='select' && !!binding?.continuation) ||
              (ticket.resume96==='read' && ticket.seq===0 && !!binding?.app && !binding.photo)
            if(binding?.photo && (task.imageSeq101!==undefined || ticket.who==='pilot105' && !ticket.imageOffer106))current=false
            if(ticket.gesture127 && info.continueControl && !(ticket.imageOffer106 && binding?.photo))current=false
            task.ready=current && canContinue && !ticket.context93 && !ticket.caption123 && info.continueControl===true
            // Join at most the first plain command since this frame began.
            // If it already settled there is no second admission after done.
            const seq=ticket.voiceSeq168
            if(ticket.hybrid149 && current && info.continueControl===false && binding?.terminal168===true &&
                Object.keys(binding).length===1 && seq<=8 && !task.next &&
                ((task.controls??0)===seq-1 || task.controls===seq && task.voiceDebits?.[seq])){
              // Scribe may still be receiving the same person's question while
              // the read finishes. Only this status/cancel slot may wait for
              // the transcript. No open microphone, access or action renewal.
              const until=Math.min(task.until,now+(ticket.speaking170===true ? 12000 : 5000))
              if(!ticket.corrected169)task.late168={seq,until}
              else if(task.late168?.final179 && task.late168.seq===seq)
                task.late168.until=Math.min(until,task.late168.until)
              else {stopTask106(task);current=false}
            }else if(ticket.corrected169 && task.late168?.final179)stopTask106(task)
            // A proposed change ends screen planning. Only the existing voice
            // channel can remain open for the phone's confirmation prompt.
            delete task.pendingControl106
            if(ticket.caption123){
              // Terminal for the screen, even for a status or correction. No
              // return key, new voice entitlement, or renewed budget.
              delete task.awaitCaption123
              delete task.next
              task.voiceActive=Boolean(current && task.voiceActive && task.voiceAllowed &&
                binding?.caption123===true && info.continueControl===false)
              if(task.voiceActive)task.pendingControl106={caption123:true}
            }else if(current && binding?.proposal106 && ticket.controls106 && task.voiceActive){
              task.pendingControl106={next:ticket.controlReturn106}
              const prior=task.awaitControl106
              if(prior?.seq===ticket.seq && typeof prior.correct==='boolean'){
                task.pendingControl106.invalid=true
                if(prior.voice!==task.controls || info.continueControl!==false || !ticket.controlReturn106){
                  // A second intervention overtook this receipt. Never leave
                  // a stale question available for confirmation or resume.
                  stopTask106(task)
                  current=false
                }else if(prior.correct){
                  task.next=ticket.controlReturn106
                  task.ready=true
                }
              }
            }else task.voiceActive=Boolean(task.ready && binding?.app && task.voiceAllowed)
            delete task.awaitControl106
            if(task.ready && binding?.app)task.next=screenKey(ticket.taskKey,binding.app,binding.photo,ticket.imageOffer106,ticket.gesture127)
            if(task.hybrid169){
              // A correction may have settled while this request was in
              // flight. Only an ordinary continuation to the same app survives.
              if(!task.ready || task.next!==task.hybrid169){
                if((task.revision169 || task.paused179) && task.ready)stopTask106(task)
                delete task.revision169
                delete task.paused179
                delete task.hybrid169
              }else if(task.paused179){
                task.next=pausedKey179(ticket.taskKey,task)
              }else if(task.revision169){
                task.next=revisionKey169(ticket.taskKey,task.next,task.revision169.key)
              }
            }
          }
          // Join the two independently billed receipts in the same CAS.
          // Neither result alone grants a second screen. A transcription
          // finishing after done may still use the original first voice slot.
          if(ticket.read129 && current && task.read129 && ticket.seq===1){
            const pending=task.read129
            if(binding && Object.keys(binding).length===1){
              if(ticket.interrupt && binding.correct106===true)pending.correction=ticket.correction129
              if(!ticket.interrupt && binding.done129===true){
                pending.done=true
                if(!task.controls)pending.voiceUntil=Math.min(task.until,now+12000)
              }
            }
            if(pending.done && pending.correction){
              task.next=readKey129(ticket.taskKey,pending.appKey,pending.correction)
              task.ready=true
              delete pending.correction
              delete pending.done
            }
          }
          if(ticket.read129 && !task.ready && !task.debit && !task.voiceDebits?.[1] &&
              !task.read129?.voiceUntil)delete task.read129
        }
        for(const k of ['day','month']) {
          const totals=s[k]
          if(totals?.period!==ticket[k])continue
          for(const row of [totals,totals[ticket.who]]) {
            row.missing--
            if(speech)row.credits+=info.reportedChars
            else {if(caps.openai101)usage101(row,info);row.heldNano=(row.heldNano??0)-ticket.hold;row.input+=info.input;row.output+=info.output;row.nanoUsd+=Math.round(info.usd*1e9)}
          }
        }
        return current
      })
      return release && (ticket.until==null || clock()<ticket.until)
    }
  }
}
