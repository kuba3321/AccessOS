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
  for (const key of ['dayTurns','monthTurns','dayChars','monthChars'])
    if(!Number.isSafeInteger(caps[key])||caps[key]<=0) throw Error('invalid cap')
  async function update(change){
    for(let i=0;i<6;i++) {
      const {value,generation}=await store.read()
      const result=change(value,clock())
      if(result===undefined)return false
      if(await store.write(value,generation))return result
    }
    throw Error('contention')
  }
  return {
    invite:()=>update((s,now)=>{
      const pin=String(randomInt(100000000)).padStart(8,'0')
      s.invite={digest:digest(pin),expires:now+300000,attempts:5}
      return pin
    }),
    exchange:pin=>update((s,now)=>{
      if(!s.invite||s.invite.expires<=now||!s.invite.attempts)return
      --s.invite.attempts
      if(!matches(s.invite.digest,pin))return false
      delete s.invite
      const token=randomBytes(32).toString('base64url')
      s.phone=digest(token)
      return token
    }),
    async authorize(key) {
      const {value}=await store.read()
      return matches(value.phone,key) ? value.phone : false
    },
    reserveAudio:(device,seconds)=>update((s,now)=>{
      if(device!=='owner'&&(!s.phone||s.phone!==device))return
      if(!Number.isSafeInteger(seconds)||seconds<=0||seconds>10)return
      const day=calendar.format(now)
      for(const [k,period] of [['day',day],['month',day.slice(0,7)]]){
        if(s[k]?.period>period)return
        if(s[k]?.period!==period)s[k]=counter(period)
        const limit=caps[k+'Audio']
        const totals=s[k], user=totals[device==='owner'?'owner':'paired']??=counter(period)
        for(const row of [totals,user]){
          const next=(row.audioSeconds??0)+seconds
          if(!Number.isSafeInteger(limit)||!Number.isSafeInteger(next)||next>limit)return
          row.audioSeconds=next
        }
      }
      return true
    }),
    reserve:(device,route,chars)=>update((s,now)=>{
      if(device!=='owner'&&(!s.phone||s.phone!==device))return
      const day=calendar.format(now), month=day.slice(0,7)
      const who=device==='owner'?'owner':'paired'
      const bucket=route==='turn'?'turns':'chars'
      const cost=route==='turn'?1:chars
      for(const [k,period] of [['day',day],['month',month]]) {
        if(s[k]?.period>period)return
        if(s[k]?.period!==period)s[k]=counter(period)
        const limit=caps[k+(route==='turn'?'Turns':'Chars')]
        const totals=s[k], user=totals[who]??=counter(period)
        if(totals[bucket]+cost>limit||user[bucket]+cost>limit)return
        for(const row of [totals,user]) {row[bucket]+=cost;row.missing++}
      }
      const recent=(s[route]??[]).filter(ts=>ts>now-60000)
      if(recent.length>=(route==='turn'?12:48))return
      s[route]=[...recent,now]
      return {day,month,who,route}
    }),
    // Reservations are never refunded on timeout or restart. Accounting failure leaves "missing" visible.
    finish:(ticket,info)=>{
      if(ticket.closed)return false
      ticket.closed=true
      return update(s=>{
      const speech=ticket.route==='speech'
      if(speech?!Number.isFinite(info.reportedChars):!Number.isFinite(info.usd))return
      for(const k of ['day','month']) {
        const totals=s[k]
        if(totals?.period!==ticket[k])continue
        for(const row of [totals,totals[ticket.who]]) {
          row.missing--
          if(speech)row.credits+=info.reportedChars
          else {row.input+=info.input;row.output+=info.output;row.nanoUsd+=Math.round(info.usd*1e9)}
        }
      }
      return true
      })
    }
  }
}