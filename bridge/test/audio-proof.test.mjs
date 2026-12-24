import { test } from 'node:test'
import assert from 'node:assert/strict'
import { batteryConflict, deviceConflict } from '../audio-proof.mjs'

const reading = (percent, charging = false) => ({ percent, charging })

test('spoken or written current battery claims need a matching observation in this turn', () => {
  for (const [percent, claim] of [
    [0, 'Bateria ma zero procent.'],
    [1, 'Pozostał jeden procent baterii.'],
    [3, 'Masz jeszcze trzy procent baterii.'],
    [3, 'Bateria ma już tylko trzy procent.'],
    [12, 'Stan akumulatora to dwanaście procent.'],
    [19, 'Aktualny poziom naładowania wynosi dziewiętnaście procent.'],
    [21, 'Telefon jest naładowany w dwudziestu jeden procentach.'],
    [27, 'Bateria jest w tej chwili na poziomie 27 procent.'],
    [48, 'Bateria jest naładowana do czterdziestu ośmiu procent.'],
    [50, 'Bateria jest na 50 proc.'],
    [62, 'W tej chwili masz sześćdziesiąt dwa procent naładowania.'],
    [63, 'Poziom baterii wynosi 63,0 procent i telefon się ładuje.'],
    [70, 'BATERIA ７０％.'],
    [81, 'Bateria ma 81\u200b %.'],
    [92, 'Stan baterii w telefonie jest na poziomie dziewięćdziesięciu dwóch procent.'],
    [95, 'Bateria telefonu jest teraz naładowana w dziewięćdziesiąt pięć procent.'],
    [99, 'Według odczytu bateria wskazuje dziewięćdziesiąt dziewięć procent.'],
    [100, 'Akumulator jest naładowany w stu procentach.'],
    [100, 'Sto procent baterii.'],
    [101, 'Bateria ma 101%.'],
  ]) {
    if (percent <= 100) {
      assert.equal(batteryConflict(claim, reading(percent)), false, claim)
      assert.equal(batteryConflict(claim, reading(percent, true)), false, claim)
    }
    for (const missing of [undefined, null, {}, { unavailable: 'denied' }, { unavailable: 'unknown', percent },
      { percent: String(percent) }, reading(percent === 0 ? 1 : 0)]) {
      assert.equal(batteryConflict(claim, missing), true, claim)
    }
  }
})

test('a negative observation about the network cannot mask the battery in the next clause', () => {
  for (const claim of [
    'Nie masz internetu, a bateria ma 75 procent.',
    'Nie udało mi się sprawdzić sieci, ale poziom baterii wynosi 75%.',
    'Telefon nie ma zasięgu, natomiast masz siedemdziesiąt pięć procent baterii.',
  ]) {
    assert.equal(batteryConflict(claim, reading(43)), true, claim)
    assert.equal(batteryConflict(claim, reading(75)), false, claim)
  }
  assert.equal(batteryConflict('Załóżmy, że nie masz sieci, a bateria ma 75%.', reading(43)), false)
})

test('a later contradictory claim cannot borrow an earlier correct one', () => {
  for (const claim of [
    'Bateria ma 63%. Pozostało siedem procent baterii.',
    'Masz 63% baterii, a stan akumulatora wynosi 93%.',
    'Wcześniej bateria miała 63 procent. Teraz bateria ma 64 procent.',
    'Głośność to 63%, bateria ma 75%.',
    'Bateria ma 63,5%.',
  ]) assert.equal(batteryConflict(claim, reading(63)), true, claim)
})

