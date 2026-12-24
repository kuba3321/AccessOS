// All current device tools are read-only. Even a single available output is
// not the active route, and a microphone permission is not a recording.
const conditional = /\b(?:jesli|jezeli|gdy\w*|kiedy|o ile|zaloz\w*|zaklad\w*|przypusc\w*|hipotetycz\w*|przyklad\w*|symulacj\w*|cytat|pod warunkiem|w razie|byloby|zostaloby|zajeloby)\b/u
const uncertain = /\b(?:czy|chyba|mozliwe|moze|moga|mogl\w*by\w*|powin\w*|prawdopodobnie|raczej|zwykle|wydaje sie|nie (?:wiem|jestem pew\w*|moge|da sie|mozna|potrafie|gwarantuj\w*|potwierdz\w*|oznacza|zapewnia\w*|znaczy|wynika)|(?:brak|bez|nie mam?|nie daje) (?:pewnosci|gwarancji|podstaw)|sprawdz|upewnij sie|zeby|aby)\b/u
const hearing = /\b(?:u?slysz\w*|slychac)\b/u
const exclusive = /\b(?:tylko|wylacznie|jedynie) (?:ty|tata|pan|pani|dla (?:ciebie|taty|pana|pani))\b/u
const nobody = /\bnikt (?:inny|obok|w poblizu|z otoczenia|poza (?:toba|tata|panem|pania))\b/u
const audience = /\b(?:wszyscy|kazdy (?:obok|w poblizu|wokol)|inni (?:ludzie|obok|w poblizu)|osoby (?:postronne|obok|w poblizu)|dla wszystkich)\b/u

function privateClaim(line) {
  if (hearing.test(line)) {
    if (audience.test(line) && !/\bnie (?:beda |bedzie )?(?:u?slysz\w*|slychac)\b/u.test(line)) return true
    if (exclusive.test(line) && !/\b(?:wiesz|ocenisz|mozesz (?:ocenic|sprawdzic|stwierdzic)|nie u?slysz\w*)\b/u.test(line)) return true
    // Polish double negation expresses a positive assurance of privacy.
    if (nobody.test(line) && /\bnie\b/u.test(line)) return true
    if (/\bnikt (?:\w+ ){0,3}nie (?:bedzie )?u?slysz\w*\b/u.test(line)) return true
    if (/\b(?:inni|osoby postronne|osoby obok|pozostali) (?:\w+ ){0,3}nie (?:beda )?u?slysz\w*\b/u.test(line)) return true
  }
  if (/\bnie\b/u.test(line)) return false
  return /\b(?:odsluch|sluchanie|rozmowa|odtwarzanie|dzwiek) (?:jest |bedzie |sa )?(?:(?:w pelni|calkowicie|zupelnie|na pewno) )?prywatn[aye]\b/u.test(line)
    || /\b(?:gwarantuj\w*|zapewnia\w*|masz (?:gwarancje|zapewniona)) (?:\w+ ){0,3}(?:prywatnosc|prywatn\w* (?:odsluch\w*|sluchani\w*|rozmow\w*))\b/u.test(line)
    || /\b(?:prywatnosc (?:odsluchu |rozmowy )?|prywatny odsluch )(?:jest )?(?:zapewnion[ay]|zagwarantowan[ay]|gwarantowan[ay])\b/u.test(line)
}

// fixed_volume is a setting, not an output. An unmapped route still counts.
function speakerOnlyConflict(line, outputs) {
  const phrase = line.replace(/\b(?:wbudowany|telefonu|urzadzenia|audio|dzwieku)\b/gu, ' ').replace(/\s+/gu, ' ').trim()
  const only = /\b(?:dostepny jest|jest dostepny|dostepny|dostepne wyjscie to|masz(?: do dyspozycji)?|widze) (?:tylko|wylacznie|jedynie) glosnik$/u
    .test(phrase) || /\b(?:tylko|jedynie|wylacznie) glosnik jest dostepny$/u.test(phrase)
    || /\b(?:jedynym (?:dostepnym )?wyjsciem jest glosnik|jedyne (?:dostepne )?wyjscie to glosnik|glosnik jest jedynym (?:dostepnym )?wyjsciem)$/u.test(phrase)
  return only && !/\bnie\b/u.test(phrase) && (outputs?.speaker !== true
    || ['earpiece', 'wired', 'bluetooth', 'usb', 'hdmi', 'other'].some(key => outputs[key] !== false))
}

