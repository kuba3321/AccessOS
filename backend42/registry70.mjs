import { isDeepStrictEqual } from 'node:util'
import { fields } from './qwen.mjs'

// Only server code can register a tool. A provider, package label or handset
// grant can never supply an executable descriptor or its trust policy.
const definitions = new Map()
const resultFields = {
  navigate:'app', step:'step', daily:'task', voice:'id', plan:'steps',
  bundle:'steps', say:'text', review:'reason', end:null, refuse:null, resume:null, control:null
}
function register(ids, method, result, permission, risk, confirmation, verification, limits) {
  if (!Object.hasOwn(resultFields,result)) throw Error('unknown tool result')
  for (const id of ids.split(' ')) {
    if (definitions.has(id)) throw Error('duplicate tool definition')
    definitions.set(id, {method,result,permission,risk,confirmation,verification,limits})
  }
}

register('calculate shift_clock shift_date','compute','say','conversation','low','none','exact-computation',
  'Tylko dane rozmowy, bez odczytu telefonu.')
register('give_advice','speech','say','conversation','low','none','validated-speech',
  'Porada bez wykonania, bez sekretów.')
register('choose_voice','session','voice','voice-catalog','preference','explicit-request','read-back',
  'Tylko dostępny głos.')
register('resume_reading','session','resume','bookmark','private','explicit-request','bookmark',
  'Bieżąca zakładka telefonu.')
register('end_conversation','session','end','session','low','explicit-request','stopped',
  'Tylko bieżąca rozmowa.')
register('refuse','session','refuse','none','low','none','no-dispatch',
  'Brak uprawnienia lub bezpiecznego źródła.')
register('request_review','planner','review','server-review','low','none','review-budget',
  'Tylko ponowna analiza, bez wykonania.')

register('read_phone','api','plan','android-source','private','local-read','fresh-or-saved-reading',
  'Wartości pozostają na telefonie.')
register('read_sequence','api','bundle','each-source','private','local-read','each-reading',
  '2–4 różne odczyty, osobne zgody źródeł.')
register('notifications','api','daily','notification-listener','private','local-read','active-notices',
  'Tylko aktywne powiadomienia.')
register('agenda','api','daily','calendar-read','private','local-read','calendar-instances',
  'Plan jednego dnia.')
register('gmail_read','api','daily','gmail-test-readonly','private','local-read','account-and-subject',
  'Tylko odczyt skrzynki testowej.')
register('proposal','api','daily','review-on-phone','write','confirm-exact','read-back-or-handoff',
  'Propozycja bez gwarancji zapisu.')

register('android_control','android','control','practice-opt-in','navigate','scope','signed-window',
  'Tylko testowa Pracownia.')
register('use_android plan_android','android','navigate','app-opt-in','navigate','scope','active-app',
  'Tylko aplikacje z oferty.')
register('open','android','step','app-opt-in','navigate','scope','active-app',
  'Tylko zmiana na wskazaną aplikację.')
register('back home','android','step','window-navigation','navigate','scope','new-window',
  'Bez cofania skutków.')
register('wait','android','step','active-window','low','none','fresh-view',
  'Czekanie nie potwierdza efektu.')
register('defer','planner','step','independent-goal','low','none','pending-goal',
  'Odroczony podcel pozostaje otwarty.')
register('abort','planner','step','none','low','none','stopped',
  'Zakończ bez zgadywania.')
register('click long','tree','step','visible-control','navigate','device-policy','fresh-view',
  'Tylko oferowany węzeł, bez powtórki.')
register('scroll up down left right','tree','step','can-scroll','navigate','scope','fresh-view',
  'W granicach widoku.')
register('set_text','tree','step','empty-offline-field','write','confirm-exact','editor-value',
  'Dosłowny fragment polecenia, bez wysyłki.')
register('progress','tree','step','editable-range','write','confirm-exact','slider-value',
  'Wartość w zakresie kontrolki.')
register('toggle','tree','step','visible-switch','write','confirm-exact','checked-state',
  'Sprawdź stan przed zmianą.')
register('done','tree','step','visible-text','private','local-read','fresh-label',
  'Węzeł z odpowiedzią.')
register('vision','image','step','image-opt-in','private','scope','masked-window',
  'Wyłącznie dopuszczone okno testowe.')
register('read_image','image/ocr','step','image-opt-in','private','scope','fresh-region',
  'Sam OCR nie uzasadnia kolejnej akcji.')
register('read_chart','image','step','image-opt-in','private','scope','bar-heights',
  'Wysokość słupków, bez domyślnych jednostek.')
register('tap swipe_up swipe_down swipe_left swipe_right','gesture','step','visual-control','navigate','confirm-exact','fresh-region-and-view',
  'Jeden ruch w sprawdzonym obszarze.')
