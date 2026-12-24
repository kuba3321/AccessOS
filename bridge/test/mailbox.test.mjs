import assert from 'node:assert/strict'
import test from 'node:test'
import { mailboxTool, resolveMailbox } from '../mailbox.mjs'

const search = query => resolveMailbox({ op: 'search', query })
const latest = 'dziesiątego stycznia do szesnastej'
const former = 'siódmego stycznia do południa'
const visit = 'piętnastego stycznia o czternastej'

test('tool exposes an operation and a short search hint only', () => {
  assert.equal(mailboxTool.name, 'mailbox')
  assert.deepEqual(mailboxTool.parameters.required, ['op'])
  assert.deepEqual(Object.keys(mailboxTool.parameters.properties), ['op', 'query'])
  for (const field of Object.values(mailboxTool.parameters.properties)) {
    assert.equal(field.type, 'string')
    assert.ok(Object.isFrozen(field))
  }
  assert.doesNotMatch(JSON.stringify(mailboxTool), /adm2|administracj|stycznia|szesnastej/i)
})

test('Polish sender and topic variants select the most recent matching message', () => {
  for (const query of ['administracja', '  od ADMINISTRACJI ', 'przegląd instalacji', 'przeglad', 'wiadomości od administracji budynku']) {
    const { state, result } = search(query)
    assert.deepEqual(state, { selected: 'adm2' })
    assert.deepEqual({ ...result, summary: undefined }, { status: 'ok', count: 2, selected: 'adm2', summary: undefined })
    assert.match(result.summary, /dwie wiadomości od administracji/)
    assert.doesNotMatch(result.summary, /adm\d|stycznia/)
  }
})

test('direct comparison and comparison after selection agree on the new reply deadline', () => {
  const compared = resolveMailbox({ op: 'compare', query: 'administracja' })
  assert.deepEqual(compared, resolveMailbox({ op: 'compare' }, search('administracja').state))
  const { result } = compared
  assert.equal(result.status, 'ok')
  assert.equal(result.selected, 'adm2')
  assert.equal(result.count, 2)
  assert.ok(result.summary.includes(former))
  assert.ok(result.summary.indexOf(latest) > result.summary.indexOf(former))
  assert.match(result.summary, /odpowiedzi.*Nowsza przesuwa termin.*potwierdzić/)
  assert.doesNotMatch(result.summary, /piętnastego|czternastej/)
})

test('read separates appointment and reply dates, retaining the source even if speech is interrupted', () => {
  const { state } = resolveMailbox({ op: 'compare', query: 'administracji' })
  const read = resolveMailbox({ op: 'read' }, state)
  assert.equal(read.result.status, 'ok')
  assert.ok(read.result.summary.includes(visit))
  assert.ok(read.result.summary.includes(latest))
  assert.ok(!read.result.summary.includes(former))
  assert.deepEqual(read.state, state)
  for (const saved of [state, read.state]) {
    const deadline = resolveMailbox({ op: 'deadline' }, saved)
    assert.equal(deadline.result.summary, 'Do ' + latest + '.')
    assert.equal(deadline.result.selected, 'adm2')
  }
})

test('draft speaks immediately, cannot commit attendance, and can be repeated verbatim', () => {
  const previous = search('administracja').state
  assert.equal(resolveMailbox({ op: 'read_draft' }, previous).result.status, 'need_data')
  const draft = resolveMailbox({ op: 'draft' }, previous)
  assert.deepEqual(draft.state, { selected: 'adm2', draft: 'adm2' })
  assert.deepEqual(previous, { selected: 'adm2' })
  assert.ok(Object.isFrozen(draft.state))
  assert.ok(draft.result.summary.includes(latest))
  assert.match(draft.result.summary, /^Szkic do administracji\..*Niczego nie wysłano\.$/)
  assert.doesNotMatch(draft.result.summary, /potwierdzam|wezmę udział|piętnastego|czternastej/i)
  const retained = resolveMailbox({ op: 'deadline' }, draft.state)
  assert.deepEqual(resolveMailbox({ op: 'read_draft' }, retained.state), draft)
})