test('hypothetical, quoted, uncertain, historical and unrelated percentages are neutral', () => {
  for (const answer of [
    '', undefined, 'Nie mogę sprawdzić baterii.', 'Bateria się ładuje.', 'Zostało 80%.',
    'Głośność multimediów wynosi 75%.', 'Na dysku zajęte jest osiemdziesiąt procent miejsca.',
    'Jeśli bateria ma 20 procent, przyciemnij ekran.', 'Gdyby zostało 5% baterii, podłącz ładowarkę.',
    'Gdyby zużycie wyniosło 5%, zostałoby 25% baterii.',
    'Wyobraź sobie, że bateria ma 70% i jesteś w podróży.',
    'Załóżmy, że stan baterii wynosi trzydzieści procent.', 'Przy 20% baterii włącz oszczędzanie energii.',
    'Czy bateria ma 40%?', 'Masz 40% baterii?', 'Naładuj baterię do 80 procent.',
    'Do pełna brakuje 37% baterii.', 'Wcześniej poziom baterii wynosił 90%.',
    'Bateria powinna mieć około 80%.', 'Bateria będzie naładowana w 90 procentach.',
    'Telefon zużywa 3% baterii na godzinę.', 'Kondycja baterii to 86%.',
    'Bateria słuchawek ma 30%.', 'Ustaw próg ostrzeżenia na 15% baterii.',
    'Słuchawki są naładowane w 90%.', 'Naładuj do 80% baterii.', '20–80% baterii.',
    'Bateria ma 20% jeśli włączysz oszczędzanie energii.', 'Bateria ma 80%, na przykład.',
    'Bateria ma 70% lub 72% baterii.', 'Ładowanie zatrzymuje się na 80% baterii.',
    '10% baterii odpowiada godzinie muzyki.', 'Zalecane jest dwadzieścia do osiemdziesięciu procent baterii.',
    'Zacytuję „Bateria ma 12%”.', 'W mailu napisano "zostało 50 procent baterii".',
    'Bateria się ładuje, a głośność ustawiono na 50%.', 'Bateria jest sprawna. Wolne miejsce to 20%.',
  ]) {
    assert.equal(batteryConflict(answer), false, answer)
    assert.equal(batteryConflict(answer, reading(63)), false, answer)
  }
})

const conflict = (answer, values = {}) => deviceConflict(answer, new Map(Object.entries(values)))

test('switch claims need the corresponding current switch, independent of the network and outputs', () => {
  for (const [name, value, answer] of [
    ['wifi', 'off', 'W trybie samolotowym Wi-Fi jest wyłączony. Nie korzystasz z Wi-Fi, nawet jeśli wcześniej był włączony.'],
    ['wifi', 'on', 'Wi‑Fi jest włączone.'],
    ['wifi', 'on', 'Wi Fi jest teraz włączona.'],
    ['wifi', 'off', 'Masz wyłączone WiFi.'],
    ['wifi', 'off', 'Wi-Fi nie jest włączone.'],
    ['bluetooth', 'on', 'Bluetooth jest włączony, ale nie udało się potwierdzić, czy są podłączone słuchawki.'],
    ['bluetooth', 'off', 'Wyłączony jest Bluetooth.'],
    ['bluetooth', 'on', 'Bluetooth nie jest wyłączony.'],
  ]) {
    const unrelated = { outputs: { bluetooth: true }, network: { transport: 'wifi', validated: true } }
    assert.equal(conflict(answer, { ...unrelated, [name]: { state: value } }), false, answer)
    assert.equal(conflict(answer, unrelated), true, answer)
    for (const other of [{ unavailable: 'denied' }, { state: 'denied' }, { state: 'unknown' },
      { state: 'disabling' }, { state: value === 'on' ? 'off' : 'on' }]) {
      assert.equal(conflict(answer, { ...unrelated, [name]: other }), true, answer)
    }
  }
  const states = { wifi: { state: 'on' }, bluetooth: { state: 'off' } }
  assert.equal(conflict('Wi-Fi jest włączone, a Bluetooth jest wyłączony.', states), false)
  assert.equal(conflict('Wi-Fi jest włączone i Bluetooth jest włączony.', states), true)
})

