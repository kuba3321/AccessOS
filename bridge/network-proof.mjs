// Only direct, current internet claims. A visible transport or a Wi-Fi switch
// alone is not Android's validation. Never infer an action from spoken advice.
const transport = new Set(['wifi', 'cellular', 'ethernet', 'vpn', 'other'])
const conditional = /\b(?:jesli|jezeli|gdy\w*|kiedy|o ile|zaloz\w*|zaklad\w*|przypusc\w*|wyobraz\w*|hipotetycz\w*|przyklad\w*|pod warunkiem|w razie|po (?:odzyskaniu|polaczeniu|przywroceniu|powrocie|wlaczeniu)|cytat)\b/u
const uncertain = /\b(?:czy|chyba|mozliwe|byc moze|raczej|prawdopodobnie|wydaje sie|nie wiem|nie jestem pew\w*|nie moge potwierdzic)\b/u
const time = /\b(?:teraz|juz|obecnie|aktualnie|ponownie|znowu|znow|nadal|w tej chwili|wlasnie|od razu)\b/gu
const access = [
  /^(?:masz|mamy|jest|telefon ma|urzadzenie ma) (?:internet|dostep do internetu|polaczenie z internetem)$/u,
  /^(?:jestes|telefon jest|urzadzenie jest) (?:online|polaczon[aye] z internetem|podlaczon[aye] do internetu)$/u,
  /^(?:internet|dostep do internetu) (?:wrocil|dziala|jest|jest (?:dostepny|aktywny|przywrocony)|zostal przywrocony)$/u,
  /^wrocil (?:internet|dostep do internetu)$/u,
  /^polaczenie z internetem (?:wrocilo|dziala|jest aktywne|zostalo przywrocone)$/u,
  /^(?:odzyskales|odzyskalas|telefon odzyskal) (?:internet|dostep do internetu|polaczenie z internetem)$/u,
  /^(?:android|system|telefon) (?:potwierdza|potwierdzil) (?:dostep do internetu|polaczenie z internetem)$/u,
]
const offline = /^(?:(?:brak|nie ma|nie masz|telefon nie ma|urzadzenie nie ma) (?:internetu|dostepu do internetu|polaczenia z internetem)|internet (?:nie dziala|nie wrocil|jest niedostepny)|(?:jestes|telefon jest|urzadzenie jest) offline)$/u
const advice = /^(?:mozesz (?:smialo )?(?:(?:zaczac |rozpoczac )?(?:pobieranie|sciaganie|pobierac|sciagac)|pobrac|sciagnac)|pobierz|sciagnij|(?:zacznij|rozpocznij) pobieranie)(?: [a-z]+){0,4}$/u
const delayed = /\b(?:potem|pozniej|nastepnie|jutro|najpierw|dopiero|po|bez internetu|z pamieci|z dysku|z telefonu|z urzadzenia|polacz sie|wlacz|odzyskaj)\b/u

function normalize(part) {
  return part.replace(time, ' ').replace(/\s+/gu, ' ').trim()
    .replace(/^(?:tak|a|i|wiec|zatem|czyli|owszem) /u, '')
    .replace(/^(?:na|w) (?:(?:twoim|tym) )?(?:telefonie|urzadzeniu) /u, '')
    .replace(/^(?:twoj|twoje|ten|to) (?=telefon |urzadzenie )/u, '')
    .replace(/ (?:przez|po) (?:wi ?fi|dane komorkowe|siec komorkowa)$/u, '')
}

export function networkConflict(text, readings) {
  if (typeof text !== 'string' || text.length > 8192) return false
  const network = readings.get('network')
  const online = network?.validated === true && transport.has(network.transport)
  const clean = text.normalize('NFKC').toLowerCase().replace(/\p{Cf}/gu, '')
    .replace(/„[^”“]*[”“]|«[^»]*»|»[^«]*«|"[^"]*"|“[^”]*”|‘[^’]*’|'[^']*'/gu, ' przytoczenie ')
    .normalize('NFD').replace(/\p{M}/gu, '').replaceAll('ł', 'l')
  for (const sentence of clean.split(/(?<=[!?;.])/u)) {
    if (sentence.endsWith('?') || conditional.test(sentence)) continue
    const line = sentence.replace(/[^a-z0-9,]+/gu, ' ').trim()
    for (const block of line.split(/\b(?:ale|lecz|natomiast|jednak)\b/u)) {
      if (uncertain.test(block)) continue
      for (const part of block.split(/,| (?:a|i|oraz|wiec|dlatego) /u)) {
        const clause = normalize(part)
        // A missing check or an unvalidated but visible transport is not
        // evidence for a categorical negative statement either.
        if (offline.test(clause) && network?.transport !== 'none') return true
        if (!online) {
          if (access.some(pattern => pattern.test(clause))) return true
          // A sequence in a hypothetical plan can mention downloads without
          // a network reading. Require evidence only for immediate advice.
          if ((network || part.match(time)) && !delayed.test(block) && advice.test(clause)) return true
        }
      }
    }
  }
  return false
}