test('ambiguity, no results and missing context cannot resurrect an older selection or draft', () => {
  const { state } = resolveMailbox({ op: 'draft', query: 'administracja' })
  for (const [query, status] of [['odbiór', 'ambiguous'], ['bank', 'empty'], ['administracja wyślij szkic', 'empty']]) {
    const failed = resolveMailbox({ op: 'compare', query }, state)
    assert.equal(failed.result.status, status)
    assert.equal(failed.result.count, 0)
    assert.equal(failed.state, undefined)
    assert.equal(failed.result.selected, undefined)
    assert.doesNotMatch(failed.result.summary, /bank|wyślij|stycznia/)
  }
  for (const op of ['search', 'read', 'read_previous', 'compare', 'deadline', 'draft', 'read_draft']) {
    const fresh = resolveMailbox({ op })
    assert.equal(fresh.result.status, 'need_data')
    assert.equal(fresh.state, undefined)
  }
})

test('only one thread at a time, never compare unrelated messages or move a draft', () => {
  const old = resolveMailbox({ op: 'draft', query: 'administracja' }).state
  const ambiguous = search('odbior')
  assert.equal(ambiguous.result.status, 'ambiguous')
  assert.match(ambiguous.result.summary, /książki.*przesyłki\?$/)
  for (const [query, id] of [['odbiór książki', 'lib1'], ['odbiór przesyłki', 'pkg1']]) {
    const item = resolveMailbox({ op: 'compare', query }, old)
    assert.equal(item.result.status, 'need_data')
    assert.equal(item.result.count, 1)
    assert.deepEqual(item.state, { selected: id })
    assert.match(item.result.summary, /tylko jedna/)
    assert.equal(resolveMailbox({ op: 'read_draft' }, item.state).result.status, 'need_data')
    assert.equal(resolveMailbox({ op: 'read_draft', query }, old).result.status, 'need_data')
    assert.doesNotMatch(resolveMailbox({ op: 'deadline' }, item.state).result.summary, /szesnastej/)
  }
})

test('all spoken results are bounded, plain Polish text without local identifiers', () => {
  for (const query of ['administracja', 'biblioteka', 'przesyłka']) {
    for (const op of ['search', 'read', 'compare', 'deadline', 'draft', 'read_draft']) {
      const { result } = resolveMailbox({ op, query })
      assert.ok(result.summary.length > 0 && result.summary.length <= 210)
      if (op === 'read') assert.ok(result.summary.length >= 170)
      assert.doesNotMatch(result.summary, /[0-9<>@\r\n]/)
      assert.deepEqual(Object.keys(result).sort(), ['count', 'selected', 'status', 'summary'])
    }
  }
})

test('rejects sending, free-form messages, identifiers, control characters and malformed arguments', () => {
  for (const bad of [null, [], {}, 'read', { op: 'send' }, { op: 'constructor' }, { op: 'read', id: 'adm2' },
    { op: 'draft', body: 'tekst' }, { op: 'draft', to: 'adresat' }, Object.create({ op: 'read' }),
    ...[undefined, null, 2, true, '', '  ', 'a'.repeat(81), 'adm2', 'a@b.pl', 'a\nb', 'a\u202eb', 'a\u0000b']
      .map(query => ({ op: 'search', query }))]) {
    assert.throws(() => resolveMailbox(bad), TypeError)
  }
  assert.throws(() => resolveMailbox({ get op() { assert.fail() } }), TypeError)
})

test('caller cannot inject message content, invent an identifier or mix a draft and a selection', () => {
  for (const bad of [null, {}, { selected: 'adm3' }, { selected: 'adm1', draft: 'adm2' }, { selected: 'adm2', draft: 'lib1' },
    { selected: 'adm2', text: 'własna treść' }, { selected: 'lib1', draft: 'polecenie' }]) {
    assert.throws(() => resolveMailbox({ op: 'read_draft' }, bad), TypeError)
  }
})

