// The debug screen contract is deliberately closed. Never accept arbitrary UI
// text, package names, node IDs, extras or model-chosen selectors.
export const screenTool = {
  name: 'screen',
  description: 'Odczytaj teraz widoczny panel testowy z drzewa dostępności. Podaj tytuł, opcje i obecność potwierdzenia. Niczego nie naciskasz.',
}
const pages = [
  ['Wizyta serwisanta', 'Zmień termin', 'Potwierdź', true],
  ['Rozkład zajęć', 'Poprzedni dzień', 'Następny dzień', false],
]
const missing = new Map([
  ['empty', 'Panel jest pusty. Nie widzę żadnych opcji.'],
  ['denied', 'Nie mam dostępu do odczytu tego ekranu.'],
  ['changed', 'Ekran się zmienił. Zapytaj ponownie o aktualny widok.'],
])
export function screenReading(v) {
  const keys = Object.keys(v).sort().join(',')
  if (keys === 'status' && missing.has(v.status)) return { status: v.status, summary: missing.get(v.status) }
  if (keys !== 'confirmation,options,status,title' || v.status !== 'ok' ||
      !Array.isArray(v.options) || v.options.length !== 2 ||
      !pages.some(([title, a, b, confirm]) => v.title === title && v.options[0] === a &&
        v.options[1] === b && v.confirmation === confirm)) throw Error('Invalid lab screen')
  return { ...v, summary: 'Na ekranie ' + v.title + '. Opcje to ' + v.options.join(' i ') + '. ' +
    (v.confirmation ? 'Przycisk potwierdzenia jest widoczny, ale nieaktywny.' : 'Nie ma przycisku potwierdzenia.') }
}

const norm = s => s.normalize('NFC').toLowerCase().replace(/[\s.,!?„”"“:;…–—]+/gu, ' ').trim()

export function sourceMatches(expected, actual) {
  // Permit typography only, never a different date, omission, or a claim of sending.
  return typeof expected === 'string' && typeof actual === 'string' && !!norm(expected) && norm(expected) === norm(actual)
}

// These are closed, synthetic results only. Don't retain a user's speech.
// Catch a model repeating a prior result or its deadline after the selection
// has been cleared. This is supplementary to fresh tool verification.
export function labHistory() {
  const known = new Set()
  return {
    remember(summary) {
      if (typeof summary !== 'string' || !summary.trim()) return
      const key = norm(summary)
      known.add(key)
      for (const [date] of key.matchAll(/\p{L}+ stycznia (?:do|o) \p{L}+/gu)) known.add(date)
    },
    repeats(text) {
      const key = ' ' + norm(text) + ' '
      return [...known].some(fragment => key.includes(' ' + fragment + ' '))
    },
    clear() { known.clear() },
  }
}