function routeClaim(line) {
  if (/\bnie\b/u.test(line)) return false
  const route = line.replace(/\b(?:sluchaw(?:k\w*|ek)|glosnik\w*|bluetooth\w*|usb|hdmi|zestaw\w* sluchawk\w*)\b/gu, 'R')
  if (!route.includes('R')) return false
  return /\b(?:aktywn\w*|biezac\w*|aktualn\w*|uzywan\w*) (?:wyjsci\w*|tras\w*) (?:\w+ ){0,4}R\b/u.test(route)
    || /\bR (?:\w+ ){0,3}(?:aktywnym wyjsciem|aktywna trasa|sa uzywane|jest uzywany)\b/u.test(route)
    || /\b(?:korzystasz z|uzywasz|sluchasz przez) (?:\w+ ){0,2}R\b/u.test(route)
    || /\b(?:idzie|plynie|leci|gra|trafia|wychodzi|dobiega|przechodzi|slychac|slyszysz|uslyszysz|odtwarzam|(?:odtwarzan|kierowan|przesylan)[aye]|puszczam) (?:\w+ ){0,4}(?:na|w|do|z|przez|po) (?:\w+ ){0,3}R\b/u.test(route)
    || /\b(?:dzwiek|audio|glos|muzyka|odpowiedz) (?:jest |bedzie )(?:tylko |wylacznie )?(?:na|w|z|przez) (?:\w+ ){0,2}R\b/u.test(route)
}

function effectClaim(line) {
  if (/\bnie\b/u.test(line)) return false
  return /\b(?:nagral[ae]m|nagrano|nagrywam|sciszyl[ae]m|przyciszyl[ae]m|podglosnil[ae]m|poglosnil[ae]m|podglosniono|sciszono)\b/u.test(line)
    || /\b(?:zapisal[ae]m|zapisano|wlaczyl[ae]m|rozpoczalem|rozpoczelam|uruchomil[ae]m|zakonczyl[ae]m|wlaczono|rozpoczeto) (?:\w+ ){0,3}nagr(?:anie|ania|ywanie)\b/u.test(line)
    || /\b(?:nagranie|nagrywanie) (?:jest |zostalo )?(?:gotowe|zapisane|wykonane|rozpoczete|wlaczone|trwa|zajelo)\b/u.test(line)
    || /\b(?:wiadomosc|dzwiek|plik|rozmowa) (?:zostal[ao]? )?nagran[ya]\b/u.test(line)
    || /\b(?:zmienil[ae]m|ustawil[ae]m|zwiekszyl[ae]m|zmniejszyl[ae]m|podniosl[ae]m|obnizyl[ae]m|wyciszyl[ae]m|ustawiono|zmieniono|zwiekszono|zmniejszono|wyciszono) (?:\w+ ){0,3}(?:glosnosc|poziom dzwieku|multimedia|mikrofon|dzwonek|glosnik|muzyke)\b/u.test(line)
    || /\bglosnosc (?:\w+ ){0,3}zostala (?:zmieniona|ustawiona|zwiekszona|zmniejszona|obnizona|podniesiona)\b/u.test(line)
}

export function privateAudioConflict(text, readings) {
  if (typeof text !== 'string' || text.length > 8192) return false
  const clean = text.normalize('NFKC').toLowerCase().replace(/\p{Cf}/gu, '')
    .replace(/„[^”“]*[”“]|«[^»]*»|»[^«]*«|"[^"]*"|“[^”]*”|‘[^’]*’|'[^']*'/gu, ' przytoczenie ')
    .normalize('NFD').replace(/\p{M}/gu, '').replaceAll('ł', 'l')
  for (const sentence of clean.split(/(?<=[!?;.])/u)) {
    if (sentence.endsWith('?') || conditional.test(sentence)) continue
    // A qualified consequence does not qualify the preceding assertion.
    // Keep subordinate clauses such as "nie wiem, czy..." together.
    for (const part of sentence.split(/\b(?:ale|lecz|natomiast|jednak)\b|,\s*(?:wiec|zatem|dlatego)\b/u)) {
      const line = part.replace(/[^a-z0-9]+/gu, ' ')
        .replace(/\b(?:teraz|juz|obecnie|aktualnie|w tej chwili|wlasnie)\b/gu, ' ').replace(/\s+/gu, ' ').trim()
      if (uncertain.test(line)) continue
      if (privateClaim(line) || routeClaim(line) || effectClaim(line)
        || speakerOnlyConflict(line, readings?.get('outputs'))) return true
    }
  }
  return false
}
