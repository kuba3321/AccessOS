import { strict as assert } from 'node:assert'
import { test } from 'node:test'
import { prepare70, qwenPlan } from './plan.mjs'
import { validTask } from './capabilities.mjs'

const task = { id: 'a'.repeat(32), seq: 0, tools: ['contact_lookup'] }
const input = { text:'Znajdź numer do Ireny Lis.', voices:['local'], agent70:true, history:[], task, features101:true }
const has = i => prepare70(i).tools.some(t => t.function.name === 'contact_lookup')
test('the first negotiated turn may select a local contact name only', async () => {
  assert.ok(validTask(task,undefined,true))
  assert.ok(!validTask(task,undefined,false))
  assert.ok(!validTask({...task,tools:task.tools.concat('gmail_mcp')},undefined,true))
  assert.ok(has(input))
  assert.ok(!has({...input,task:undefined,daily:true}))
  assert.ok(!has({...input,task:{...task,tools:[]}}))
  assert.deepEqual(await fixturePlan(input, 'contact_lookup', {query:'Irena Lis'}),
    [{type:'daily', task:'contact|lookup|0|Irena Lis'}])
  for (const query of ['a','kot|send','a123','\nImię','A'.repeat(81),'abc@x.net','555 123 000']) {
    await assert.rejects(fixturePlan(input,'contact_lookup',{query}))
  }
  await assert.rejects(fixturePlan(input,'contact_lookup',{query:'Irena',mode:'sms'}))
})

const combined={...input,agent71:true,offers103:true,integration100:'gmail',
  task:{...task,tools:['notifications','agenda','gmail_mcp','contact_lookup']}}
const clarified=i=>({...i,task:{...i.task,seq:1},continuation71:{kind:'ask',proof:'O którą osobę chodzi?',answer:'Irena Lis.'}})
const names=i=>prepare70(i).tools.map(row=>row.function.name)

test('only the negotiated combined offer can carry separate contact and MCP grants',async()=>{
  assert.ok(validTask(combined.task,undefined,true,true))
  assert.ok(!validTask(combined.task,undefined,true))
  assert.ok(!validTask(combined.task,undefined,false,true))
  for(const other of ['gmail_read','proposal','control61','android_control']) {
    assert.ok(!validTask({...task,tools:combined.task.tools.concat(other)},undefined,true,true))
  }
  for(const patch of [{agent71:false},{features101:false},{offers103:false},{integration100:undefined},
    {resume96:'select'},{memory81:'lookup'},{paths82:true},{selection93:'x'}]) {
    assert.throws(()=>names({...combined,...patch}))
  }
  assert.ok(has(combined))
  assert.deepEqual(await fixturePlan(combined,'contact_lookup',{query:'Irena Lis'}),
    [{type:'daily',task:'contact|lookup|0|Irena Lis'}])
  assert.deepEqual(await fixturePlan(combined,'gmail_mcp',{action:'read',index:9,query:''}),
    [{type:'daily',task:'mail|read|9|'}])
})

test('clarification keeps each original read and no other action, flow repair remains isolated',async()=>{
  const ask=clarified(combined)
  const tools=names(ask)
  for(const id of ['notifications','agenda','agenda_range','gmail_mcp','contact_lookup','read_sequence'])assert.ok(tools.includes(id),id)
  for(const id of ['gmail_read','proposal','prepare_calendar','use_android','android_control','choose_voice','end_conversation'])
    assert.ok(!tools.includes(id),id)
  assert.deepEqual(await fixturePlan(ask,'contact_lookup',{query:'Irena Lis'}),
    [{type:'daily',task:'contact|lookup|0|Irena Lis'}])
  assert.deepEqual(await fixturePlan(ask,'gmail_mcp',{action:'more',index:0,query:''}),
    [{type:'daily',task:'mail|more|0|'}])
  assert.deepEqual(await fixturePlan(ask,'notifications',{mode:'important'}),[{type:'daily',task:'notice|important'}])
  assert.deepEqual(await fixturePlan(ask,'read_sequence',{steps:['agenda.today','notifications.important']}),
    [{type:'bundle',steps:'agenda.today,notifications.important'}])
  const repair={...ask,continuation71:{kind:'flow',proof:'{}',failed:['a']}}
  assert.deepEqual(names(repair).sort(),['derive_local','refuse'])
})

test('a contact grant in the task does not disable clarification or invent other grants',()=>{
  const single=clarified({...input,agent71:true})
  assert.ok(names(single).includes('read_phone'))
  assert.ok(!has(single))
  const current=names({...single,offers103:true})
  assert.ok(current.includes('contact_lookup'))
  for(const id of ['gmail_mcp','agenda','agenda_range','prepare_calendar','notifications','read_sequence'])assert.ok(!current.includes(id))
})

async function fixturePlan(context, name, args) {
  const call = { index: 0, type: 'function', id: 'fixture', function: { name, arguments: JSON.stringify(args) } }
  const packets = [{ choices: [{ index: 0, delta: { tool_calls: [call] }, finish_reason: 'tool_calls' }] },
    { choices: [], usage: { prompt_tokens: 1000, completion_tokens: 20, total_tokens: 1020 } }]
  return Array.fromAsync(qwenPlan({
    input: context, apiKey: 'fixture', signal: new AbortController().signal, onUsage() {},
    fetchImpl: async () => new Response(packets.map(p => 'data: ' + JSON.stringify(p) + '\n\n').join('') + 'data: [DONE]\n\n',
      { headers: { 'content-type': 'text/event-stream' } })
  }))
}
