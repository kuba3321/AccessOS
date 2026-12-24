// Development transport only. No public socket, saved credentials or runtime model switch.
import { randomBytes } from 'node:crypto'
import { spawnSync } from 'node:child_process'
import { once } from 'node:events'
import { createBridge } from './server.mjs'
import { createLocal } from './ollama.mjs'
import { cloudProvider, disallowProxy, helperEnvironment } from './providers.mjs'

const socket = 'localabstract:pl.accessos.bridge'
const pairing = 'files/accessos.pair'
const port = 18765

const helperEnv = helperEnvironment(process.env)

function adb(args, input) {
  const cmd = spawnSync('adb', ['-s', 'emulator-5574', ...args], {
    env: helperEnv, input, encoding: 'utf8', windowsHide: true, timeout: 8000,
  })
  if (cmd.status !== 0 || cmd.error) throw Error('Błąd ADB')
  return cmd.stdout.trim()
}

function verifyIdentity() {
  if (adb(['emu', 'avd', 'name']).split(/\r?\n/)[0].trim() !== 'AccessOS_API36') throw Error()
}

function verify() {
  verifyIdentity()
  if (adb(['shell', 'settings', 'get', 'global', 'airplane_mode_on']) !== '1' ||
      adb(['shell', 'settings', 'get', 'global', 'wifi_on']) !== '0') throw Error('Wymagany testowy AVD offline')
}

async function select(mode) {
  if (mode === 'local') {
    const res = await fetch('http://127.0.0.1:18766/api/tags', {
      redirect: 'error', signal: AbortSignal.timeout(2500),
    })
    if (!res.ok || !(await res.json()).models.some(m => m.name === 'qwen3-vl:8b')) throw Error()
    // Load before the greeting. A cold model would otherwise leave the user waiting in silence.
    const loading = performance.now()
    const warm = await fetch('http://127.0.0.1:18766/api/generate', {
      method: 'POST', redirect: 'error', signal: AbortSignal.timeout(60000),
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ model: 'qwen3-vl:8b', stream: false, options: { num_ctx: 12288 }, keep_alive: '5m' }),
    })
    if (!warm.ok || (await warm.json()).done !== true) throw Error()
    console.error('Czas ładowania Qwen na PC (ms)', Math.round(performance.now() - loading))
    return createLocal()
  }
  const provider = cloudProvider(mode, 'SYNTHETIC', process.env)
  // The operator must also have explicit consent. Keep the host mic out of the cloud trial.
  const qa = spawnSync('.local/qa/Scripts/python.exe', [
    '-I', '-B', '-c', "import sys; sys.path.insert(0,'tools'); import AudioCheck; AudioCheck.check_device()",
  ], { env: helperEnv, windowsHide: true, timeout: 15000 })
  if (qa.status !== 0 || qa.error) throw Error()
  return provider
}

const mode = process.argv[2]
let connected = false, server
function cleanup() {
  if (!connected) return
  connected = false
  try {
    verifyIdentity()
    try {
      adb(['shell', 'run-as', 'pl.accessos', 'rm', '-f', pairing])
    } finally {
      adb(['reverse', '--remove', socket])
    }
  } catch {
    console.error('Nie potwierdzono usunięcia parowania. Pośrednik wyłączony.')
  }
}

async function main() {
  if (process.argv.length !== 3 || !['local', 'gemini', 'openai'].includes(mode)) throw Error()
  disallowProxy()
  verify()
  const provider = await select(mode)
  const token = randomBytes(32).toString('hex')
  const measured = {
    mode,
    async run(options) {
      const start = performance.now()
      const tools = []
      let first
      try {
        const answer = await provider.run({
          ...options,
          read: name => { tools.push(name); return options.read(name) },
          delta: text => { first ??= performance.now(); options.delta(text) },
        })
        const { inputTokens, outputTokens, microUsd } = answer
        console.log(JSON.stringify({ mode, tools, inputTokens, outputTokens, microUsd,
          firstTextMs: first == null ? null : Math.round(first - start), elapsedMs: Math.round(performance.now() - start) }))
        return answer
      } catch (error) {
        console.log(JSON.stringify({ mode, status: options.signal.aborted ? 'cancelled' : 'failed' }))
        throw error
      }
    },
  }
  server = createBridge({ token, provider: measured })
  server.listen(port, '127.0.0.1')
  await once(server, 'listening')
  adb(['reverse', '--no-rebind', socket, 'tcp:' + port])
  connected = true
  adb(['shell', '-T', "run-as pl.accessos sh -c 'umask 077; mkdir -p files && cat > files/accessos.pair'"],
    mode + '\n' + token + '\n')
  adb(['shell', 'am', 'start', '-S', '-W', '-n', 'pl.accessos/.MainActivity'])
  console.log('AccessOS • ' + mode + ' • aktywne do 30 min. Zakończ przez Ctrl+C lub Enter.')
  setTimeout(() => process.exit(0), 30 * 60_000).unref()
  process.stdin.once('data', () => process.exit(0))
}

process.on('exit', cleanup)
process.on('SIGINT', () => process.exit(0))
process.on('SIGTERM', () => process.exit(0))
main().catch(() => {
  console.error('Nie uruchomiono AccessOS AI. Sprawdź AVD, tryb, porty, dostęp do modelu i parowanie.')
  process.exit(1)
})