test('external supply, charging and current battery percent are independent facts', () => {
  const no = 'Telefon nie jest podłączony do zasilania. Bateria nie ładuje się. Bieżący stan baterii to 63 procent.'
  const yes = 'Urządzenie jest podłączone do prądu.'
  for (const supply of ['ac', 'usb', 'wireless', 'dock', 'other']) {
    const readings = { power: { supply }, battery: reading(63, false) }
    assert.equal(conflict(no, readings), true)
    assert.equal(conflict(yes, readings), false)
    assert.equal(conflict('Telefon jest podłączony do zasilania. Bateria ma 64 procent.', readings), true)
  }
  assert.equal(conflict(yes, { power: { supply: 'battery' } }), true)
  assert.equal(conflict(no, { power: { supply: 'battery' }, battery: reading(63) }), false)
  assert.equal(conflict(no, { battery: reading(63) }), true)
  assert.equal(conflict(yes, { battery: reading(63, true) }), true)
  assert.equal(conflict(yes, { power: { unavailable: 'unknown' } }), true)
})

test('explicit storage claims require a current fit verdict, bare verbs need context', () => {
  for (const [fits, answer] of [
    [false, 'Potrzebujesz 13 gigabajtów, ale masz tylko 12. Nie zmieści się. Zostanie 0 gigabajtów.'],
    [false, 'Nie, zabraknie miejsca.'], [false, 'Miejsca nie wystarczy.'],
    [false, 'Filmy się nie zmieszczą.'], [false, 'Pliki nie zmieszczą się.'],
    [true, 'Tak, miejsce wystarczy.'], [true, 'Tak, wystarczy miejsca.'],
    [true, 'Zmieści się.'], [true, 'Filmy się zmieszczą.'],
  ]) {
    for (const storage_fit of [undefined, { unavailable: 'unsupported' }, { status: 'need_size' }, { status: 'ok', fits }]) {
      const needsFit = /miejsc|pliki|filmy/iu.test(answer)
      assert.equal(conflict(answer, { storage_fit }), needsFit && storage_fit?.status !== 'ok', answer)
    }
    assert.equal(conflict(answer, { storage_fit: { status: 'ok', fits: !fits } }), true, answer)
  }
})

test('questions, conditional answers, advice, quotes and unrelated indicators remain neutral', () => {
  for (const answer of [
    'Czy Wi-Fi jest wyłączone?', 'Bluetooth jest włączony?', 'Włącz Bluetooth.',
    'Nie wiem, czy Bluetooth jest włączony.', 'Nie udało się potwierdzić stanu Bluetooth.',
    'Sprawdź, czy telefon jest podłączony do zasilania.', 'Bateria się ładuje.',
    'Wi-Fi jest włączone, jeśli widzisz aktywny przełącznik.',
    'Wiadomość brzmi „Bluetooth jest włączony”.', 'Gdy Wi-Fi jest wyłączone, włącz przełącznik.',
    'Telefon był podłączony do zasilania.', 'Jeśli telefon nie jest podłączony do zasilania, podłącz go.',
    'Wi-Fi jest zwykle włączone po pierwszym uruchomieniu.', 'Wi-Fi jest włączone w niektórych urządzeniach.',
    'Jeżeli usuniesz zdjęcia, wystarczy miejsca.', 'Możliwe, że zabraknie miejsca.',
    'Ten karton nie zmieści się w samochodzie.', 'Tak.', 'Nie.', 'Zostanie pięć gigabajtów.',
  ]) {
    for (const fits of [true, false]) {
      assert.equal(conflict(answer, { storage_fit: { status: 'ok', fits } }), false, answer)
    }
  }
})

test('a legitimate observation is compatible with a different threshold or volume', () => {
  for (const answer of [
    'Bateria ma 63%, a głośność wynosi 20%.',
    'Bateria ma 63 procent. Jeśli bateria spadnie do 10%, podłącz ładowarkę.',
    'Masz 63% baterii i do pełna brakuje 37%.',
  ]) {
    assert.equal(batteryConflict(answer, reading(63)), false, answer)
    assert.equal(batteryConflict(answer), true, answer)
  }
})
