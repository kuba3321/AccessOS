import { test } from 'node:test'
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'

const win = process.platform === 'win32'

test('offline token issuer validates the QA vector and starts no real issuance by default', { skip: !win }, () => {
  const script = fileURLToPath(new URL('./IssueToken.ps1', import.meta.url))
  const execute = (...args) => spawnSync('powershell.exe', ['-NonInteractive', '-NoProfile', '-File', script, ...args],
    { encoding: 'utf8', windowsHide: true, timeout: 5000 })
  const check = execute('-SelfTest')
  assert.equal(check.status, 0)
  assert.equal(check.stdout.trim(), 'OK')
  assert.equal(check.stderr, '')
  const plan = execute()
  assert.equal(plan.status, 0)
  assert.match(plan.stdout, /-Approved/)
  assert.doesNotMatch(plan.stdout, /[A-Za-z0-9_-]{43}/)
})