register('drag_slider','gesture','step','visual-control','write','confirm-exact','thumb-position',
  'Położenie uchwytu, bez domyślnych jednostek.')

register('cancel pause status correct unclear','voice','step','active-task','low','none','task-state',
  'Tylko sterowanie bieżącym zadaniem.')
register('resume','voice','step','paused-task','navigate','explicit-request','new-observation',
  'Osobne wznowienie po odczycie korekty.')
register('confirm','voice','step','pending-action','write','confirm-exact','pending-action-match',
  'Jedna operacja, bez echa i nakładania mowy.')
register('reject','voice','step','pending-action','low','none','pending-action-dropped',
  'Bez wykonania oczekującej czynności.')

export const phoneSteps70 = Object.freeze(['now','first','last'].flatMap(when => fields.map(field => when + '.' + field)))
export function dailyGranted70(input,id) {
  if (input.screen || definitions.get(id)?.result !== 'daily') return false
  const granted = input.task ? input.task.seq === 0 && input.task.tools.includes(id) : input.daily === true
  return granted && (id !== 'gmail_read' || Date.now() < Date.parse('2027-01-31T23:00:00Z'))
}

export function sequenceSteps70(input) {
  if (input.agent70 !== true || input.task?.seq !== 0 || input.screen) return []
  return [...phoneSteps70,
    ...(dailyGranted70(input,'agenda') ? ['agenda.today','agenda.tomorrow','agenda.after_tomorrow'] : []),
    ...(dailyGranted70(input,'notifications') ? ['notifications.all','notifications.important',
      ...(input.noMissed70?[]:['notifications.calls'])] : [])]
}

const subset = (list,granted) => Array.isArray(list) && list.length > 0 && list.every(id => granted.includes(id))
function allowed(input,dynamic,id,parameters) {
  // The trusted planner alone adds request_review to the first attempt.
  if (id === 'request_review') return !input.screen?.interrupt &&
    subset(parameters.properties.reason?.enum,['complexity','uncertain','obstacle'])
  const result = definitions.get(id).result
  if (input.screen || ['step','navigate','control'].includes(result)) {
    const current = dynamic.find(t => t.function.name === id)
    return !!current && isDeepStrictEqual(parameters,current.function.parameters)
  }
  if (result === 'daily') return dailyGranted70(input,id) &&
    !(id==='notifications' && input.noMissed70 && parameters.properties.mode.enum.includes('calls'))
  const props = parameters.properties
  if (id === 'resume_reading') return input.canResume === true
  if (id === 'choose_voice') return subset(props.id?.enum,input.voices ?? [])
  if (id === 'read_phone') return subset(props.steps?.items?.enum,phoneSteps70)
  if (id === 'read_sequence') {
    const s = props.steps
    return s?.minItems === 2 && s.maxItems === 4 && s.uniqueItems === true &&
      subset(s.items?.enum,sequenceSteps70(input))
  }
  return ['calculate','shift_date','shift_clock','give_advice','end_conversation','refuse'].includes(id)
}

export function describe70(tools,input,dynamic) {
  const ids = new Set()
  return tools.map(schema => {
    const {name:id,description,parameters} = schema.function
    const policy = definitions.get(id)
    if (schema.type !== 'function' || !policy) throw Error('unknown tool')
    if (ids.has(id)) throw Error('duplicate tool')
    ids.add(id)
    const type = policy.result
    const available = !input || allowed(input,dynamic,id,parameters)
    return {id,description,parameters,...policy,result:{type,field:resultFields[type]},
      cancel:'invalidate-before-dispatch',available,schema}
  })
}

const legend = ' W nawiasach podano metodę, wymagany dostęp, ryzyko, potwierdzenie i sposób sprawdzenia. ' +
  'Wybieraj tylko z bieżącej oferty. Zgodę i STOP sprawdza telefon.'
const strategy = ' Dobierz metodę do całego celu, jakości dowodu, zakresu danych i ryzyka. ' +
  'Preferuj wiarygodne bezpośrednie API. Rozważ MCP tylko z osobnym zatwierdzeniem i w aktualnej ofercie. ' +
  'W aplikacji najpierw użyj drzewa dostępności. Obraz i OCR uzupełniają braki. Gest to ostatnia możliwość. ' +
  'Po braku postępu oceń świeży stan i zmień metodę w granicach zgody. Nie ponawiaj niepewnej akcji ' +
  'ani nie obchodź odmowy. Gdy brak bezpiecznej drogi, przerwij.'

