[CmdletBinding()]
param([Parameter(Mandatory)][ValidateSet('Install','Local','Cloud','CloudRead',
    'CloudAdvanced','CloudMulti','CalculatorOffline','CalculatorHandoff','CloudCalculator')][string]$Mode)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\Environment.ps1"
$navSerial = 'emulator-5576'
$navPackage = 'pl.accessos.qa'

function Invoke-NavAdb {
    $result = & adb -s $navSerial @args
    if ($LASTEXITCODE -ne 0) { throw 'ADB command failed' }
    $result
}

$machine = @(Invoke-NavAdb emu avd name)
if ($machine[0].Trim() -ne 'AccessOS_I100' -or
    (Invoke-NavAdb shell getprop ro.kernel.qemu).Trim() -ne '1' -or
    (Invoke-NavAdb shell getprop ro.build.version.sdk).Trim() -ne '36') {
    throw 'This check requires the isolated AccessOS_I100 API 36 at 5576'
}
$accountCounts102 = @(Invoke-NavAdb shell dumpsys account | Where-Object { $_ -match '^\s*Accounts:' })
if ($accountCounts102.Count -ne 1 -or $accountCounts102[0] -notmatch '^\s*Accounts:\s*0\s*$') {
    throw 'The navigation trial requires a single account-free profile'
}
if ((Invoke-NavAdb shell pm path com.android.deskclock) -notmatch '^package:') {
    throw 'AOSP Clock is required'
}
if ($Mode -in @('CalculatorOffline','CalculatorHandoff','CloudCalculator')) {
    $paths102 = @(Invoke-NavAdb shell pm path org.fossify.math)
    if ($paths102.Count -ne 1 -or $paths102[0] -notmatch '^package:(/data/app/[A-Za-z0-9_~=/.-]+/base\.apk)$') {
        throw 'Fossify Calculator 1.4.0 FOSS is required on the disposable emulator'
    }
    $digest102 = Invoke-NavAdb shell sha256sum $Matches[1]
    if ($digest102 -notmatch '^7c5443c22d6d62c67dfe80df33ea9161ff0fa440f92590bcb45d7008b57613ed\s') {
        throw 'Unexpected Calculator package'
    }
}
if ($Mode -eq 'Install') {
    $apk102 = 'app/build/outputs/apk/mobileQa/app-mobileQa.apk'
    $test102 = 'app/build/outputs/apk/androidTest/mobileQa/app-mobileQa-androidTest.apk'
    foreach ($path102 in @($apk102, $test102)) {
        if (!(Test-Path -LiteralPath $path102 -PathType Leaf)) { throw "Missing $path102" }
    }
    Invoke-NavAdb install -r $apk102
    Invoke-NavAdb install -r $test102
    return
}

$services102 = (Invoke-NavAdb shell settings get secure enabled_accessibility_services).Trim()
$enabled102 = (Invoke-NavAdb shell settings get secure accessibility_enabled).Trim()
if ($services102 -notin @('', 'null') -or $enabled102 -notin @('0', 'null')) {
    throw 'A previous accessibility grant is active'
}
& adb -s $navSerial shell run-as $navPackage test -f files/one.pin
$cloud102 = $Mode -like 'Cloud*'
if (($LASTEXITCODE -eq 0) -ne $cloud102) {
    throw 'A one-time DEV invitation is required only in cloud modes'
}
if ($Mode -eq 'CloudCalculator') {
    # Require the preceding offline observation and STOP on this QA installation.
    Invoke-NavAdb shell run-as $navPackage test -f files/calculator102.ready
    Invoke-NavAdb shell run-as $navPackage rm files/calculator102.ready
}
if ($Mode -eq 'CalculatorOffline') {
    Invoke-NavAdb shell run-as $navPackage rm -f files/calculator102.ready
}
try {
    $result = @(Invoke-NavAdb shell am instrument -w --no-window-animation -e navigation102 ($Mode.ToLowerInvariant()) "$navPackage.test/pl.accessos.PilotChecks")
    $result
    if ($result -notcontains 'INSTRUMENTATION_RESULT: navigation102=PASS' -or
        $result -notcontains 'INSTRUMENTATION_CODE: -1' -or
        ($cloud102 -and ($result -notcontains 'INSTRUMENTATION_RESULT: devRevoked=204' -or
            $result -notcontains 'INSTRUMENTATION_RESULT: revokedDenied=401'))) {
        throw 'Navigation QA did not pass'
    }
} finally {
    if ($services102 -eq 'null') { Invoke-NavAdb shell settings delete secure enabled_accessibility_services }
    else { Invoke-NavAdb shell settings put secure enabled_accessibility_services "''" }
    if ($enabled102 -eq 'null') { Invoke-NavAdb shell settings delete secure accessibility_enabled }
    else { Invoke-NavAdb shell settings put secure accessibility_enabled $enabled102 }
    Invoke-NavAdb shell run-as $navPackage rm -f files/one.pin
    if ((Invoke-NavAdb shell settings get secure enabled_accessibility_services).Trim() -ne $services102) {
        throw 'Accessibility grant restoration failed'
    }
}
if ($Mode -eq 'CalculatorOffline' -and
    $result -contains 'INSTRUMENTATION_RESULT: calculatorOfflineStop=true' -and
    $result -contains 'INSTRUMENTATION_RESULT: calculatorDisplayAndToolDisclosed=true') {
    Invoke-NavAdb shell run-as $navPackage touch files/calculator102.ready
}
