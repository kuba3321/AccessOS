import {createHash, randomBytes, randomInt, timingSafeEqual} from 'node:crypto'

const digest = key => createHash('sha256').update(key).digest('hex')
const matches = (a,b) => !!a && timingSafeEqual(Buffer.from(a,'hex'),Buffer.from(digest(b),'hex'))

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
export function ledger(store, caps, clock=Date.now) {
  if(caps.taskMs!==undefined&&(!Number.isInteger(caps.taskMs)||caps.taskMs<10000||caps.taskMs>600000))throw Error('task time')
  for (const key of ['dayTurns','monthTurns','dayChars','monthChars'])
    if(!Number.isSafeInteger(caps[key])||caps[key]<=0) throw Error('invalid cap')
  for(const key of ['taskSteps','taskNano','monthNano','voiceNano','charNano','secondNano']){
    if(caps[key]!=null&&(!Number.isSafeInteger(caps[key])||caps[key]<=0))throw Error('invalid budget')
  }
  const voiceCost=(r,chars,sec)=>((r.chars??0)+chars)*(caps.charNano??40000)+((r.audioSeconds??0)+sec)*(caps.secondNano??61112)
  async function update(change){
    for(let i=0;i<6;i++) {
      const {value,generation}=await store.read()
      const result=change(value,clock())
      if(result===undefined)return false
      if(await store.write(value,generation))return result
    }
    throw Error('contention')
  }
  const recipient=caps.recipient??'qwen-sg'
  const matchesPolicy=id=>(id??'qwen-sg')===recipient
  const identity=(s,device,now)=>device==='owner'?'owner':
    s.phone&&device===s.phone&&matchesPolicy(s.phoneRecipient)?'paired':
    s.probe?.expires>now&&device===s.probe.key&&matchesPolicy(s.probe.recipient)?'development':null
  return {
    active:ticket=>!!ticket && !ticket.closed && (ticket.until==null || clock()<ticket.until),
    invite:(development=false)=>update((s,now)=>{
      const pin=String(randomInt(100000000)).padStart(8,'0')
      s.invite={digest:digest(pin),expires:now+300000,attempts:5,development,recipient}
      return pin
    }),
    exchange:pin=>update((s,now)=>{
      if(!s.invite||!matchesPolicy(s.invite.recipient)||s.invite.expires<=now||!s.invite.attempts)return
      --s.invite.attempts
      if(!matches(s.invite.digest,pin))return false
      const development=s.invite.development
      delete s.invite
      const token=randomBytes(32).toString('base64url')
      if(development)s.probe={key:digest(token),expires:now+3600000,recipient}
      else {s.phone=digest(token);s.phoneRecipient=recipient}
      return token
    }),
    async authorize(key) {
      const {value}=await store.read()
      if(matchesPolicy(value.phoneRecipient)&&matches(value.phone,key))return value.phone
      return value.probe?.expires>clock()&&matchesPolicy(value.probe.recipient)&&matches(value.probe.key,key)?value.probe.key:false
    },
    reserveAudio:(device,seconds)=>update((s,now)=>{
      const who=identity(s,device,now)
      if(!who)return
      if(!Number.isSafeInteger(seconds)||seconds<=0||seconds>10)return
      const day=calendar.format(now)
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
    reserve:(device,route,chars,task=null,hold=0,screen,goal)=>update((s,now)=>{
      const who=identity(s,device,now)
      if(!who)return
      const day=calendar.format(now), month=day.slice(0,7)
      const bucket=route==='turn'?'turns':'chars'
      const cost=route==='turn'?1:chars
      if(!Number.isSafeInteger(hold)||hold<0||route==='turn'&&caps.monthNano&&!hold)return
      let taskKey,debit,until=who==='development'?s.probe.expires:undefined
      const interrupt=screen?.interrupt===true
      if(task){
        if(route!=='turn'||!/^[a-f0-9]{32}$/.test(task.id)||!Number.isInteger(task.seq)||task.seq<0||
          task.seq>(caps.taskSteps??8))return
        const work=s.work??={}
        for(const [key,item] of Object.entries(work))if(item.until<=now)delete work[key]
        taskKey=digest(device+':'+task.id)
        let item=work[taskKey]
        const grants=task.tools?.filter(t=>t.startsWith('app_'))??[]
        if(grants.length&&who!=='development')return
        if(interrupt){
          if(who!=='development'||!item?.voiceActive||task.seq!==(item.controls??0)+1||task.seq>8)return
          item.controls=task.seq
        }else if(!task.seq){
          if(item||Object.keys(work).length>=50)return
          item=work[taskKey]={seq:0,until:now+(caps.taskMs??150000),nano:0,voiceAllowed:Boolean(grants.length&&task.tools.includes('control61'))}
          if(grants.length)item.scope=digest(JSON.stringify([taskKey,grants,goal]))
        }else {
          if(!item||!item.ready||task.seq!==item.seq+1)return
          if(item.next || grants.length || screen?.app){
            if(!item.next||!screen?.app||!grants.includes('app_'+screen.app)||
              digest(JSON.stringify([taskKey,grants,goal]))!==item.scope||
              digest(taskKey+':'+screen.app+':'+Boolean(screen.image))!==item.next)return
            delete item.next
          }
        }
        if(item.nano+hold>(caps.taskNano??40000000))return
        item.nano+=hold
        // Bind settlement to one in-flight debit even after a lost CAS response
        // or a new task reusing the same id after expiry.
        debit=randomBytes(16).toString('hex')
        until=Math.min(until??Infinity,item.until)
        if(!interrupt){item.seq=task.seq;item.ready=false;item.debit=debit}
        else (item.voiceDebits??={})[task.seq]=debit
      }
      for(const [k,period] of [['day',day],['month',month]]) {
        if(s[k]?.period>period)return
        if(s[k]?.period!==period)s[k]=counter(period)
        const limit=caps[k+(route==='turn'?'Turns':'Chars')]
        const totals=s[k], user=totals[who]??=counter(period)
        if(k==='month'){
          if(route==='speech'&&voiceCost(totals,chars,0)>caps.voiceNano)return
          if(route==='turn'&&totals.nanoUsd+(totals.heldNano??0)+hold>caps.monthNano)return
        }
        if(totals[bucket]+cost>limit||user[bucket]+cost>limit)return
        for(const row of [totals,user]) {
          row[bucket]+=cost;row.missing++
          if(route==='turn'){
            const field=interrupt?'voiceCommands':task?.seq?'screenCalls':'tasks'
            row[field]=(row[field]??0)+1
            row.heldNano=(row.heldNano??0)+hold
          }
        }
      }
      const recent=(s[route]??[]).filter(ts=>ts>now-60000)
      if(recent.length>=(route==='turn'?12:48))return
      s[route]=[...recent,now]
      return {day,month,who,route,hold,taskKey,seq:task?.seq,interrupt,device,debit,until}
    }),
    // Replace a settled Fast hold atomically. This is a new billed model call,
    // never a new task, screen step, grant or dispatch. A CAS loser gets no work.
    async review(device,ticket,usage,hold) {
      if (!ticket?.taskKey || ticket.route!=='turn' || ticket.closed || ticket.review ||
          ticket.interrupt || !Number.isSafeInteger(hold) || hold<=0) return false
      const spent=Math.round(usage.usd*1e9)
      if (!Number.isFinite(usage.usd) || spent>ticket.hold ||
          ![spent,usage.input,usage.output].every(n=>Number.isSafeInteger(n)&&n>=0)) return false
      const next=await update((s,now)=>{
        const who=identity(s,device,now), item=s.work?.[ticket.taskKey]
        if (ticket.closed || device!==ticket.device || !who || who!==ticket.who ||
            !item || !ticket.debit || ticket.debit!==item.debit || item.ready || item.seq!==ticket.seq ||
            item.until<=now || item.reviewedSeq===ticket.seq || calendar.format(now)!==ticket.day) return
        const delta=spent-ticket.hold+hold
        const recent=(s.turn??[]).filter(ts=>ts>now-60000)
        if (recent.length>=12 || item.nano+delta>(caps.taskNano??40000000)) return
        for (const k of ['day','month']) {
          const totals=s[k]
          if (totals?.period!==ticket[k] || !totals[who]) return
          if (k==='month' && totals.nanoUsd+totals.heldNano+delta>caps.monthNano) return
          for (const row of [totals,totals[who]]) {
            if (row.turns>=caps[k+'Turns'] || row.missing<1 || row.heldNano<ticket.hold) return
            row.turns++
            row.reviews=(row.reviews??0)+1
            row.heldNano+=hold-ticket.hold
            row.nanoUsd+=spent
            row.input+=usage.input
            row.output+=usage.output
          }
        }
        s.turn=[...recent,now]
        item.nano+=delta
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
        if(speech ? !Number.isFinite(info.reportedChars) :
            !Number.isFinite(info.usd) || info.usd<0 ||
            ![info.input,info.output].every(n=>Number.isSafeInteger(n)&&n>=0))return
        const task=s.work?.[ticket.taskKey]
        let current=identity(s,ticket.device,now)===ticket.who
        if(ticket.taskKey){
          if(!task || !ticket.debit) return
          if(ticket.interrupt) {
            if (task.voiceDebits?.[ticket.seq]!==ticket.debit) return
            delete task.voiceDebits[ticket.seq]
            current=current && task.voiceActive && task.controls===ticket.seq
          } else {
            if(task.seq!==ticket.seq || task.debit!==ticket.debit) return
            delete task.debit
          }
          current=current && now<task.until
          task.nano=task.nano-ticket.hold+Math.round(info.usd*1e9)
          if(!ticket.interrupt){
            task.ready=current && info.continueControl===true
            task.voiceActive=Boolean(task.ready && binding?.app && task.voiceAllowed)
            if(task.ready && binding?.app)task.next=digest(ticket.taskKey+':'+binding.app+':'+Boolean(binding.photo))
          }
        }
        for(const k of ['day','month']) {
          const totals=s[k]
          if(totals?.period!==ticket[k])continue
          for(const row of [totals,totals[ticket.who]]) {
            row.missing--
            if(speech)row.credits+=info.reportedChars
            else {row.heldNano=(row.heldNano??0)-ticket.hold;row.input+=info.input;row.output+=info.output;row.nanoUsd+=Math.round(info.usd*1e9)}
          }
        }
        return current
      })
      return release && (ticket.until==null || clock()<ticket.until)
    }
  }
}