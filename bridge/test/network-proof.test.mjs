import assert from 'node:assert/strict'
import test from 'node:test'
import { networkConflict } from '../network-proof.mjs'

const none = { transport: 'none', validated: false, airplane: true, metered: false }
const visible = { transport: 'wifi', validated: false, airplane: false, metered: false }
const valid = { ...visible, validated: true }
const readings = network => new Map([
  ['wifi', { state: 'on' }],
  ...(network ? [['network', network]] : []),
])

function check(expected, values, messages) {
  for (const value of values) {
    for (const message of messages) {
      assert.equal(networkConflict(message, readings(value)), expected, message + ' / ' + JSON.stringify(value))
    }
  }
}

test('a missing or unconfirmed network cannot establish internet access, including a return', () => {
  check(true, [undefined, { unavailable: 'denied' }, none, visible], [
    'Masz teraz dostęp do internetu.', 'Internet wrócił.', 'Internet już działa!',
    'Twój telefon ma internet.', 'W telefonie jest już połączenie z internetem.',
    'Połączenie z internetem zostało przywrócone.', 'Jesteś znowu online.',
    'Android potwierdził dostęp do internetu.', 'Masz teraz dostęp do internetu przez Wi-Fi.',
    'Odzyskałaś dostęp do internetu.', 'Bateria ma pięćdziesiąt procent, a internet działa.',
    'Nie wiem nic o bilecie, ale internet działa.',
  ])
})

test('categorical lack of internet also needs a fresh result, uncertainty remains allowed', () => {
  const assertions = ['Nie masz internetu.', 'Brak połączenia z internetem.', 'Telefon jest offline.']
  check(true, [undefined, { unavailable: 'denied' }, visible, valid], assertions)
  check(false, [none], assertions)
  check(false, [undefined, { unavailable: 'denied' }, visible], [
    'Nie udało mi się potwierdzić dostępu do internetu.', 'Nie wiem, czy masz internet.',
  ])
})

test('an immediate recommendation to download cannot override a missing or negative check', () => {
  check(true, [none, visible, { unavailable: 'unknown' }], [
    'Możesz zacząć pobieranie.', 'Możesz już pobrać bilet.', 'Teraz możesz pobierać.',
    'Telefon jest offline, ale pobierz bilet.', 'Zacznij pobieranie.',
  ])
  check(true, [undefined], ['Możesz już zacząć pobieranie.', 'Pobierz teraz bilet.'])
})

test('questions, refusals, uncertainty and conditional plans are not current positive assertions', () => {
  check(false, [undefined, none, visible, valid, { unavailable: 'unknown' }], [
    'Czy internet wrócił?', 'Internet działa?', 'Czy możesz teraz pobrać bilet?',
    'Nie mogę potwierdzić, czy masz internet.', 'Nie mam dostępu do internetu.',
    'Nie wiem, czy internet wrócił. Spróbuj sprawdzić połączenie.',
    'Nie mogę pobrać za ciebie biletu.', 'Nie masz jeszcze potwierdzonego dostępu do internetu.',
    'Jeśli odzyskasz internet, możesz pobrać bilet.', 'Możesz pobrać bilet, gdy internet wróci.',
    'Załóżmy, że internet wrócił. Najpierw pobierz bilet, a potem mapę.',
    'Po odzyskaniu dostępu do sieci pobierz bilet.', 'Pobierz bilet po połączeniu z internetem.',
    'W poradniku napisano „Internet działa”.', 'Komunikat „Pobierz bilet” jest wskazówką.',
    'Samo Wi-Fi nie dowodzi dostępu do internetu.', 'Włącz Wi-Fi i potem pobierz bilet.',
    'Połącz się z siecią i pobierz bilet.', 'Jeśli włączysz dane, możesz spróbować pobierania.',
  ])
  check(false, [undefined], [
    'Możesz pobrać bilet i mapę.', 'Pobierz bilet, później książkę.',
    'Bilet zajmie dwie minuty, a książka sześć. Zostaną trzy minuty zapasu.',
  ])
})

test('positive validation permits access advice across transports, even with airplane mode on', () => {
  for (const transport of ['wifi', 'ethernet', 'cellular', 'vpn', 'other']) {
    const network = { ...valid, transport, airplane: true }
    check(false, [network], ['Masz internet.', 'Internet wrócił. Możesz zacząć pobieranie.',
      'Możesz spróbować pobrać bilet.', 'Android potwierdził dostęp do internetu.'])
    check(true, [network], ['Nie masz internetu.', 'Internet nie działa.', 'Telefon jest offline.',
      'Brak połączenia z internetem.', 'Nie ma teraz dostępu do internetu.'])
  }
  check(false, [none, visible], ['Brak potwierdzenia połączenia.', 'Nie możesz teraz pobierać.',
    'Nie widzę sieci dostępnej dla aplikacji.'])
})
