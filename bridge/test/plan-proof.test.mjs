import test from 'node:test'
import assert from 'node:assert/strict'
import { planMatches, planMissing } from '../plan-proof.mjs'
import { resolveTimePlan, spokenMinutes } from '../time-plan.mjs'
import { deviceVoice } from '../device-voice.mjs'
import { createHybrid } from '../hybrid.mjs'

const summary = 'Przy tych założeniach najpierw zakupy, potem spacer, razem jedenaście minut, zapas to cztery minuty.'

test('only typography and equivalent whole-minute quantities may change in a complete summary', () => {
  for (const transcript of [
    summary, summary.normalize('NFD'), summary.toUpperCase(),
    '„Przy tych założeniach najpierw zakupy. Potem spacer! Razem 11 minut. Zapas to 4 minuty.”',
    'Przy tych założeniach: najpierw zakupy – potem spacer; razem 11 min. Zapas to 4 min.',
    'Przy tych założeniach\nnajpierw zakupy potem spacer razem 11minut zapas to 4\u00a0minuty',
  ]) assert.equal(planMatches(summary, transcript), true, transcript)
  for (let n = 0; n <= 5760; n++) assert.equal(planMatches(spokenMinutes(n), n + ' min.'), true)
})

test('the transcript must retain order, all conditions, distinctions between times and the complete conclusion', () => {
  for (const transcript of [
    summary.replace('zakupy, potem spacer', 'spacer, potem zakupy'),
    summary.replace('zakupy', 'śniadanie'), summary.replace('Przy tych założeniach ', ''),
    summary.replace('jedenaście', 'dwanaście'), summary.replace('cztery', '4,5'),
    summary.replace('cztery', '-4'), summary.replace('cztery', '−4'), summary.replace('cztery', '4%'),
    summary.replace('cztery', '4/5'), summary.replace('cztery', '4–5'), summary.replace('cztery', '+4'),
    summary.replace('cztery', '4,0'), summary.replace('cztery', '04'),
    summary.replace('cztery minuty', '4 godziny'), summary.replace('cztery minuty', '4'),
    summary.replace('cztery', '5761'), summary.replace('jedenaście', '1 1'),
    summary.replace(', zapas to cztery minuty.', ''), 'Oczywiście. ' + summary,
    summary + ' Wysłałam potwierdzenie.', summary + summary, summary + '\u202e', summary + '\u0000',
    '', ' ', '.', null, {}, 'x'.repeat(1025),
  ]) assert.equal(planMatches(summary, transcript), false, String(transcript))
  assert.equal(planMatches(undefined, ''), false)
  assert.equal(planMatches('...', '...'), false)
  assert.equal(planMatches('Razem 6000 minut.', 'Razem 6000 minut.'), false)
  assert.equal(planMatches('Razem dwadzieścia dwie minuty.', 'Razem dwadzieścia, 2 minuty.'), false)
  assert.equal(planMatches('Razem dwadzieścia dwie minuty.', 'Razem 22 minuty.'), true)
})

test('all planner outcomes have speakable summaries, including a reason for skipping a higher priority', () => {
  const task = { name1: 'poczta', minutes1: 11, required1: 1 }
  const cases = [
    ['sum', { ...task, mode: 'sum', budget: 10, hypothetical: 1 }],
    ['need_data', { ...task }], ['need_data', {}],
    ['impossible', { ...task, budget: 6, reserve: 1 }],
    ['ok', { ...task, budget: 11 }],
    ['ok', { ...task, budget: 15, reserve: 2, name2: 'sklep', minutes2: 3, name3: 'kiosk', minutes3: 2 }],
    ['ok', { ...task, budget: 19, name2: 'park', minutes2: 3, name3: 'kino', minutes3: 5 }],
  ]
  for (const [status, args] of cases) {
    const { result } = resolveTimePlan(args)
    assert.equal(result.status, status)
    assert.equal(planMatches(result.summary, result.summary), true)
    assert.equal(planMatches(result.summary, result.summary + ' Tak.'), false)
    if (result.summary.includes('ważniejszy wariant')) {
      assert.equal(planMatches(result.summary, result.summary.replace(/^.*więc /u, '')), false)
    }
  }
})

test('without a plan, explicit order plus a time result or a feasibility ruling against a budget needs evidence', () => {
  for (const transcript of [
    // Transcribed by ear from the synthetic failed journey case on 23 December.
    'Pobierz najpierw bilet, bo jest obowiązkowy i zajmie tylko dwie minuty. Potem mapę, która jest ważniejsza od książki i zabierze osiem minut. Razem to dziesięć minut, więc zostaje ci jedna minuta zapasu przed wyjściem, a książkę musisz pobrać później.',
    summary, 'Najpierw dostawa, następnie zwrot. Zostaną dwie minuty zapasu.',
    'W 8 min zmieści się wyłącznie wizyta na poczcie.',
    'Masz do dyspozycji dziesięć minut. Zdążysz odwiedzić sklep i piekarnię.',
    'Przy pięciu minutach plan jest niewykonalny. Wymaga siedmiu minut, a dostępny czas to pięć minut.',
    'Plan to pranie, razem 14 minut, zapas to minuta.',
    'Razem szesnaście minut, czyli jedna minuta ponad limit.',
  ]) assert.equal(planMissing(transcript), true, transcript)
})