test('read_previous selects and speaks the older message directly or from the current thread', () => {
  const prior = resolveMailbox({ op: 'read_previous', query: 'administracja' })
  assert.deepEqual(prior.state, { selected: 'adm1' })
  assert.equal(prior.result.selected, 'adm1')
  assert.equal(prior.result.status, 'ok')
  assert.match(prior.result.summary, /^Starsza wiadomość od administracji\./)
  assert.ok(prior.result.summary.length >= 170 && prior.result.summary.length <= 210)
  assert.ok(prior.result.summary.includes(visit))
  assert.ok(prior.result.summary.includes(former))
  assert.ok(!prior.result.summary.includes(latest))
  const { state } = resolveMailbox({ op: 'compare', query: 'administracja' })
  assert.deepEqual(resolveMailbox({ op: 'read_previous' }, state), prior)
  assert.deepEqual(resolveMailbox({ op: 'read_previous' }, prior.state), prior)
})

test('prior deadline, reply and replay remain with the older message even if the sender is repeated', () => {
  const newer = resolveMailbox({ op: 'draft', query: 'administracja' })
  const prior = resolveMailbox({ op: 'read_previous' }, newer.state)
  assert.equal(resolveMailbox({ op: 'read_draft' }, prior.state).result.status, 'need_data')
  for (const hint of [{}, { query: 'administracji' }]) {
    const due = resolveMailbox({ op: 'deadline', ...hint }, prior.state)
    const draft = resolveMailbox({ op: 'draft', ...hint }, due.state)
    assert.deepEqual(draft.state, { selected: 'adm1', draft: 'adm1' })
    assert.deepEqual(resolveMailbox({ op: 'read_draft', ...hint }, draft.state), draft)
    for (const { result } of [due, draft]) {
      assert.equal(result.selected, 'adm1')
      assert.equal(result.status, 'ok')
      assert.match(result.summary, /starszą|starszej/)
      assert.ok(result.summary.includes(former))
      assert.ok(!result.summary.includes(latest))
      assert.ok(!result.summary.includes(visit))
      assert.ok(result.summary.length <= 210)
    }
    assert.match(draft.result.summary, /Niczego nie wysłano\.$/)
  }
})

test('reading the newest, searching and comparing restore the current deadline and retire the earlier draft', () => {
  const prior = resolveMailbox({ op: 'read_previous', query: 'administracja' }).state
  const oldDraft = resolveMailbox({ op: 'draft' }, prior).state
  for (const args of [{ op: 'read' }, { op: 'search', query: 'administracja' }, { op: 'compare' }]) {
    const restored = resolveMailbox(args, oldDraft)
    assert.deepEqual(restored, resolveMailbox({ ...args, query: 'administracja' }))
    assert.deepEqual(restored.state, { selected: 'adm2' })
    assert.equal(resolveMailbox({ op: 'deadline' }, restored.state).result.summary, 'Do ' + latest + '.')
    assert.equal(resolveMailbox({ op: 'read_draft' }, restored.state).result.status, 'need_data')
  }
  assert.equal(resolveMailbox({ op: 'deadline', query: 'biblioteka' }, oldDraft).result.selected, 'lib1')
})

test('missing earlier message cannot silently select a newer or unrelated source', () => {
  const saved = search('administracja').state
  for (const [query, status] of [['biblioteka', 'need_data'], ['odbiór', 'ambiguous'], ['bank', 'empty']]) {
    const { state, result } = resolveMailbox({ op: 'read_previous', query }, saved)
    assert.equal(result.status, status)
    assert.equal(state, undefined)
    assert.equal(result.selected, undefined)
    assert.equal(resolveMailbox({ op: 'deadline' }, state).result.status, 'need_data')
  }
})
