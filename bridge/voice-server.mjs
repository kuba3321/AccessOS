import { createServer } from 'node:net'
import { createHmac, timingSafeEqual } from 'node:crypto'
import { strictJson } from './json.mjs'
import { phoneReading } from './server.mjs'
import { createHybrid } from './hybrid.mjs'
import { deviceReading, deviceTools } from './device-registry.mjs'
import { deviceVoice } from './device-voice.mjs'
import { createQwenRealtime } from './qwen-rt.mjs'
import { createOpenAI } from './openai.mjs'
import { disallowProxy } from './providers.mjs'

const hex = /^[a-f0-9]{64}$/
function check(ok) { if (!ok) throw Error() }
function fields(m, ...keys) {
  check(m && typeof m === 'object' && !Array.isArray(m) &&
    Object.keys(m).length === keys.length + 1 && keys.every(k => Object.hasOwn(m, k)))
}

// One authenticated session per process in paid mode. Neither an ADB peer
// nor the model can select a destination, credentials, region or limit.
export function createVoiceServer({ token, mock, env = {}, qwenOnly = false, deviceMode = false,
  trace = () => {}, metric = () => {}, inspectCall, inspectAnswer, measureInput = false, complete = () => {}, labWait }) {
  check(typeof token === 'string' && hex.test(token))
  check(typeof qwenOnly === 'boolean' && typeof deviceMode === 'boolean' && (!deviceMode || qwenOnly))
  const practice = mock !== undefined
  const mode = (deviceMode ? 'device-qwen' : qwenOnly ? 'voice-qwen' : 'voice') + (practice ? '-test' : '')
  if (practice) check(typeof mock.socketFactory === 'function' && (qwenOnly || typeof mock.fetchImpl === 'function'))
  else {
    disallowProxy()
    const keys = qwenOnly ? [env.DASHSCOPE_API_KEY] : [env.DASHSCOPE_API_KEY, env.OPENAI_API_KEY]
    check(env.ACCESSOS_CONFIRM === (deviceMode ? 'QWEN_SG_DEVICE_SYNTHETIC_ONCE' : qwenOnly ? 'QWEN_SG_SYNTHETIC_ONCE' : 'QWEN_SG_SOL_SYNTHETIC_ONCE') &&
      keys.every(k => typeof k === 'string' && /^[\x21-\x7e]{1,512}$/.test(k)))
  }
  const provider = qwenOnly ? undefined : createOpenAI({
    model: 'gpt-6.2-sol', apiKey: practice ? 'offline' : env.OPENAI_API_KEY,
    budgetMicroUsd: 50000, fetchImpl: mock?.fetchImpl,
  })
  let active, used = false
  const connections = new Set()
  const server = createServer(socket => {
    if (connections.size >= 4 || (used && !practice)) return socket.destroy()
    connections.add(socket)
    socket.setNoDelay(true)
    const decoder = new TextDecoder('utf-8', { fatal: true, ignoreBOM: true })
    let step = 'hello', pending = Buffer.alloc(0), session, ending = false, timer
    let serial = 0, frames = 0, start, packets = 0, closedStats
    const requests = new Map()
    const retired = new Set()
    let gate, capabilities
    // Optional synthetic QA marker. Never persist samples, words or levels.
    let awaitSignal = false
    function expiry(ms) {
      clearTimeout(timer)
      timer = setTimeout(() => end('limit'), ms)
      timer.unref()
    }
    function send(message) {
      check(!ending && socket.writable && socket.writableLength < 2 * 1024 * 1024)
      if (deviceMode && message.type === 'speech') {
        // The controller already advanced its generation. Retire a pending
        // request, including its timer, and discard its one possible late reply.
        for (const [id, request] of requests) {
          clearTimeout(request.timer)
          retired.add(id)
          request.reject(new Error())
        }
        requests.clear()
      }
      if (message.type === 'audio') gate?.forward()
      if (message.type === 'listening' && measureInput && deviceMode) awaitSignal = true
      socket.write(JSON.stringify(message) + '\n')
      if (message.type === 'drain') gate?.drain(message.id)
      if (message.type !== 'audio') trace(message.type === 'job' ? 'job_' + message.state : message.type)
    }
    function end(reason, stats) {
      if (stats) closedStats = stats
      if (ending) return
      ending = true
      gate?.close(reason)
      clearTimeout(timer)
      session?.close()
      for (const request of requests.values()) {
        clearTimeout(request.timer)
        request.reject(new Error())
      }
      requests.clear()
      if (active === socket) {
        active = undefined
        if (reason && socket.writable) socket.end(JSON.stringify({ type: 'end', reason }) + '\n')
        else socket.destroy()
        complete(reason ?? 'stop', closedStats)
      } else socket.destroy()
    }
    function read(name) {
      check(!ending && serial < 64 && requests.size < 4 && (!deviceMode || capabilities.has(name)))
      return new Promise((resolve, reject) => {
        const id = ++serial
        const timer = setTimeout(() => end('timeout'), 3500)
        requests.set(id, { resolve, reject, timer, name, measured: gate?.reading(name) })
        send({ type: 'tool', id, name })
      })
    }
    function handle(m) {
      if (step === 'hello') {
        fields(m, 'nonce')
        check(m.type === 'hello' && typeof m.nonce === 'string' && hex.test(m.nonce))
        step = 'open'
        return send({ type: 'ready', proof: createHmac('sha256', token).update(m.nonce).digest('hex') })
      }
      if (step === 'open') {
        fields(m, 'mode', 'token', 'style', ...(deviceMode ? ['capabilities'] : []))
        check(m.type === 'open' && m.mode === mode &&
          typeof m.token === 'string' && hex.test(m.token) && timingSafeEqual(Buffer.from(token), Buffer.from(m.token)) &&
          Number.isInteger(m.style) && m.style >= 0 && m.style < 4 && !active && (practice || !used))
        if (deviceMode) {
          deviceTools(m.capabilities)
          capabilities = new Set(m.capabilities)
        }
        step = 'live'
        used = true
        start = performance.now()
        active = socket
        expiry(180000)
        session = createHybrid({
          style: m.style, send, read, provider, qwenOnly, finish: end, budgetMicroUsd: 50000, trace,
          deviceMode, deviceCapabilities: m.capabilities, labWait,
          openVoice(options) {
            if (deviceMode) gate = deviceVoice({ emit: options.emit, end, metric, practice, inspectCall, inspectAnswer,
              requestPlanRepair: options.requestPlanRepair })
            const voice = createQwenRealtime({ ...options, deviceMode, emit: gate?.incoming ?? options.emit,
              apiKey: practice ? 'offline' : env.DASHSCOPE_API_KEY, socketFactory: mock?.socketFactory })
            if (!gate) return voice
            return { ...voice, result(id, value) {
              return voice.result(id, gate.result(id, value))
            } }
          },
        })
        return
      }
      if (m.type === 'cue') {
        fields(m, 'stage', 'ms')
        check(['check', 'search', 'compare', 'details', 'long'].includes(m.stage) &&
          Number.isInteger(m.ms) && m.ms > 0 && m.ms <= 6000)
        trace('cue_' + m.stage + ' ' + m.ms)
      } else if (m.type === 'pcm') {
        fields(m, 'data')
        check(typeof m.data === 'string' && m.data.length === 1708 && Buffer.from(m.data, 'base64').length === 1280)
        check(++packets <= 4500 && packets <= 35 + (performance.now() - start) / 37)
        if (measureInput && deviceMode && packets === 25) trace('recorder_ready')
        if (awaitSignal) {
          const pcm = Buffer.from(m.data, 'base64')
          let sum = 0
          for (let i = 0; i < pcm.length; i += 2) sum += pcm.readInt16LE(i) ** 2
          if (sum / 640 > 600 ** 2) {
            awaitSignal = false
            trace('input_signal')
          }
        }
        session.pcm(m.data)
      } else if (m.type === 'played') {
        fields(m, 'id')
        session.played(m.id)
        gate?.played(m.id)
        if (measureInput && deviceMode) awaitSignal = true
        trace('played')
      } else if (m.type === 'result') {
        fields(m, 'id', 'value')
        if (retired.delete(m.id)) return
        const request = requests.get(m.id)
        check(request)
        const value = (deviceMode ? deviceReading : phoneReading)(request.name, m.value)
        request.measured?.(value)
        if (value.unavailable) trace('unavailable_' + request.name)
        clearTimeout(request.timer)
        requests.delete(m.id)
        request.resolve(value)
        trace('read_' + request.name)
      } else throw Error()
    }
    expiry(5000)
    socket.on('data', data => {
      try {
        pending = Buffer.concat([pending, data])
        while (!ending) {
          const index = pending.indexOf(10)
          if (index < 0) { check(pending.length <= 4096); break }
          check(index <= 4096 && ++frames <= 4700)
          const line = decoder.decode(pending.subarray(0, index))
          pending = pending.subarray(index + 1)
          handle(strictJson(line, { integersOnly: true }))
        }
      } catch { end('error') }
    })
    socket.on('error', () => end())
    socket.on('end', () => end())
    socket.on('close', () => { connections.delete(socket); end() })
  })
  return {
    listen() {
      return new Promise((resolve, reject) => {
        server.once('error', reject)
        server.listen(0, '127.0.0.1', () => resolve(server.address().port))
      })
    },
    close() {
      for (const socket of connections) socket.destroy()
      return new Promise(resolve => server.close(resolve))
    },
  }
}
