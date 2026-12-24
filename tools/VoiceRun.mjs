import { createInterface } from 'node:readline'
import { readFileSync } from 'node:fs'
import { setTimeout as delay } from 'node:timers/promises'
import { createVoiceServer } from '../bridge/voice-server.mjs'

const input = createInterface({ input: process.stdin, crlfDelay: Infinity })
let server
try {
  const mode = process.argv[2]
  if (!['voice-test', 'voice', 'voice-qwen', 'voice-qwen-test', 'device-qwen', 'device-qwen-test'].includes(mode)) throw Error()
  const deviceMode = mode.startsWith('device-qwen')
  const contradict = process.argv[3] === '--contradict'
  const daily = process.argv[3] === '--daily'
  if (daily) {
    if (!deviceMode || process.argv.length !== 5 || !/^\d{8}-\d{6}-[a-f0-9]{8}$/.test(process.argv[4])) throw Error()
  } else if (process.argv.length > 3 && (!contradict || mode !== 'device-qwen-test' || process.argv.length !== 4)) throw Error()
  let inspectAnswer, labWait
  if (daily) {
    const { judgeDaily } = await import('./DailyJudge.mjs')
    const plan = JSON.parse(readFileSync('.local/daily/' + process.argv[4] + '/plan.json', 'utf8'))
    if (plan.mode !== (mode.endsWith('-test') ? 'offline' : 'online')) throw Error()
    // Controlled service latency in QA only. No question, expected result,
    // model input or operation is selected by this timing hook.
    const visit = plan.scenes?.[0] === 'd3-wizyta'
    const cancel = plan.scenes?.[0] === 'd3-anuluj'
    if (visit || cancel) labWait = async stage => {
      const ms = stage === 'compare' ? (cancel ? 8500 : 2400) : (cancel ? 2400 : 0)
      if (ms) {
        console.log('lab_delay_' + stage + ' ' + ms)
        await delay(ms)
      }
    }
    inspectAnswer = (turn, readings, text) => {
      const spec = plan.turns[turn - 1]
      if (!spec) return
      const verdict = judgeDaily(spec, readings, text)
      // Only the synthetic AVD can use this harness. Provide ground truth for
      // independent listening without saving transcripts or arbitrary text.
      const facts = {}
      for (const [name, fields] of readings) {
        facts[name] = Object.fromEntries(Object.entries(fields).filter(([key, value]) =>
          ['boolean', 'number'].includes(typeof value) ||
          ['state', 'supply', 'transport', 'unavailable', 'time', 'date', 'ringer', 'dnd', 'status'].includes(key)))
      }
      console.log('judgment ' + JSON.stringify({ turn, verdict, facts }))
    }
  }
  const qwenOnly = deviceMode || mode.startsWith('voice-qwen')
  const trace = name => console.log(name)
  for await (const line of input) {
    if (server) break
    const mock = mode === 'device-qwen-test' ? (await import('./MockDevice.mjs')).mockDevice(trace, contradict) :
      mode.endsWith('-test') ? (await import('./MockVoice.mjs')).mockVoice(trace, { qwenOnly }) : undefined
    server = createVoiceServer({
      token: line, mock, qwenOnly, deviceMode, env: process.env, trace, inspectAnswer, measureInput: daily, labWait,
      metric: value => console.log('metric ' + JSON.stringify(value)),
      // Check the two synthetic inputs without logging argument values.
      inspectCall(turn, name, args) {
        if (daily || name !== 'storage_fit') return
        const validSize = args.size_mb === 6500 || args.size_gb === 6.5
        if (turn === 3 && args.count === 1 && validSize) trace('plan_single')
        else if (turn === 4 && (args.additional_count === 2 || args.count === 3) &&
          (validSize || args.size_mb == null && args.size_gb == null)) trace('plan_three')
        else trace('plan_unexpected')
      },
      complete(reason, stats) {
        console.log('session_' + reason)
        if (!mock && stats) console.log('meter ' + JSON.stringify(stats))
      },
    })
    console.log(await server.listen())
  }
} catch {
  console.error('Voice session unavailable')
  process.exitCode = 1
} finally {
  input.close()
  await server?.close()
}