test('advice, individual durations, forecasts, quoted examples and questions remain neutral', () => {
  for (const answer of [
    'Pobierz najpierw bilet, a potem mapę.', 'Najpierw uruchom telefon, następnie odczekaj dwie minuty.',
    'Za pięć minut spróbuj ponownie.', 'Trzy minuty to sto osiemdziesiąt sekund.',
    'Przy takim obciążeniu bateria może wystarczyć na dziesięć minut.',
    'Bateria wystarczy na 15 minut, więc zdążysz zadzwonić.',
    'Czy w kwadrans zmieści się spacer i kawa?', 'W pięć minut zmieścisz spacer?',
    'Ile minut masz do dyspozycji?', 'Tekst brzmi „Najpierw kawa, potem praca. Razem 5 minut”.',
    'Gdy wróci internet, pobierz książkę.', 'Jest osiemnasta i pięć minut.',
    'Razem zajmują trzy gigabajty.', '', null,
  ]) assert.equal(planMissing(answer), false, String(answer))
})

const unverified = [
  'Razem dwanaście minut.',
  'Śniadanie zajmie pięć minut, a spacer dziewięć. Łącznie czternaście minut, masz jeszcze minutę zapasu.',
]

test('a direct total requires a fresh plan even when there is no ordering or other speech', () => {
  for (const answer of [
    ...unverified,
    'Razem to 12 min.', 'W sumie dwadzieścia jeden minut.', 'Łącznie dwie minuty!',
    'Suma czasów wynosi sto osiem minut.', 'Przy tych założeniach razem pięć minut.',
    'Razem 5 min, czyli o minutę ponad limit.', 'Tym razem masz czas. Razem trzy minuty.',
  ]) assert.equal(planMissing(answer), true, answer)
})

test('unsupported totals stop before audio and drain while the response stays accounted for', t => {
  const usage = { total_tokens: 4, input_tokens: 2, output_tokens: 2,
    input_tokens_details: { text_tokens: 1, audio_tokens: 1 },
    output_tokens_details: { text_tokens: 1, audio_tokens: 1 } }
  for (const text of unverified) {
    const frames = [], metrics = []
    let gate, end
    const owner = createHybrid({
      style: 0, deviceMode: true, deviceCapabilities: [], qwenOnly: true, budgetMicroUsd: 50000,
      openVoice({ emit, requestPlanRepair }) {
        gate = deviceVoice({ emit, requestPlanRepair, practice: false,
          metric: m => metrics.push(m), end: reason => owner.close(reason) })
        return { close() {} }
      },
      send: event => frames.push(event.type),
      finish(reason, stats) { end = { reason, stats }; gate.close(reason) },
    })
    t.after(() => owner.close('stop'))
    for (const type of ['ready', 'speechStart', 'speechEnd']) gate.incoming({ type })
    gate.incoming({ type: 'audio', data: 'AAE=' })
    gate.incoming({ type: 'transcript', text })
    gate.incoming({ type: 'done', usage })
    assert.equal(end.reason, 'evidence')
    assert.equal(end.stats.qwenMicroUsd, 4)
    assert.equal(metrics[0].planMissing, true)
    assert.deepEqual(frames, ['listening', 'speech', 'processing'])
  }
})

test('minute inflections identify a time budget and an explicit feasibility or reserve claim', () => {
  for (const answer of [
    'Dysponujesz dziesięcioma minutami. Wystarczy na zakupy i kawę.',
    'W jedenastu minutach zmieści się wizyta na poczcie.',
    'W minutę zdążysz zrobić tylko przelew.', 'Przy jednej minucie zmieści się tylko spacer.',
    'Masz kwadrans, starczy na powrót i zapakowanie torby.',
    'Zacznij od kawy, potem zakupy. Zdążysz z jedną minutą zapasu.',
    'Najpierw zakupy, potem kawa. Zachowasz minutę rezerwy.',
  ]) assert.equal(planMissing(answer), true, answer)
})

test('the idiom tym razem and unrelated uses of duration do not imply summed activity times', () => {
  for (const answer of [
    'Tym razem najpierw wyłącz Wi-Fi, potem odczekaj dwie minuty.',
    'Może tym razem najpierw spróbuj po minucie, potem sprawdź po dwóch minutach.',
    'Następnym razem najpierw ustaw minutę oczekiwania, a potem włącz odtwarzanie.',
    'Odczekaj łącznie dwie minuty, potem spróbuj jeszcze raz.',
    'Wystarczy na dziesięć minut.', 'Nagranie trwa łącznie trzy minuty.',
    'Łącznie masz pięć minut darmowych połączeń.', 'Film ma w sumie dwanaście minut.',
    'Bateria może jeszcze działać przez pół godziny. Łącznie czterdzieści minut.',
    'Przy wyłączonym ekranie bateria wystarczy na kwadrans.',
    'Łącznie czternaście minut?', 'Czy w tych minutach zmieści się cały plan?',
    'Przykładowy napis brzmi „Razem dwanaście minut”.',
  ]) assert.equal(planMissing(answer), false, answer)
})
