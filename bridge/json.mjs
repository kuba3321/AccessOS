// JSON.parse keeps only the last occurrence of a member, even if an earlier
// spelling used a Unicode escape. Count separators outside strings, then check
// the count against all the surviving objects in the parsed tree.
export function strictJson(raw, { integersOnly = false } = {}) {
  if (typeof raw !== 'string' || !raw.isWellFormed()) throw new Error()
  let members = 0
  let quoted = false
  for (let i = 0; i < raw.length; i++) {
    const c = raw[i]
    if (quoted && c === '\\') i++
    else if (c === '"') quoted = !quoted
    else if (!quoted && c === ':') members++
  }
  try {
    const result = JSON.parse(raw, (key, value, source) => {
      if (!key.isWellFormed() || (typeof value === 'string' && !value.isWellFormed())) throw new Error()
      if (value && typeof value === 'object' && !Array.isArray(value)) members -= Object.keys(value).length
      if (typeof value === 'number') {
        if (!Number.isFinite(value)) throw new Error()
        if (integersOnly && (!Number.isSafeInteger(value) || source.source !== String(value))) throw new Error()
      }
      return value
    })
    if (members !== 0) throw new Error()
    return result
  } catch {
    // SyntaxError messages can include a fragment of the request or provider response.
    throw new Error()
  }
}
