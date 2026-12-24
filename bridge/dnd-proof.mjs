// Only an explicit statement about the current interruption filter. Neither
// the ringtone setting nor the level of any audio stream establishes its mode.
const qualified = /\b(?:czy|jesli|jezeli|gdy\w*|kiedy|zaloz\w*|hipotetycz\w*|chyba|mozliwe|byc moze|prawdopodobnie|raczej|nie wiem|wydaje sie|nie jestem pew\w*|nie moge potwierdzic|sprawdz|upewnij sie|przyklad\w*|cytat)\b/u
const direct = /^(?:tryb |funkcja )?(?:nie przeszkadzac|dnd) (?:(nie )?jest )?(wlaczon[aye]|wylaczon[aye]|aktywn[aye]|nieaktywn[aye])(?: dla wszystkich)?$/u
const reverse = /^(?:(nie )?(?:masz|jest) )?((?:wlaczon|wylaczon|aktywn|nieaktywn)(?:[aye]|ego|ej)) (?:jest )?(?:trybu? |funkcj[aei] )?(?:nie przeszkadzac|dnd)$/u

export function dndConflict(text, readings) {
  if (typeof text !== 'string' || text.length > 8192) return false
  const dnd = readings.get('volume')?.dnd
  const actual = dnd === 'all' ? false : ['priority', 'alarms', 'none'].includes(dnd) ? true : undefined
  const clean = text.normalize('NFKC').toLowerCase().replace(/\p{Cf}/gu, '')
    .normalize('NFD').replace(/\p{M}/gu, '').replaceAll('ł', 'l')
    .replace(/[„“"«‘']\s*nie przeszkadzac\s*[”"»’'“]/gu, 'nie przeszkadzac')
    .replace(/„[^”“]*[”“]|«[^»]*»|"[^"]*"|“[^”]*”|‘[^’]*’|'[^']*'/gu, ' przytoczenie ')
  for (const sentence of clean.split(/(?<=[!?;.])/u)) {
    if (sentence.endsWith('?') || qualified.test(sentence)) continue
    const line = sentence.replace(/[^a-z,]+/gu, ' ').trim()
    for (const part of line.split(/,| (?:a|ale|i|oraz|natomiast) /u)) {
      const clause = part.replace(/\b(?:teraz|obecnie|aktualnie|juz|nadal|w tej chwili)\b/gu, ' ')
        .replace(/\s+/gu, ' ').trim().replace(/^(?:na|w) (?:(?:twoim|tym) )?telefonie /u, '')
      const claim = direct.exec(clause) ?? reverse.exec(clause)
      if (!claim) continue
      const enabled = /^(?:wlaczon|aktywn)/u.test(claim[2]) !== Boolean(claim[1])
      if (enabled !== actual) return true
    }
  }
  return false
}
