export const profiles101=Object.freeze({
  simple:{ms:120000,steps:12,nano:40000000,goals:4,replans:2},
  standard:{ms:300000,steps:35,nano:100000000,goals:10,replans:3},
  complex:{ms:900000,steps:80,nano:400000000,goals:20,replans:5}
})
// Only server-observable structure is a routing hint. A model or arbitrary
// request parameter cannot grant time or money, or reset a previous task.
export function profile101(task,hold) {
  const count=new Set(task?.tools?.filter(x=>x.startsWith('app_'))).size
  if(count)return count>1?'complex':'standard'
  return hold>profiles101.standard.nano?'complex':
    task?.tools?.length>1||hold>profiles101.simple.nano?'standard':'simple'
}
// Only the already validated navigation result can narrow the original offer.
// Neither the route nor app names are retained in the billing ledger.
export function navigation101(task,route) {
  const separator=route.indexOf('|')
  const app=separator<0?route:route.slice(0,separator)
  const goals=separator<0?[{app}]:JSON.parse(route.slice(separator+1))
  const ceiling=profile101(task,0)
  if(!Array.isArray(goals) || !goals.length || goals.length>profiles101[ceiling].goals ||
     goals[0].app!==app || goals.some(g=>!task.tools.includes('app_'+g.app)))throw Error('navigation scope')
  const apps=new Set(goals.map(g=>g.app))
  const profile=apps.size>1||goals.length>profiles101.standard.goals?'complex':
    goals.length>1||task.tools.includes('control61')?'standard':'simple'
  return {app,profile101:profile}
}
// Reuse the same generation precondition as production. The control revision
// reads a different identity and cost namespace and can never issue, consume
// or revoke a production token. A conflicting update retries from a fresh read.
// Include the sibling meter in the same generation check. No sibling
// credentials or cost records are copied into the trial state on write.
export const otherMeter101=Symbol('migration meter')
export function migrationStore101(parent){
  return {
    async read(){
      const {value,generation}=await parent.read()
      const isolated=value.migration101??{}
      Object.defineProperty(isolated,otherMeter101,{value:{
        month:value.month?.openai101?value.month:undefined,billingBlocked101:value.billingBlocked101,
        // Stage voice debits on this CAS snapshot only. A 096 writer sees the
        // debit even though it predates the migration namespace.
        chargeVoice:(apply)=>apply(value)
      },configurable:true})
      return {value:isolated,generation:{outer:value,version:generation}}
    },
    write(v,g){return parent.write({...g.outer,migration101:v},g.version)}
  }
}
export function usage101(row,usage){
  for(const key of ['cached','written','reasoning','images']){
    const n=usage[key]
    if(Number.isSafeInteger(n)&&n>0)row[key]=(row[key]??0)+n
  }
}
export function notice101(row,budget,other=0){
  if(!budget)return
  const level=[100,90,75,50].find(n=>100*(row.nanoUsd+(row.heldNano??0)+other)>=budget*n)
  if(level && level>(row.warned101??0))row.warned101=level
}
