import { strict as assert } from 'node:assert'
import { test } from 'node:test'
import { launch60, open60, validTask } from './capabilities.mjs'
import { state70 } from './runtime70.mjs'

const task = { id:'a'.repeat(32), seq:0, tools:['control61','app_clock','app_calendar'] }
const features = { features101:true }
const view = { app:'clock', dialog:false, ops:[], image:'', nodes:[], trail:[] }
const goals = length => Array.from({ length }, (_, i) =>
  ({ id:'g'+i, app:'clock', objective:'Odczytaj próbę '+i, dependsOn:i ? ['g'+(i-1)] : [] }))
const call = goals => ({ name:'plan_android', args:JSON.stringify({goals}) })
const planTool = (scope, input) => open60(scope, input).find(t => t.function.name === 'plan_android')

test('only negotiated navigation can exceed the old screen sequence cap', () => {
  const seq = { ...task, seq:80, tools:['app_clock','app_calendar'] }
  assert.equal(validTask(seq, view), false)
  assert.equal(validTask(seq, view, true), true)
  assert.equal(validTask({ ...seq, seq:81 }, view, true), false)
  assert.equal(validTask({ ...seq, seq:35, tools:['app_clock'] }, view, true), true)
  assert.equal(validTask({ ...seq, seq:36, tools:['app_clock'] }, view, true), false)
  assert.equal(validTask({ ...seq, seq:9, tools:['voice61'] },
    { interrupt:true, paused:false, pending:false }, true), false)
})

test('the initial offer defines the maximum expanded plan without adding apps or proof data', () => {
  assert.equal(planTool(task).function.parameters.properties.goals.maxItems, 6)
  assert.equal(planTool(task, features).function.parameters.properties.goals.maxItems, 20)
  const single = { ...task, tools:['control61','app_clock'] }
  assert.equal(planTool(single, features).function.parameters.properties.goals.maxItems, 10)
  assert.equal(launch60(call(goals(20)), task, features).type, 'navigate')
  assert.throws(() => launch60(call(goals(20)), task))
  assert.throws(() => launch60(call(goals(11)), single, features))
  const unrelated = goals(20)
  unrelated.at(-1).app = 'music'
  assert.throws(() => launch60(call(unrelated), task, features))
  const excessive = goals(20)
  excessive.at(-1).dependsOn = excessive.slice(0, 6).map(goal => goal.id)
  assert.throws(() => launch60(call(excessive), task, features))
})

test('new progress only influences routing on the negotiated protocol', () => {
  const progress = '2.12.8.0.4.1'
  assert.throws(() => state70(progress))
  assert.deepEqual(state70(progress, true), {remaining:12,completed:8,blocked:0,replans:4,resumed:1})
  assert.throws(() => state70('2.12.9.0.4.1', true))
  assert.throws(() => state70('2.12.8.0.6.1', true))
  assert.throws(() => state70(progress+'\n', true))
  assert.deepEqual(state70('1.2.1.0.2.1', true), state70('1.2.1.0.2.1'))
})
