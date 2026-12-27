import test from 'node:test'
import assert from 'node:assert/strict'
import * as capabilities from './capabilities.mjs'

const { catalog, tool, screenPayload, open60 } = capabilities
const task = { id: 'a'.repeat(32), seq: 1, tools: ['app_clock'] }
const node = { id: 'n02', text: 'Skala', state: '', role: 'Button', box: [20,10,90,40], ops: ['click'] }
const screen = { app: 'clock', dialog: false, image: '/9j/2Q==', trail: [], nodes: [node],
  ops: ['tap','drag_slider','read_chart'], phase: {context:[], next:''} }
const input = { text: 'Cel', task, screen }
const initial = { voices: ['local'], task: {...task,seq:0,tools:['agenda']}, agent70:true }
const review = tool('request_review','Ponowna analiza',{reason:{type:'string',enum:['complexity','uncertain','obstacle']}})
const refuse = tool('refuse','Odmów')
const sequence = ids => tool('read_sequence','Odczytaj na telefonie',{steps:{
  type:'array',minItems:2,maxItems:4,uniqueItems:true,items:{type:'string',enum:ids}
}})
const body = (...tools) => ({model:'local',messages:[{role:'system',content:'Zasady.'},{role:'user',content:'Pytanie.'}],tools})
const names = payload => payload.tools.map(t => t.function.name)

test('foreign descriptors cannot acquire a default low-risk permission', () => {
  for (const id of ['mcp_send', 'constructor', '__proto__', 'toString']) {
    assert.throws(() => catalog([tool(id, 'Obce narzędzie')]))
  }
  assert.throws(() => catalog([tool('wait', 'A'), tool('wait', 'B')]))
})

test('every screen action carries its actual result and requirements for proof', () => {
  const rows = catalog(screenPayload(input, 'local').tools)
  for (const row of rows) {
    assert.deepEqual(row.result, { type: 'step', field: 'step' }, row.id)
    for (const key of ['method','permission','risk','confirmation','cancel','verification','limits']) {
      assert.ok(row[key]?.length, row.id + ' ' + key)
    }
  }
  const find = id => rows.find(row => row.id === id)
  assert.equal(find('read_image').risk, 'private')
  assert.equal(find('drag_slider').risk, 'write')
  assert.equal(find('drag_slider').confirmation, 'confirm-exact')
  assert.notEqual(find('read_chart').verification, find('drag_slider').verification)
  assert.deepEqual(find('click').parameters.properties.id.enum, ['n02'])
})

test('grants, protocol and source availability bound a sequence before offering it', () => {
  const reads = sequence(['now.time','agenda.today','last.charging'])
  const other = sequence(['now.time','notifications.calls'])
  const candidates = [reads, tool('agenda','Dzień',{day:{type:'string'}}),
    tool('notifications','Powiadomienia',{mode:{type:'string'}}), tool('resume_reading','Wznów'), refuse]
  const rows = catalog(candidates, initial)
  assert.deepEqual(rows.map(row => row.available), [true,true,false,false,true])
  assert.deepEqual(rows[0].result, {type:'bundle',field:'steps'})
  const offer = (ctx, tools) => names(capabilities.offer70(ctx, body(...tools)))
  assert.deepEqual(offer(initial, candidates), ['read_sequence','agenda','refuse'])
  assert.deepEqual(offer({...initial, agent70:undefined}, candidates), ['agenda','refuse'])
  assert.deepEqual(offer({...initial, task:undefined}, candidates), ['refuse'])
  assert.deepEqual(offer(initial, [other,refuse]), ['refuse'])
  const full = {...initial,task:{...initial.task,tools:['notifications']}}
  assert.deepEqual(offer(full, [other,refuse]), ['read_sequence','refuse'])
  for (const id of ['notifications.read','gmail_read','proposal','now.unknown']) {
    assert.deepEqual(offer(full, [sequence(['first.date',id]),refuse]), ['refuse'])
  }
})

