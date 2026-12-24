param([ValidateSet('natural','challenge','device','revised','final','regression','repeat')][string]$Batch='natural',[switch]$ApprovedOnce)
# Windows PowerShell 5.1. Prints only the fixed offline plan unless explicitly authorized.
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot\..").Path
$program = (Get-Command node.exe -CommandType Application | Select-Object -First 1).Source
if (!$ApprovedOnce) {
    & $program "$root\benchmark\qwen045.mjs" $Batch
    return
}
throw "Paid 045 series completed. No further calls authorized."
if (Test-Path -LiteralPath "$root\.local\probe045-$Batch.started") { throw 'Existing attempt detected.' }
. "$PSScriptRoot\QwenCredential.ps1"
if (!(Test-AccessOSQwenCredential)) { throw 'No saved test credential.' }
$start = New-Object System.Diagnostics.ProcessStartInfo
$start.FileName = $program
$start.WorkingDirectory = $root
$start.Arguments = "benchmark/qwen045.mjs $Batch --approved"
$start.UseShellExecute = $false
$start.CreateNoWindow = $true
$start.RedirectStandardOutput = $true
$start.RedirectStandardError = $true
$start.EnvironmentVariables.Clear()
$start.EnvironmentVariables['SystemRoot'] = $env:SystemRoot
$start.EnvironmentVariables['QWEN_SCOPE'] = 'international'
$secret = Get-AccessOSQwenCredential
try {
    $start.EnvironmentVariables['QWEN_API_KEY'] = [System.Net.NetworkCredential]::new('', $secret).Password
    $process = [System.Diagnostics.Process]::Start($start)
} finally {
    $start.EnvironmentVariables.Clear()
    $secret.Dispose()
}
try {
    $errors = $process.StandardError.ReadToEndAsync()
    $rows = $process.StandardOutput.ReadToEnd()
    $process.WaitForExit()
    if (!$rows) { throw 'No results. Do not retry.' }
    Write-Output $rows
    if ($process.ExitCode) { throw 'Stopped. Inspect result before any further calls.' }
} finally { $process.Dispose() }
