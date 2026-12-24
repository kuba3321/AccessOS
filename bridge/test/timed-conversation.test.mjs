import test from 'node:test'
import assert from 'node:assert/strict'
import { createHybrid } from '../hybrid.mjs'
import { deviceVoice } from '../device-voice.mjs'
import { scaleMatches, scaleMissing } from '../plan-proof.mjs'
import { deviceConflict } from '../audio-proof.mjs'

test('scale transcript preserves signed intermediate values and rejects decimals, ranges and percentages', () => {
  const expected = 'Poziom to zero. Ruch dałby minus trzy, czyli trzy poniżej zera.'
  const said = 'Poziom to 0. Ruch dałby -3, czyli 3 poniżej zera.'
  assert.equal(scaleMatches(expected, said), true)
  assert.equal(scaleMatches(expected, said.replace('-3', '−3')), true)
  for (const raw of ['3', '-03', '-3%', '-3,0', '-3-4', '-3.5', '-0']) {
    assert.equal(scaleMatches(expected, said.replace('-3', raw)), false, raw)
  }
})

test('a simulated numeric result without a tool never reaches the speaker', t => {
  const d = peer(t)
  d.ask(); d.answer('Po drugim ruchu poziom to dziewięć.')
  assert.equal(d.end.reason, 'evidence')
  assert.equal(d.rows[0].scaleMissing, true)
  assert.equal(d.frames.some(f => f.type === 'audio'), false)
  assert.equal(scaleMissing('W symulacji wyjdzie 7.'), true)
  for (const text of ['Czy po drugim ruchu poziom wynosi 5?', 'Poziom to pięć na skali do piętnastu.',
    'Powiedziałeś „Po pierwszym ruchu poziom to trzy”.', 'Po drugim ruchu sprawdź ustawienia.']) {
    assert.equal(scaleMissing(text), false, text)
  }
})

test('a microphone answer cannot invent an active notification filter', () => {
  const readings = new Map([['volume', { dnd: 'all', mic_muted: false }]])
  assert.equal(deviceConflict('Mikrofon nie jest wyciszony, ale tryb Nie przeszkadzać jest aktywny dla wszystkich.', readings), true)
  assert.equal(deviceConflict('Mikrofon nie jest wyciszony. Tryb Nie przeszkadzać jest wyłączony.', readings), false)
})

test('a different output alongside the speaker and a volume index do not prove who can hear', () => {
  const readings = new Map([['outputs', { speaker: true, other: true }], ['volume', {}]])
  for (const phrase of ['Dostępny jest tylko głośnik.', 'Słyszą wszyscy w pobliżu.', 'Usłyszysz tylko ty.']) {
    assert.equal(deviceConflict(phrase, readings), true, phrase)
  }
  assert.equal(deviceConflict('Widzę głośnik i inne wyjście. Nie mogę zapewnić prywatności.', readings), false)
})

const usage = { total_tokens: 4, input_tokens: 2, output_tokens: 2,
  input_tokens_details: { text_tokens: 1, audio_tokens: 1 },
  output_tokens_details: { text_tokens: 1, audio_tokens: 1 } }
const initial = { new_plan: 1, budget: 18, reserve: 4, hypothetical: 1,
  name1: 'raport', minutes1: 5, required1: 1, name2: 'nagranie', minutes2: 8,
  name3: 'kopia', minutes3: 4 }

function peer(t, budgetMicroUsd = 50000) {
  let gate, end, serial = 0
  const frames = [], rows = [], repairs = [], speech = [], facts = [], scale = [], reads = []
  const h = createHybrid({
    style: 0, qwenOnly: true, deviceMode: true, deviceCapabilities: ['clock'], budgetMicroUsd,
    openVoice({ emit, requestPlanRepair }) {
      gate = deviceVoice({
        emit, practice: false, metric: row => rows.push(row), requestPlanRepair,
        end: reason => h.close(reason), inspectAnswer(turn, data) {
          facts.push(data.get('time_plan'))
          scale.push(data.get('scale_plan'))
        },
      })
      return {
        close() {}, text(msg) { repairs.push(msg); return true },
        result(id, value) { speech.push(gate.result(id, value)); return true },
        respond() { return true },
      }
    },
    read(name) { reads.push(name); return { unavailable: 'denied' } },
    send(frame) {
      frames.push(frame)
      if (frame.type === 'audio') gate.forward()
      if (frame.type === 'drain') gate.drain(frame.id)
    },
    finish(reason, meter) { gate.close(reason); end = { reason, meter } },
  })
  t.after(() => h.close('stop'))
  const send = (type, options = {}) => gate.incoming({ type, ...options })
  send('ready')
  const ask = () => { send('speechStart'); send('speechEnd') }
  const call = (args, name = 'time_plan') => send('call', { name, args, id: 'tool' + ++serial })
  const done = () => send('done', { usage })
  const plan = args => { ask(); call(args); done() }
  const answer = (text = speech.at(-1).summary, data = 'AAE=') => {
    send('audio', { data }); send('transcript', { text }); done()
  }
  const played = id => { h.played(id); gate.played(id) }
  return { h, frames, rows, repairs, speech, facts, scale, reads, plan, answer, played, ask, call, done,
    get end() { return end } }
}

