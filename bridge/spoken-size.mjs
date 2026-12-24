const MB = 1_000_000
const small = ('zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście ' +
  'dwanaście trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście').split(' ')
const tens = 'dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt osiemdziesiąt dziewięćdziesiąt'.split(' ')
const hundreds = 'sto dwieście trzysta czterysta pięćset sześćset siedemset osiemset dziewięćset'.split(' ')

function noun(n, one, few, many) {
  if (n === 1) return one
  const last = n % 10, pair = n % 100
  return last >= 2 && last <= 4 && (pair < 12 || pair > 14) ? few : many
}

function group(n) {
  const parts = []
  if (n >= 100) parts.push(hundreds[Math.floor(n / 100) - 1])
  n %= 100
  if (n >= 20) {
    parts.push(tens[Math.floor(n / 10) - 2])
    n %= 10
  }
  if (n) parts.push(small[n])
  return parts.join(' ')
}

// Even MAX_SAFE_INTEGER bytes is below ten million decimal gigabytes.
function words(n) {
  const parts = []
  const millions = Math.floor(n / 1_000_000)
  const thousands = Math.floor(n / 1000) % 1000
  if (millions > 1) parts.push(group(millions))
  if (millions) parts.push(noun(millions, 'milion', 'miliony', 'milionów'))
  if (thousands > 1) parts.push(group(thousands))
  if (thousands) parts.push(noun(thousands, 'tysiąc', 'tysiące', 'tysięcy'))
  if (n % 1000) parts.push(group(n % 1000))
  return parts.join(' ')
}

function phrase(mb) {
  const gb = Math.floor(mb / 1000), rest = mb % 1000
  if (gb && rest === 500) return gb === 1 ? 'półtora gigabajta' : words(gb) + ' i pół gigabajta'
  const parts = []
  if (gb) parts.push(words(gb) + ' ' + noun(gb, 'gigabajt', 'gigabajty', 'gigabajtów'))
  if (rest) parts.push(words(rest) + ' ' + noun(rest, 'megabajt', 'megabajty', 'megabajtów'))
  return parts.join(' i ')
}

// A standalone Polish quantity for speech. Compare the original bytes, never
// the spoken value. The precise mode retains every whole MB without rounding up.
export function spokenSize(bytes, precise = false) {
  if (!Number.isSafeInteger(bytes) || bytes < 0 || typeof precise !== 'boolean') throw new TypeError()
  if (!bytes) return 'zero megabajtów'
  if (bytes < MB) return 'mniej niż jeden megabajt'
  const mb = Math.floor(bytes / MB)
  if (precise || mb < 1000) return (bytes % MB ? 'ponad ' : '') + phrase(mb)
  const rounded = Math.round(mb / 100) * 100
  return (rounded === mb && !(bytes % MB) ? '' : 'w przybliżeniu ') + phrase(rounded)
}
