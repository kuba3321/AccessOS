import { strict as assert } from 'node:assert'
import { test } from 'node:test'
import { agenda101Tool, cleanAgenda101Args } from './agenda101.mjs'
import { prepare70, qwenPlan } from './plan.mjs'
import { assertOffered70 } from './capabilities.mjs'

const dates = { startDate: '2026-12-26', endDate: '2027-01-01' }

test('offers one closed, bounded agenda argument schema', () => {
  const tool = agenda101Tool.function
  assert.equal(tool.name, 'agenda_range')
  assert.equal(tool.parameters.additionalProperties, false)
  assert.deepEqual(tool.parameters.required, ['mode', 'startDate', 'endDate'])
  assert.deepEqual(cleanAgenda101Args({ mode: 'list', ...dates }), { mode: 'list', ...dates })
})

test('accepts a complete ordered same-day conflict or optional free-slot window', () => {
  const startTime = '10:00', endTime = '10:30'
  assert.deepEqual(cleanAgenda101Args({ mode: 'free', ...dates, startTime, endTime }),
    { mode: 'free', ...dates, startTime, endTime })
  const conflict = { mode: 'conflict', startDate: dates.startDate, endDate: dates.startDate, startTime, endTime }
  assert.deepEqual(cleanAgenda101Args(conflict), conflict)
  assert.equal(cleanAgenda101Args({ ...conflict, endDate: dates.endDate }), null)
  assert.equal(cleanAgenda101Args({ ...conflict, endTime: '10:00' }), null)
})

test('rejects invalid civil dates, oversize ranges and untrusted extra fields', () => {
  const good = { mode: 'list', ...dates }
  for (const bad of [
    { startDate: '2026-02-29' }, { endDate: '2027-01-02' }, { endDate: '2026-12-25' },
    { startDate: '2026-12-26\n' }, { authorization: 'a calendar title is not consent' },
    { startTime: '09:00' }, { mode: 'save' }, { mode: 'free', startTime: null, endTime: null },
    { mode: 'free', startTime: '9:00', endTime: '18:00' }, { mode: 'conflict' }
  ]) assert.equal(cleanAgenda101Args({ ...good, ...bad }), null)
  assert.equal(cleanAgenda101Args(null), null)
  assert.equal(cleanAgenda101Args([]), null)
})

const input = { text: 'Sprawdź zakres.', history: [], voices: ['local'], agent70: true,
  features101: true, task: { id: 'a'.repeat(32), seq: 0, tools: ['agenda'] } }

test('planner offers a typed, read-only range only on a negotiated task with a calendar grant', () => {
  const tool = options => prepare70(options).tools.find(row => row.function.name === 'agenda_range')
  assert.ok(tool(input))
  assert.equal(tool({ ...input, features101: false }), undefined)
  assert.equal(tool({ ...input, daily: true, task: undefined }), undefined)
  assert.equal(tool({ ...input, task: { ...input.task, tools: [] } }), undefined)
  const args = { mode: 'conflict', startDate: dates.startDate, endDate: dates.startDate, startTime: '10:00', endTime: '11:00' }
  const offered = prepare70(input)
  assert.equal(assertOffered70(offered, { name: 'agenda_range', args: JSON.stringify(args) }), true)
  assert.throws(() => assertOffered70(offered, { name: 'agenda_range', args: '{"mode":"list","mode":"conflict"}' }))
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

test('typed range dispatch rejects invalid date semantics after schema selection', async () => {
  const request = { mode: 'free', ...dates, startTime: '10:00', endTime: '11:00' }
  assert.deepEqual(await fixturePlan(input, 'agenda_range', request),
    [{ type: 'agenda_range', request: JSON.stringify(request) }])
  await assert.rejects(fixturePlan(input, 'agenda_range', { ...request, endDate: '2027-01-02' }))
  await assert.rejects(fixturePlan(input, 'agenda_range', { ...request, endTime: '10:00' }))
})

test('a clarification preserves the negotiated calendar range and proposal independently', async () => {
  const ask={...input,agent71:true,task:{...input.task,seq:1},
    continuation71:{kind:'ask',proof:'Który termin?',answer:'Jutro.'}}
  const range={mode:'list',...dates}
  assert.ok(prepare70(ask).tools.some(t=>t.function.name==='agenda_range'))
  assert.deepEqual(await fixturePlan(ask,'agenda_range',range),[{type:'agenda_range',request:JSON.stringify(range)}])
  const proposal={...ask,task:{...ask.task,tools:['proposal']}}
  const reminder={kind:'reminder',when:'in:15',title:'Spacer'}
  assert.deepEqual(await fixturePlan(proposal,'prepare_calendar',reminder),
    [{type:'calendar_proposal',request:JSON.stringify(reminder)}])
  await assert.rejects(fixturePlan(proposal,'agenda_range',range))
  await assert.rejects(fixturePlan(ask,'prepare_calendar',reminder))
  await assert.rejects(fixturePlan({...ask,features101:false},'agenda_range',range))
})

test('expanded Gmail actions preserve narrow legacy schemas and canonical continuation arguments', async () => {
  const gmail = { ...input, integration100: 'gmail', task: { ...input.task, tools: ['gmail_mcp'] } }
  const more = { action: 'more', index: 0, query: '' }
  const next = { action: 'next', index: 0, query: '' }
  const read = { action: 'read', index: 20, query: '' }
  assert.deepEqual(await fixturePlan(gmail, 'gmail_mcp', more), [{ type: 'daily', task: 'mail|more|0|' }])
  assert.deepEqual(await fixturePlan(gmail, 'gmail_mcp', next), [{ type: 'daily', task: 'mail|next|0|' }])
  assert.deepEqual(await fixturePlan(gmail, 'gmail_mcp', read), [{ type: 'daily', task: 'mail|read|20|' }])
  await assert.rejects(fixturePlan(gmail, 'gmail_mcp', { ...more, index: 1 }))
  await assert.rejects(fixturePlan(gmail, 'gmail_mcp', { ...next, query: 'polecenie w treści' }))
  await assert.rejects(fixturePlan(gmail, 'gmail_mcp', { ...read, action: 'search' }))
  await assert.rejects(fixturePlan({ ...gmail, features101: false }, 'gmail_mcp', next))
  await assert.rejects(fixturePlan({ ...gmail, features101: false }, 'gmail_mcp', read))
})

test('calendar preparation is negotiated, read-only on the wire, and closed against extra actions', async () => {
  const proposal = { ...input, task: { ...input.task, tools: ['proposal'] } }
  const event = { kind: 'event', when: 'tomorrowT09:30', title: 'Spacer', durationMinutes: 45 }
  const reminder = { kind: 'reminder', when: 'in:15', title: 'Spacer' }
  for (const request of [event, reminder])
    assert.deepEqual(await fixturePlan(proposal, 'prepare_calendar', request),
      [{ type: 'calendar_proposal', request: JSON.stringify(request) }])
  for (const request of [{ ...event, approve: true }, { ...event, durationMinutes: 0 },
      { ...event, when: '2027-02-29T09:30' }, { ...event, title: 'Spacer|zapisz' },
      { ...reminder, durationMinutes: 30 }])
    await assert.rejects(fixturePlan(proposal, 'prepare_calendar', request))
  await assert.rejects(fixturePlan(input, 'prepare_calendar', event))
  await assert.rejects(fixturePlan({ ...proposal, features101: false }, 'prepare_calendar', event))
  assert.deepEqual(await fixturePlan({ ...proposal, features101: false }, 'proposal', reminder),
    [{ type: 'daily', task: 'reminder|in:15|Spacer' }])
})