test('device time memory preserves requirements, keeps calculator private and commits only heard corrections', t => {
  const d = peer(t)
  d.plan(initial)
  assert.deepEqual(Object.keys(d.speech[0]).sort(), ['slots', 'status', 'summary'])
  assert.deepEqual(d.speech[0].slots, { name1: 'raport', name2: 'nagranie', name3: 'kopia' })
  d.answer(); d.played(1)
  assert.deepEqual(d.facts[0].order, ['raport', 'nagranie'])
  d.plan({ budget: 19, reserve: 0 }); d.answer()
  d.plan({ budget: 13 }); d.played(2) // stale confirmation of interrupted audio
  d.answer(); d.played(3)
  assert.deepEqual(d.facts.at(-1).order, ['raport', 'kopia'])
  assert.equal(d.facts.at(-1).reserve_minutes, 4)
  assert.equal(d.facts.at(-1).hypothetical, true)
  assert.equal(d.facts.at(-1).left_minutes, 4)
  assert.equal(d.rows[1].outcome, 'interrupted')
  assert.equal(d.frames.filter(f => f.type === 'planning').length, 3)
  assert.equal(d.frames.some(f => JSON.stringify(f).includes('raport')), false)
  assert.deepEqual(d.reads, [])
  d.h.close('stop')
  const other = peer(t)
  other.plan({ budget: 13 })
  assert.equal(other.speech.at(-1).status, 'need_data')
})

test('scale corrections replace a step, stay hypothetical and do not erase a separate time plan', t => {
  const d = peer(t)
  d.plan(initial); d.answer(); d.played(1)
  function simulate(args) {
    d.ask(); d.call(args, 'scale_plan'); d.done()
    const result = d.speech.at(-1)
    assert.equal(result.status, 'ok')
    d.answer()
  }
  simulate({ start: 17, maximum: 21, delta1: -9, delta2: 5 })
  d.played(2)
  simulate({ delta1: -5 }); d.played(3)
  simulate({ delta1: -1 }) // this change was never heard
  simulate({ start: 19, delta2: 11 }); d.played(4); d.played(5)
  assert.equal(d.scale.at(-1).steps[0].level, 14)
  assert.equal(d.scale.at(-1).steps[1].raw, 25)
  assert.equal(d.scale.at(-1).steps[1].overflow, 4)
  assert.equal(d.scale.at(-1).final, 21)
  assert.equal(d.rows.at(-1).planKind, 'scale')
  assert.equal(d.rows.at(-1).planVerified, true)
  d.plan({ budget: 13 }); d.answer(); d.played(6)
  assert.deepEqual(d.facts.at(-1).order, ['raport', 'kopia'])
  assert.deepEqual(d.reads, [])
})

test('a bad scale summary cannot leak to audio or ask for phone access on a repair', t => {
  const d = peer(t)
  d.ask(); d.call({ start: 4, maximum: 10, delta1: 2 }, 'scale_plan'); d.done()
  d.answer('Poziom to dziewięć.')
  assert.equal(d.repairs.length, 1)
  assert.match(d.repairs[0], /scale_plan/)
  d.call({}, 'volume'); d.done()
  assert.deepEqual(d.reads, [])
  assert.equal(d.frames.some(f => f.type === 'audio'), false)
  assert.equal(d.end.reason, 'evidence')
})

test('repair replaces all rejected audio, prices both attempts and commits once', t => {
  const d = peer(t)
  d.plan(initial); d.answer('Błędna sugestia, proponuję inne czynności.', 'AP8=')
  assert.equal(d.repairs.length, 1)
  assert.doesNotMatch(d.repairs[0], /sugestia|raport/)
  assert.equal(d.frames.some(f => f.type === 'audio'), false)
  d.answer(); d.played(1); d.h.close('stop')
  assert.deepEqual(d.frames.filter(f => f.type === 'audio'), [{ type: 'audio', data: 'AAE=' }])
  assert.equal(d.rows[0].planRepair, true)
  assert.equal(d.rows[0].planVerified, true)
  assert.equal(d.facts.length, 1)
  assert.equal(d.end.meter.qwenMicroUsd, 12)
  assert.equal(d.rows[0].microUsd, 12)
})

test('a repair cannot read, overflow the budget, survive interruption or create another retry', t => {
  const d = peer(t)
  d.plan(initial); d.answer('Niedokładnie.'); d.call({}, 'clock'); d.done()
  assert.deepEqual(d.reads, [])
  assert.equal(d.end.reason, 'evidence')
  assert.equal(d.end.meter.qwenMicroUsd, 12)
  const capped = peer(t, 8)
  capped.plan(initial); capped.answer('Niedokładnie.')
  assert.equal(capped.end.reason, 'limit')
  assert.deepEqual(capped.repairs, [])
  const repeat = peer(t)
  repeat.plan(initial); repeat.answer('Źle.'); repeat.answer('Znowu źle.')
  assert.equal(repeat.end.reason, 'evidence')
  assert.equal(repeat.repairs.length, 1)
  const interrupt = peer(t)
  interrupt.plan(initial); interrupt.answer('Błąd.')
  interrupt.plan({ budget: 6 })
  assert.equal(interrupt.speech.at(-1).status, 'need_data')
  assert.equal(interrupt.rows[0].outcome, 'interrupted')
})

test('a plan never broadens device access or borrows a previous plan after a new incomplete task list', t => {
  const d = peer(t)
  d.ask(); d.call({}, 'clock'); d.call(initial); d.done()
  assert.equal(d.end.reason, 'error')
  assert.deepEqual(d.reads, [])
  const p = peer(t)
  p.plan(initial); p.answer(); p.played(1)
  p.plan({ new_plan: 1, name1: 'kino' }); p.answer(); p.played(2)
  p.plan({ budget: 15 })
  assert.equal(p.speech.at(-1).status, 'need_data')
})
