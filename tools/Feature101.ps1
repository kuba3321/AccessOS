# Automatic risk selection. Local only. Never touches an account, AVD, production or signing key.
[CmdletBinding()]
param([string]$Base = 'refs/accessos/base101', [switch]$Preview)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\Environment.ps1"
if ($Base -notmatch '^[a-zA-Z0-9][a-zA-Z0-9_./-]*$') { throw 'Invalid ref' }
$point = git rev-parse --verify "$Base^{commit}"
if ($LASTEXITCODE) { throw 'Unknown baseline' }
$changed = @(git diff --name-only --no-renames $point --)
if ($LASTEXITCODE) { throw 'No diff' }
$changed += @(git ls-files --others --exclude-standard)
if ($LASTEXITCODE) { throw 'Untracked inspection failed' }
$units = @($changed | Where-Object { $_ -notmatch '^(docs/|dowody/)|\.md$' })
$both = $units -match '(?i)wire|recipient|identity|grant|handoff|access96|mila(client|session|conversation)|protocol|server\.mjs|ledger|runtime70|registry70|capabilities|google|openai|privacy|integration|budget|task50|\.gradle|manifest'
$android = ($units -match '^(app/|fixture/|gradle/)|Ocr101\.ps1') -or $both
$node = ($units -match '^backend42/') -or $both
Write-Output ("Baseline {0}, Android {1}, Node {2}, device and paid tests OFF" -f $point,$android,$node)
git diff --check
if ($LASTEXITCODE) { throw 'Review whitespace changes' }
if ($Preview) { return }
if ($node) {
    $specs = @(Get-ChildItem -LiteralPath 'backend42' -Filter '*.test.mjs' -File | ForEach-Object { $_.FullName })
    if ($specs.Count -eq 0) { throw 'No backend contracts found' }
    & node --test --test-concurrency=2 @specs
    if ($LASTEXITCODE) { throw 'Offline server contracts failed' }
}
if ($android) {
    & .\gradlew.bat --offline --max-workers=3 :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest
    if ($LASTEXITCODE) { throw 'Android build or regression failed' }
}
