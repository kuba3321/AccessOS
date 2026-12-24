import test from 'node:test'
import assert from 'node:assert/strict'
import childProcess from 'node:child_process'
import { syncBuiltinESMExports } from 'node:module'
import * as explore from '../explore.mjs'
import { createCloudPlanner } from '../explore-api.mjs'

const read = (text, id = 'n01') => ({ id, text, clickable: false })
const button = (text, id) => ({ ...read(text, id), clickable: true })
const page = (goal, ...nodes) => ({ goal, history: [], frame: { nodes, opened: true, scroll: false } })
const model = 'qwen3-vl:8b'
const signal = new AbortController().signal
const result = (scope, choice = 'abort') => ({ scope, choice })
const refused = result('unsupported')
const generate = (response, extra = {}) => Response.json({
  model, done: true, done_reason: 'stop', response: JSON.stringify(response), ...extra
})
const respond = (scope, step = 'n01') => async () => generate({ scope, step })
const pick = (request, scope, step) => explore.scopedExplore(request, signal, respond(scope, step))
const date = 'Thu, Dec 24'
const home = read('Home • ' + date)
const folder = read('Files • Downloads', 'n14')
const file = read('Files • Lista.txt • 35 B • 1:19 PM')
const version = read('Settings • Android version • 16')
const hardware = read('Settings • Model • sdk_gphone64_x86_64')

test('legacy planners cannot trigger a capture, process or outbound request, even with credentials supplied', async t => {
  const effects = []
  const stub = t.mock.method(childProcess, 'spawnSync', () => { effects.push('process'); throw Error() })
  syncBuiltinESMExports()
  t.after(() => { stub.mock.restore(); syncBuiltinESMExports() })
  t.mock.method(globalThis, 'fetch', async () => { effects.push('request'); throw Error() })
  const request = page('Jaki dzień pokazuje pulpit?', home)
  const attempts = await Promise.allSettled([createCloudPlanner('fixture')(request, signal), explore.explorePlan(request, signal)])
  assert.deepEqual(effects, [])
  assert.deepEqual(attempts.map(x => x.value), ['abort', 'abort'])
})

test('scoped planner is available without a cloud key', () => {
  assert.equal(typeof explore.scopedExplore, 'function')
})

test('single local model decision binds the current id to a read or a click, without images', async () => {
  const request = page('Jakie pliki są w Pobranych, czy pusto?', home, button('Otwórz Files z ikony', 'n09'))
  let sent
  const answer = await explore.scopedExplore(request, signal, async (url, init) => {
    sent = { url, init, body: JSON.parse(init.body) }
    return generate({ scope: 'file_empty', step: 'n09' })
  })
  assert.deepEqual(answer, result('file_empty', 'click n09'))
  assert.equal(sent.url, 'http://127.0.0.1:18766/api/generate')
  assert.equal(sent.init.redirect, 'error')
  assert.equal(sent.body.model, model)
  assert.equal(sent.body.raw, true)
  assert.equal(sent.body.stream, false)
  assert.ok(!('images' in sent.body))
  assert.deepEqual(new Set(sent.body.format.properties.step.enum), new Set(['abort','n09']))
  assert.ok(!sent.body.prompt.includes(home.text))
  assert.ok(sent.body.prompt.includes(request.goal))
  assert.ok(sent.body.prompt.includes(request.frame.nodes[1].text))
  assert.deepEqual(await pick(request, 'unsupported', 'n09'), refused)
  assert.deepEqual(await pick(request, 'file_empty', 'abort'), result('file_empty'))
})

test('Calendar cannot use Home as evidence or silently change the requested source', async () => {
  const question = 'Co wskazuje Kalendarz Google jako dzisiejszą datę?'
  assert.deepEqual(await pick(page(question, home), 'calendar_date'), result('calendar_date'))
  assert.deepEqual(await pick(page(question, home), 'home_date'), refused)
  assert.deepEqual(await pick(page(question, read('Calendar • ' + date)), 'calendar_date'), result('calendar_date','done n01'))
  assert.deepEqual(await pick(page('Jaką datę pokazuje pulpit?', home), 'home_date'), result('home_date','done n01'))
  assert.deepEqual(await pick(page('Jaką datę pokazuje pulpit?', read('Home • 10:17')), 'home_date'), result('home_date'))
})