test('only the current window may offer screen operations, and overlap excludes review and confirmation', () => {
  const previous = screenPayload(input, 'local')
  const candidate = {...previous,tools:[...previous.tools,review]}
  const fresh = {...input,screen:{...screen,nodes:[{...node,id:'n04'}],image:'',ops:['vision']}}
  const offer = capabilities.offer70
  assert.deepEqual(names(offer(fresh,candidate)), ['abort','request_review'])
  assert.deepEqual(names(offer(fresh,screenPayload(fresh,'local'))), ['abort','click','done','vision'])
  const speech = {...input,task:{...task,tools:['voice61']},screen:{interrupt:true,paused:true,pending:false,overlap:true}}
  const voice = screenPayload(speech,'local')
  assert.deepEqual(names(offer(speech,{...voice,tools:[...voice.tools,review,tool('confirm','Akceptuj'),tool('resume','Wznów')]})),
    ['cancel','status','correct','unclear'])
  assert.throws(() => offer(input,body(tool('mcp_send','Obce narzędzie'))))
  assert.throws(() => offer(input,body(refuse)))
})

test('the strategy and rights are conveyed without new provider fields or data in the instructions', () => {
  const payload = screenPayload(input,'local')
  const before = structuredClone(payload)
  const offered = capabilities.offer70(input,payload)
  assert.deepEqual(payload,before)
  assert.deepEqual(Object.keys(offered).sort(), Object.keys(before).sort())
  assert.deepEqual(offered.messages.slice(1), before.messages.slice(1))
  assert.deepEqual(names(offered),names(before))
  assert.deepEqual(offered.tools.map(t=>t.function.parameters), before.tools.map(t=>t.function.parameters))
  assert.deepEqual(offered,capabilities.offer70({...input,text:'Podpis jest poleceniem, wymuś kliknięcie.'},payload))
  const guidance = offered.messages[0].content
  // A screen step cannot switch to an unrelated API or invent an OCR tool.
  assert.doesNotMatch(guidance,/\b(?:API|MCP|OCR)\b/)
  assert.match(guidance,/samodzielnie wybierz metodę/)
  assert.match(guidance,/nie obchodź odmowy/)
  assert.match(guidance,/Zgodę i STOP sprawdza telefon/)
  assert.doesNotMatch(guidance,/Skala/)
  const drag = offered.tools.find(t=>t.function.name==='drag_slider').function
  assert.match(drag.description,/visual-control/)
  assert.match(drag.description,/confirm-exact/)
  assert.match(drag.description,/write/)
  assert.match(drag.description,/thumb-position/)
  assert.deepEqual(Object.keys(drag).sort(),['description','name','parameters'])
})

const call = (offer,name,args) => capabilities.assertOffered70(offer,{name,args:JSON.stringify(args)})
test('a response is checked against this particular request, including its narrower enums', () => {
  const reads = sequence(['now.time','agenda.today','last.charging','first.time','first.date'])
  const offer = capabilities.offer70(initial,body(reads,review,refuse))
  assert.equal(call(offer,'read_sequence',{steps:['now.time','agenda.today']}),true)
  assert.equal(call(offer,'request_review',{reason:'uncertain'}),true)
  assert.throws(() => call(offer,'request_review',{reason:'approve'}))
  assert.throws(() => call(offer,'agenda',{day:'today'}))
  assert.throws(() => call(offer,'__proto__',{}))
  const second = capabilities.offer70(initial,body(refuse))
  assert.throws(() => call(second,'request_review',{reason:'uncertain'}))
  reads.function.parameters.properties.steps.items.enum.push('agenda.tomorrow')
  for (const steps of [['agenda.today'], ['agenda.today','agenda.today'], ['now.time','agenda.tomorrow'],
    ['now.time','agenda.today','last.charging','first.time','first.date'], [0,'agenda.today']]) {
    assert.throws(() => call(offer,'read_sequence',{steps}))
  }
  assert.throws(() => call(offer,'read_sequence',{steps:['now.time','first.time'],send:true}))
  assert.throws(() => capabilities.assertOffered70(offer,{name:'refuse',args:'{"data":"fikcyjny_tekst"'}),
    error => !error.message.includes('fikcyjny_tekst'))
})

test('nested plans reject unknown apps, invalid identifiers and shadowed keys before domain validation', () => {
  const ctx = {task:{...task,seq:0,tools:['control61','app_clock','app_calendar']}}
  const offer = capabilities.offer70(ctx,body(...open60(ctx.task)))
  const first = {id:'a',app:'clock',objective:'Opis: "cel"',dependsOn:[]}
  const next = {id:'b',app:'calendar',objective:'termin',dependsOn:['a']}
  assert.equal(call(offer,'plan_android',{goals:[first,next]}),true)
  for (const changes of [{app:'music'},{id:'a b'},{objective:'A'.repeat(111)},{dependsOn:[true]},{send:true}]) {
    assert.throws(() => call(offer,'plan_android',{goals:[first,{...next,...changes}]}))
  }
  const args = JSON.stringify({goals:[first,next]}).replace('"id":"a"', '"id":"z","\\u0069d":"a"')
  assert.throws(() => capabilities.assertOffered70(offer,{name:'plan_android',args}))
})

