import { strictJson } from './json.mjs'

export const LIMIT = Symbol('limit')

export function check(ok) {
  if (!ok) throw new Error()
}

export function bound(size, max) {
  if (size > max) throw LIMIT
}

export function string(value, max) {
  check(typeof value === 'string' && value.trim() && value.isWellFormed())
  bound(value.length, max)
  return value
}

export function cloudTurn(turn) {
  return async args => {
    const stop = new AbortController()
    const timeout = setTimeout(() => stop.abort(), 25_000)
    try {
      const signal = args.signal ? AbortSignal.any([args.signal, stop.signal]) : stop.signal
      signal.throwIfAborted()
      const cancelled = new Promise((_, reject) => {
        signal.addEventListener('abort', () => reject(new Error()), { once: true })
      })
      // A stalled phone read need not cooperate with cancellation.
      return await Promise.race([turn(args, signal), cancelled])
    } catch (error) {
      if (error === LIMIT) throw Object.assign(new Error(), { code: 'limit' })
      // Provider errors can contain a key, a request body or a tool result.
      throw new Error()
    } finally {
      clearTimeout(timeout)
      stop.abort()
    }
  }
}

// A network chunk can split UTF-8 characters, CRLF or an SSE event at any byte.
// Provider code must validate its own end marker before authorizing any read.
export async function* events(response, signal) {
  check(response.status === 200 && /^text\/event-stream(?:\s*;|$)/i.test(response.headers.get('content-type')))
  const reader = response.body.getReader()
  const cancel = () => { reader.cancel().catch(() => {}); }
  signal.addEventListener('abort', cancel, { once: true })
  const decoder = new TextDecoder('utf-8', { fatal: true })
  let bytes = 0, partial = '', cr = false, name = '', data = []
  try {
    for (;;) {
      const { value, done } = await reader.read()
      signal.throwIfAborted()
      if (done) {
        check(!decoder.decode() && !partial && !data.length && !name)
        return
      }
      bytes += value.byteLength
      bound(bytes, 256 * 1024)
      const chunk = decoder.decode(value, { stream: true })
      if (!chunk) continue
      const lines = (cr && chunk.startsWith('\n') ? chunk.slice(1) : chunk).split(/\r\n|[\r\n]/)
      cr = chunk.endsWith('\r')
      lines[0] = partial + lines[0]
      partial = lines.pop()
      for (const line of lines) {
        if (line.startsWith('event:')) name = line.slice(6).trim()
        if (line.startsWith('data:')) data.push(line.slice(5).replace(/^ /, ''))
        if (line !== '') continue
        if (data.length) {
          const event = strictJson(data.join('\n'))
          yield { name, event }
        }
        name = ''
        data = []
      }
    }
  } finally {
    signal.removeEventListener('abort', cancel)
    cancel()
    reader.releaseLock()
  }
}
