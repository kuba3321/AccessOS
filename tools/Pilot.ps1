# Repeat offline app checks on the dedicated 1080 x 2400 AOSP test emulator only.
param([ValidateSet("art","full","mail","dialog","mic","buttons","early")]
      [string[]]$Checks = @("art","full","mail","dialog","mic","buttons","early"))
. "$PSScriptRoot\Environment.ps1"
$python = "$root\.local\qa\Scripts\python.exe"
if (!(Test-Path -LiteralPath $python)) {throw 'Missing the local Python QA environment.'}
if (!(Test-Path -LiteralPath "$root\.local\emulator_controller_pb2.py")) {
    throw 'Prepare the emulator protocol and samples first with AudioCheck.ps1 -SamplesOnly.'
}
& $python -X utf8 -B -c "import sys; sys.path.insert(0,'tools'); import AudioCheck; AudioCheck.check_device()"
if ($LASTEXITCODE) {throw 'Start the offline test AVD with -QA.'}
$tag = Get-Date -Format 'yyyyMMdd-HHmmss'
foreach ($name in $Checks) {
    $out = Join-Path $root ".local\$tag-$name.txt"
    if ($name -eq "art") {
        & "$PSScriptRoot\LocalChecks.ps1" | Tee-Object -FilePath $out
        continue
    }
    adb.exe -s $serial shell am start -S -W -n pl.accessos/.MainActivity
    if ($LASTEXITCODE) {throw 'Cannot launch AccessOS.'}
    $parameters = switch ($name) {
        "full" { "tools/MailCheck.py","--full" }
        "mail" { "tools/MailCheck.py" }
        default { "tools/DialogCheck.py",$name }
    }
    & $python -X utf8 -u $parameters 2>&1 | Tee-Object -FilePath $out
    if ($LASTEXITCODE) {throw "Test failed: $name."}
}