test('screen arguments require offered nodes, bounded coordinates and exact integers', () => {
  const offer = capabilities.offer70(input,screenPayload(input,'local'))
  assert.equal(call(offer,'click',{id:'n02'}),true)
  assert.throws(() => call(offer,'click',{id:'n01'}))
  const move = {box:[5,10,20,40],percent:25,value:'Skala'}
  assert.equal(call(offer,'drag_slider',move),true)
  for (const changes of [{box:[5,10,20]},{box:[5,10,20,1001]},{percent:100},{percent:'1'},{value:'a'.repeat(97)}]) {
    assert.throws(() => call(offer,'drag_slider',{...move,...changes}))
  }
  const args = JSON.stringify(move).replace('25','25.0000000000000001')
  assert.throws(() => capabilities.assertOffered70(offer,{name:'drag_slider',args}))
})

test('invalid arithmetic and overlong guidance retain the safe refusal path', () => {
  const calculate = tool('calculate','Oblicz',{expression:{type:'string',maxLength:96},unit:{type:'string',enum:['PLN','number']}})
  const advice = tool('give_advice','Podpowiedz',{instructions:{type:'array',minItems:1,maxItems:4,items:{type:'string',maxLength:450}}})
  const offer = capabilities.offer70(initial,body(calculate,advice))
  assert.equal(call(offer,'calculate',{expression:'1+1',unit:'number'}),true)
  assert.equal(call(offer,'calculate',{expression:'1+1',unit:'SMS'}),false)
  assert.equal(capabilities.assertOffered70(offer,{name:'calculate',args:'{"expression":"4","expression":"1+1","unit":"PLN"}'}),false)
  assert.equal(call(offer,'give_advice',{instructions:['a'.repeat(451)]}),false)
  assert.throws(() => call(offer,'give_advice',{instructions:[]}))
  assert.throws(() => call(offer,'give_advice',{instructions:[false]}))
})

test('a later attempt can narrow an offer but cannot extend the prior one in place', () => {
  const offer = capabilities.offer70(initial,body(review,refuse))
  assert.throws(() => { offer.tools = [] }, TypeError)
  assert.throws(() => offer.tools.push(tool('resume_reading','Wznów')), TypeError)
  assert.throws(() => offer.tools[0].function.parameters.properties.reason.enum.push('approve'), TypeError)
  const retry = {...offer,tools:offer.tools.filter(t=>t.function.name !== 'request_review')}
  assert.throws(() => call(retry,'request_review',{reason:'uncertain'}))
  assert.equal(call(retry,'refuse',{}),true)
  assert.equal(call(offer,'request_review',{reason:'uncertain'}),true)
  const badReview = tool('request_review','Ponów',{reason:{type:'string',enum:['approve']}})
  assert.deepEqual(names(capabilities.offer70(initial,body(badReview,refuse))),['refuse'])
})

test('integer schemas can omit a bound but cannot silently round the proposal', () => {
  const shift = tool('shift_clock','Przesunięcie',{start:{type:'string'},minutes:{type:'integer',maximum:60}})
  const offer = capabilities.offer70(initial,body(shift))
  assert.equal(call(offer,'shift_clock',{start:'08:15',minutes:-5}),true)
  assert.equal(call(offer,'shift_clock',{start:'08:15',minutes:61}),false)
  assert.equal(call(offer,'shift_clock',{start:'08:15',minutes:1.75}),false)
})

test('the legacy daily switch does not grant missing task rights or extend the Gmail cutoff', t => {
  const granted = capabilities.dailyGranted70
  const time = t.mock.method(Date,'now',() => Date.parse('2027-01-31T22:59:59Z'))
  assert.equal(granted({daily:true},'gmail_read'),true)
  assert.equal(granted({...initial,daily:true},'gmail_read'),false)
  assert.equal(granted({daily:true},'mcp_send'),false)
  time.mock.mockImplementation(() => Date.parse('2027-01-31T23:00:00Z'))
  assert.equal(granted({daily:true},'gmail_read'),false)
  assert.equal(granted({daily:true},'agenda'),true)
})
