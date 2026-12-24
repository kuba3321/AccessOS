// Read-only calculator, with decimal GB. Exact bytes decide, rounding is for speech only.
export function capacity({ compare, gb, count }, { available_bytes: available }) {
  if (!compare) return null
  const required = Math.round(gb * 1e9) * count
  if (!Number.isSafeInteger(available) || available < 0 || !Number.isSafeInteger(count) ||
      count < 1 || count > 10000 || !Number.isSafeInteger(required) || required <= 0 ||
      !Number.isFinite(gb) || Math.abs(gb * 1e9 - Math.round(gb * 1e9)) > 1e-5) {
    return 'Jak duży jest jeden plik w gigabajtach i ile takich plików chcesz zapisać?'
  }
  function size(bytes) {
    if (bytes === 0) return '0 GB'
    if (bytes < 1e6) return bytes.toLocaleString('pl-PL') + ' bajtów'
    const amount = Math.floor(bytes / 1e6) / 1000
    return (bytes % 1e6 ? 'około ' : '') + amount.toLocaleString('pl-PL', { useGrouping: false }) + ' GB'
  }
  const multiple = count > 1 ? ' Liczba plików to ' + count + ', każdy po ' + size(Math.round(gb * 1e9)) + '.' : ''
  const difference = available - required
  const verdict = difference >= 0 ? 'Tak, wystarczy miejsca.' : 'Nie, zabraknie miejsca.'
  const residual = difference === 0 ? ' Nie zostanie zapas.' :
    (difference > 0 ? ' Zostanie ' : ' Brakuje ') + size(Math.abs(difference)) + '.'
  return verdict + multiple + ' Potrzeba ' + size(required) + ', a masz ' + size(available) + '.' + residual
}