function freezeSchema(value) {
  if (value && typeof value === 'object' && !Object.isFrozen(value)) {
    Object.freeze(value)
    for (const child of Object.values(value)) freezeSchema(child)
  }
  return value
}

// Order only authorized alternatives. Ranking is a preference, never a new
// permission, a forced tool choice or a classification of the user's wording.
function priority70(row,stalled) {
  if (row.risk==='write' || row.method==='gesture') return 6
  if (row.method==='compute' || row.method==='api' || row.verification==='fresh-label') return 0
  if (stalled && ['image','image/ocr'].includes(row.method)) return 1
  if (stalled && row.id==='defer') return 2
  if (['tree','android'].includes(row.method)) return 3
  if (['image','image/ocr'].includes(row.method)) return 4
  return 5
}

export function present70(input,body,rows) {
  const [system,...rest] = body.messages
  if (system?.role !== 'system' || typeof system.content !== 'string') throw Error('missing system rules')
  const permitted = rows.filter(row => row.available)
  const stalled = input.agent70 && input.progress70?.blocked===1
  if (input.agent70 && !input.screen?.interrupt)
    permitted.sort((a,b)=>priority70(a,stalled)-priority70(b,stalled))
  const tools = permitted.map(row => {
    const {id:name,parameters,method,permission,risk,confirmation,verification,limits} = row
    const description = row.description + ' (' + [method,permission,risk,confirmation,verification].join(', ') + ') ' + limits
    return {type:'function',function:{name,description,parameters}}
  })
  if (!tools.length) throw Error('empty tool offer')
  const content = system.content + legend + (input.screen?.interrupt ? '' : strategy) +
    (stalled ? ' Brak potwierdzonego postępu. Najpierw szukaj dowodu na aktualnym ekranie. Gdy go brakuje, rozważ inny dostępny odczyt lub odłożenie podcelu. Nie powtarzaj ruchu.' : '')
  // Keep the offer independent of any subsequent mutations to the candidates.
  return Object.freeze({...body,messages:[{...system,content},...rest],tools:freezeSchema(structuredClone(tools))})
}

// All numeric fields in the current contracts are lexical integers. Count
// object keys before and after parsing, including nested and escaped names.
function parseArguments(raw) {
  if (typeof raw !== 'string') throw Error('arguments')
  let keys = 0
  const parsed = JSON.parse(raw,(_,value) => {
    if (value && typeof value === 'object' && !Array.isArray(value)) keys += Object.keys(value).length
    return value
  })
  const structure = raw.replace(/"(?:[^"\\]|\\.)*"/g,'')
  if (structure.split(':').length !== keys + 1 || /[eE.]/.test(structure)) throw Error('arguments')
  return parsed
}

// The schema subset produced by tool(), including nested plans. Domain checks
// (e.g. dependencies, dates and rectangle geometry) stay in their decoders.
function accepts(spec,value,skipTextLimit = false) {
  if (spec.enum && !spec.enum.includes(value)) return false
  switch (spec.type) {
    case 'object': {
      if (!value || typeof value !== 'object' || Array.isArray(value) || spec.additionalProperties !== false) return false
      return Object.keys(value).length === spec.required.length && spec.required.every(key =>
        Object.hasOwn(value,key) && accepts(spec.properties[key],value[key],skipTextLimit))
    }
    case 'array':
      return Array.isArray(value) && value.length >= (spec.minItems ?? 0) && value.length <= (spec.maxItems ?? Infinity) &&
        (!spec.uniqueItems || new Set(value).size === value.length) && value.every(item => accepts(spec.items,item,skipTextLimit))
    case 'integer':
      return Number.isSafeInteger(value) && value >= (spec.minimum ?? -Infinity) && value <= (spec.maximum ?? Infinity)
    case 'string':
      return typeof value === 'string' && (skipTextLimit || value.length <= (spec.maxLength ?? Infinity)) &&
        (!spec.pattern || new RegExp(spec.pattern).test(value))
    default: return false
  }
}

export function assertOffered70(body,call) {
  const spec = body.tools.find(t => t.type === 'function' && t.function.name === call?.name)?.function
  const policy = definitions.get(call?.name)
  if (!spec || !policy) throw Error('unavailable tool')
  let args
  try {
    args = parseArguments(call.args)
  } catch {
    if (policy.method === 'compute') return false
    // Never propagate JSON parser excerpts from a proposed call.
    throw Error('invalid tool arguments')
  }
  if (accepts(spec.parameters,args)) return true
  // False is reserved for the existing spoken refusal contract. Other schema
  // violations abort generation without speech or a dispatch to the device.
  if (policy.method === 'compute' || (call.name === 'give_advice' && accepts(spec.parameters,args,true))) return false
  throw Error('invalid tool arguments')
}
