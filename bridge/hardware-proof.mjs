// Only direct, present-tense hardware claims. Never infer a permission, an
// active switch or a working device from a PackageManager feature flag.
const flags = { C: 'has_camera', F: 'has_flash', M: 'has_microphone', N: 'has_nfc' }
const conditional = /\b(?:jesli|jezeli|gdy\w*|kiedy|zaloz\w*|przypusc\w*|hipotetycz\w*|przyklad\w*|cytat)\b/u
const indirect = /\b(?:czy|chyba|prawdopodobnie|mozliwe|byc moze|raczej|zwykle|wydaje sie|nie wiem|nie jestem pew\w*|nie moge potwierdzic)\b/u
const device = /^(?:(?:twoj|twoje|ten|to|pana|pani) )?(?:telefon|smartfon|urzadzenie|model|emulator) /u
const location = /\b(?:w|na) (?:(?:twoim|tym|swoim|pana|pani) )?(?:telefonie|smartfonie|urzadzeniu|modelu|emulatorze)\b/gu
const positive = /^(?:ma|masz|posiada|posiadasz|jest|sa|znajduj(?:e|a) sie|(?:jest |zostal[oa]? )?wyposazon[yea] (?:jest )?w) ([CFMNBD]+)$/u
const negative = /^(?:nie ma|nie masz|nie posiada|nie posiadasz|brak|brakuje) ([CFMNBD]+)$/u
const present = /^([CFMNBD]+) (?:tak|jest|sa|(?:jest |sa )?(?:obecn[yaei]|wbudowan[yae]|na wyposazeniu))$/u
const absent = /^([CFMNBD]+) (?:nie|brak|brakuje|nie ma|nie masz|(?:jest |sa )?nieobecn[yaei]|nie (?:jest|sa) (?:obecn[yaei]|wbudowan[yae]))$/u

// Uppercase markers cannot originate in the lowercased input. Preserve the
// subject of a list, including "aparat z lampą błyskową i mikrofon".
function hardwareNames(sentence) {
  return sentence.replace(/\b(?:aparat(?:u|em|y|ow)?(?: fotograficzn\w*)?|kamerk?[aey])\b/gu, 'C')
    .replace(/\b(?:lamp[aey] blyskow(?:a|e|ej)|flesz(?:a|em)?|flash(?:a|em)?)\b/gu, 'F')
    .replace(/\bmikrofon(?:u|em|y|ow)?\b/gu, 'M')
    .replace(/\b(?:(?:modul[uy]?|czytnik[a]?|technologi[aei]|funkcj[aei]|obslug[aei]) )?nfc\b/gu, 'N')
    .replace(/\b(?:wbudowan\w*|fizyczn\w*) (?=[CFMN]\b)/gu, '')
    .replace(/\bC z (?:F|lampa)\b/gu, 'B')
    .replace(/\bC bez (?:F|lampy)\b/gu, 'D')
    .replace(/\b(?:jak i|a takze)\b/gu, 'oraz')
    .replace(/(?<=[CFMNBD])(?:, *(?:(?:i|oraz|ani) )?| (?:i|oraz|ani) )(?=[CFMNBD]\b)(?![CFMNBD] (?:nie |jest ))/gu, '')
    .replace(/\bani (?=[CFMNBD]+\b)/gu, '')
}

function claim(part) {
  const clause = part.replace(location, ' ').replace(/\s+/gu, ' ').trim()
    .replace(/^(?:tak|owszem|rzeczywiscie|czyli|a|i|oraz|tez) /u, '').replace(device, '')
    .replace(/\b(?:takze|tez|rowniez|zarowno|faktycznie|rzeczywiscie|obecnie)\b/gu, '')
    .replace(/\s+/gu, ' ').trim()
  const yes = positive.exec(clause) ?? present.exec(clause)
  if (yes) return [yes[1], true]
  const no = negative.exec(clause) ?? absent.exec(clause)
  if (no) return [no[1], false]
  if (/^(?:(?:obsluguje|wspiera) N|N (?:jest )?(?:obslugiwane|wspierane))$/u.test(clause)) return ['N', true]
  if (/^(?:nie (?:obsluguje|wspiera) N|N nie jest (?:obslugiwane|wspierane))$/u.test(clause)) return ['N', false]
}

export function hardwareConflict(text, readings) {
  if (typeof text !== 'string' || text.length > 8192) return false
  const system = readings.get('system')
  const actual = key => system && !Object.hasOwn(system, 'unavailable') && Object.hasOwn(system, key)
    ? system[key] : undefined
  const clean = text.normalize('NFKC').toLowerCase().replace(/\p{Cf}/gu, '')
    .replace(/„[^”“]*[”“]|«[^»]*»|»[^«]*«|"[^"]*"|“[^”]*”|‘[^’]*’|'[^']*'/gu, ' przytoczenie ')
    .normalize('NFD').replace(/\p{M}/gu, '').replaceAll('ł', 'l')
    .replace(/\b(?:n[ \p{Pd}.]*f[ \p{Pd}.]*c|en ef ce)\b/gu, 'nfc')
  for (const sentence of clean.split(/(?<=[!?;.])/u)) {
    if (sentence.endsWith('?') || conditional.test(sentence)) continue
    const line = sentence.replace(/[^a-z0-9,]+/gu, ' ').replace(/\s*,\s*/gu, ', ').trim()
    for (const block of hardwareNames(line).split(/\b(?:ale|lecz|natomiast|jednak)\b/u)) {
      if (indirect.test(block)) continue
      for (const part of block.split(/,| (?:a|i|oraz) /u)) {
        const assertion = claim(part)
        if (!assertion) continue
        const [names, expected] = assertion
        for (const name of names) {
          if (name === 'B' || name === 'D') {
            // With/without flash. A missing camera OR a missing flash suffices
            // for "nie ma aparatu z lampą". Feature flags cannot prove pairing.
            const camera = actual('has_camera'), flash = actual('has_flash')
            const withFlash = name === 'B'
            if (expected ? camera !== true || flash !== withFlash : camera !== false && flash !== !withFlash) return true
          } else if (actual(flags[name]) !== expected) return true
        }
      }
    }
  }
  return false
}
