import { navigationServer, plan } from './navigation.mjs'
import { randomBytes } from 'node:crypto'
import { spawnSync } from 'node:child_process'
import { setTimeout as sleep } from 'node:timers/promises'
import { existsSync } from 'node:fs'

const mode = process.argv[2]
const cloud = mode === 'explore-api'
const credential = cloud ? process.env.DASHSCOPE_API_KEY : undefined
if (cloud) {
  delete process.env.DASHSCOPE_API_KEY
  if (!credential || process.env.ACCESSOS_CONFIRM !== 'EXPLORE_QA_5580_SG') throw Error('Missing authorisation')
}
const gmail = mode === 'gmail'
const walk = mode === 'walk'
const avd = gmail || walk ? 'AccessOS_Gmail_QA' : 'AccessOS_Play_QA'
const serial = gmail || walk ? 'emulator-5582' : 'emulator-5580'
function adb(args, input) {
  const cmd = spawnSync('adb', ['-s', serial, ...args], { input, encoding: 'utf8', timeout: 5000 })
  if (cmd.status !== 0 || cmd.error) throw Error('Błąd ADB')
  return cmd.stdout.trim()
}

if (adb(['emu', 'avd', 'name']).split('\r')[0].split('\n')[0] !== avd ||
    adb(['shell', 'settings', 'get', 'global', 'airplane_mode_on']) !== '1' ||
    adb(['shell', 'settings', 'get', 'global', 'wifi_on']) !== '0') throw Error('Wymagany Play QA offline')
const socket = 'localabstract:pl.accessos.nav'
const token = randomBytes(32).toString('hex')
if (!['local', 'mock', 'delay', 'invalid', 'gmail','walk','explore','explore-api'].includes(mode)) throw Error()

async function fake({history}, signal) {
  await sleep(mode === 'delay' ? 6000 : 650, null, { signal })
  return mode === 'invalid' ? 'click n99' : ['launch', 'click n04', 'click n32', 'done n34'][history.length] ?? 'abort'
}

let used = false
async function gmailRead(request, signal) {
  if (used || request.history.length || !request.frame.opened || request.frame.scroll ||
      request.frame.nodes.some(n => n.clickable) || request.frame.nodes.length > 12) return 'abort'
  used = true
  const result = await plan(request, signal, fetch, true)
  return /^done n\d\d$/.test(result) ? result : 'abort'
}
const explore = mode === 'explore' || cloud
if (explore && !/Accounts: 0\b/.test(adb(['shell','dumpsys','account']))) throw Error('Expected no accounts')
const walkDecision = cloud ? (await import('./explore-api.mjs')).createCloudPlanner(credential)
  : explore ? (await import('./explore.mjs')).explorePlan : walk ? (await import('./walk-model.mjs')).walkPlan : null
const bridge = navigationServer(token, (walk || explore) ? walkDecision : gmail ? gmailRead : mode === 'local' ? plan : fake,
  row => console.log(JSON.stringify({ mode, ...row })))
let opened = false
function end() {
  if (opened) {
    opened = false
    try { adb(['shell', 'run-as', 'pl.accessos', 'rm', '-f', 'files/assistant.pair', 'files/live.transcript', 'files/live.pcm', 'files/gmail.once']) } catch {}
    try { adb(['reverse', '--remove', socket]) } catch {}
  }
}
process.on('exit', end)
process.on('SIGINT', () => process.exit())
process.on('SIGTERM', () => process.exit())
bridge.listen(18763, '127.0.0.1', () => {
  adb(['reverse', '--no-rebind', socket, 'tcp:18763'])
  opened = true
  adb(['shell', '-T', "run-as pl.accessos sh -c 'umask 077; mkdir -p files && cat > files/assistant.pair'"], token)
  if (gmail) {
    adb(['shell', '-T', "run-as pl.accessos sh -c 'umask 077; cat > files/live.transcript && touch files/gmail.once'"],
      'Przeczytaj pierwszą dostępną pozycję z widocznej listy Gmaila.')
  }
  console.log('READY ' + mode)
  setInterval(() => { if (existsSync('.local/d4/end')) process.exit() }, 300)
  setTimeout(() => process.exit(), gmail ? 60_000 : 60 * 60 * 1000)
})