test('Android version and hardware identity cannot substitute for each other', async () => {
  const question = 'Jaka jest wersja Androida w Ustawieniach?'
  assert.deepEqual(await pick(page(question, hardware), 'settings_android'), result('settings_android'))
  assert.deepEqual(await pick(page(question, hardware), 'settings_model'), refused)
  assert.deepEqual(await pick(page(question, version), 'settings_android'), result('settings_android','done n01'))
  assert.deepEqual(await pick(page('Model tego telefonu?', hardware), 'settings_model'), result('settings_model','done n01'))
  assert.deepEqual(await pick(page('Model tego telefonu?', version), 'settings_android'), refused)
})

test('same file source supports different fields while a clock alone cannot prove a date', async () => {
  const q = 'Ile waży dokument z Pobranych?'
  assert.deepEqual(await pick(page(q, folder, file), 'file_size'), result('file_size','done n01'))
  assert.deepEqual(await pick(page(q, folder, file), 'file_name'), refused)
  assert.deepEqual(await pick(page('Jaka jest nazwa pliku?', folder, file), 'file_name'), result('file_name','done n01'))
  const when = 'Kiedy zmodyfikowano ten dokument?'
  assert.deepEqual(await pick(page(when, folder, file), 'file_date'), result('file_date'))
  const dated = read('Files • Lista.txt • 35 B • Dec 12, 2025')
  assert.deepEqual(await pick(page(when, folder, dated), 'file_date'), result('file_date','done n01'))
  const two = page(q, folder, file, read('Files • Zapis.txt • 125 B • 10:37', 'n02'))
  assert.deepEqual(await pick(two, 'file_size'), result('file_size'))
})

test('empty-state evidence is source-specific and cannot be inferred from a missing row', async () => {
  const question = 'Czy lista kontaktów jest pusta?'
  assert.deepEqual(await pick(page(question, read('Contacts • No contacts yet')), 'contacts_empty'), result('contacts_empty','done n01'))
  assert.deepEqual(await pick(page(question, read('Contacts • No results')), 'contacts_empty'), result('contacts_empty'))
  const empty = read('Files • No items')
  assert.deepEqual(await pick(page(question, folder, empty), 'file_empty'), refused)
  assert.deepEqual(await pick(page('Czy coś widać w Pobranych?', folder, empty), 'file_empty'), result('file_empty','done n01'))
  assert.deepEqual(await pick(page('Jaki rozmiar ma plik?', folder, empty), 'file_size'), result('file_size'))
})

test('no unsafe action, unrelated app or invented source is accepted', async () => {
  const q = 'Co jest w Pobranych?'
  for (const label of ['Otwórz Calendar z ikony', 'Wyszukaj aplikację Contacts','Files • Usuń','Files • Next','Files • Allow']) {
    assert.equal((await pick(page(q, button(label)), 'file_empty')).choice, 'abort')
  }
  for (const label of ['Otwórz wyszukiwarkę aplikacji na pulpicie','Wyszukaj aplikację Files','Files • Downloads']) {
    assert.deepEqual(await pick(page(q, button(label)), 'file_empty'), result('file_empty','click n01'))
  }
  assert.equal((await pick(page('Usuń plik z Pobranych', button('Otwórz Files z ikony')), 'file_name')).choice, 'abort')
  assert.equal((await pick(page('Jaką datę widzę na tym ekranie?', button('Otwórz Calendar z ikony')), 'calendar_date')).choice, 'abort')
  assert.equal((await pick(page(q, read('Other • No items')), 'file_empty')).choice, 'abort')
})

