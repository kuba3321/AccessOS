# Local only. Build the production and test APKs together before running.
. "$PSScriptRoot\Environment.ps1"
$testApk = Join-Path $root 'app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk'
if (!(Test-Path -LiteralPath $testApk) -or !(Test-Path -LiteralPath $apk)) {
    throw 'Build assembleDebug and assembleDebugAndroidTest first.'
}
if (@(adb.exe -s $serial emu avd name)[0].Trim() -ne $avd) { throw 'Unexpected AVD.' }
# The same guard as the audio tests, including no host microphone.
& "$root\.local\qa\Scripts\python.exe" -B -c "import sys; sys.path.insert(0,'tools'); import AudioCheck; AudioCheck.check_device()"
if ($LASTEXITCODE) { throw 'Start the offline test AVD with -QA.' }
$suites = (Get-ChildItem 'app\src\test\java\pl\accessos\*Test.kt' | Sort-Object Name).BaseName -join ','
if (!$suites) { throw 'No tests found.' }
foreach ($path in $apk, $testApk) {
    adb.exe -s $serial install -r $path
    if ($LASTEXITCODE) { throw "Cannot install $path." }
}
$result = adb.exe -s $serial shell am instrument -w -e suites $suites pl.accessos.test/pl.accessos.PilotChecks
$result
if ($LASTEXITCODE -or !($result -match 'pilot=PASS') -or !($result -match 'INSTRUMENTATION_CODE: -1')) {
    throw 'On-device checks failed.'
}