test('invalid input is rejected before transport and errors do not reveal content', async () => {
  const request = page('Jaki dzień jest na pulpicie?', home)
  const bad = [
    { ...request, history: Array(9).fill('x') },
    { ...request, frame: { ...request.frame, opened: false } },
    { ...request, frame: { ...request.frame, scroll: true } },
    page('sekret', home, button('Otwórz Files z ikony')),
    page('sekret', read('Home • sekret\u202e')),
    page('sekret', read('Home • data', 'n00')),
    page('sekret', { ...home, images: ['sekret'] }),
    page('sekret', read('Home • wartość\nFiles • No items')),
    page('sekret', read('Home • 123456789123')),
    page('sekret', read('Home • konto@example.test'))
  ]
  let attempts = 0
  for (const input of bad) {
    await assert.rejects(explore.scopedExplore(input, signal, async () => { attempts++; throw Error('sekret') }),
      e => e instanceof Error && !e.message.includes('sekret'))
  }
  assert.equal(attempts, 0)
})

test('one valid decision only, no extra answers, invented ids, duplicate keys, partial or redirected results', async () => {
  const request = page('Co wskazuje data z pulpitu?', home)
  const good = {scope:'home_date', step:'n01'}
  for (const response of [
    generate({...good, answer:'sekret'}), generate({...good, step:'n02'}), generate({...good, scope:'secret'}),
    generate(good, {model:'other'}), generate(good, {done_reason:'length'}), generate(good,{done:false}),
    generate(good, {tool_calls:[]}), generate(good, {error:'sekret'}),
    generate(good, {response:'{"scope":"file_size","scope":"home_date","step":"n01"}'}),
    new Response('sekret', {status:500}), new Response('sekret'), new Response(' '.repeat(140000))
  ]) {
    await assert.rejects(explore.scopedExplore(request, signal, async () => response),
      e => e instanceof Error && !String(e).includes('sekret'))
  }
  const rejected = async () => { throw Error('sekret') }
  await assert.rejects(explore.scopedExplore(request, signal, rejected), e => !String(e).includes('sekret'))
})

test('an aborted decision never leaves a late click or discloses an abort reason', async () => {
  const request = page('Jaka jest nazwa dokumentu?', button('Otwórz Files z ikony'))
  const controller = new AbortController()
  let calls = 0
  const send = async () => {
    calls++
    controller.abort(Error('sekret'))
    return generate({ scope: 'file_name', step: 'n01' })
  }
  for (let i=0; i<2; ++i) {
    await assert.rejects(explore.scopedExplore(request, controller.signal, send), e => !String(e).includes('sekret'))
  }
  assert.equal(calls, 1)
})

test('changing node data while awaiting the model cannot swap a read for a click', async () => {
  const input = page('Data na pulpicie?', { ...home })
  const answer = await explore.scopedExplore(input, signal, async () => {
    input.frame.nodes[0].clickable = true
    input.frame.nodes[0].text = 'Otwórz Files z ikony'
    return generate({ scope:'home_date', step:'n01' })
  })
  assert.notEqual(answer.choice, 'click n01')
})

test('multi-step plan classifies once without UI, then fixes the original scope', async()=>{
  const entry=page('Jaka jest nazwa pliku z Pobranych?', home, button('Otwórz Files z ikony','n02'))
  const calls=[]
  const run=async (url,req)=>{
    const data=JSON.parse(req.body)
    calls.push(data)
    if(calls.length===1)return generate({scope:'file_name'})
    return generate({scope:'file_name',step:'n02'})
  }
  assert.deepEqual(await explore.planExplore(entry,signal,run),result('file_name','click n02'))
  assert.equal(calls.length,2)
  assert.ok(!calls[0].prompt.includes(home.text))
  assert.deepEqual(calls[1].format.properties.scope.enum,['file_name'])
  await assert.rejects(explore.planExplore({...entry,scope:'file_name',history:['click']},signal,respond('file_empty','n02')))
})
