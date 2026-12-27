# Local PDF or contact voice verification on a disposable Android 16 AVD. Requires debug APKs.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$AvdHome,
    [ValidateSet('PdfScan102DeviceTest', 'PdfScan102VoiceDeviceTest', 'ContactVoice102DeviceTest')][string]$Suite = 'PdfScan102DeviceTest'
)
$ErrorActionPreference = 'Stop'
$isolatedAvdHome = (Resolve-Path -LiteralPath $AvdHome).Path
. "$PSScriptRoot\Environment.ps1"
$env:ANDROID_AVD_HOME = $isolatedAvdHome
$serial = 'emulator-5578'
$name = 'AccessOS_I100'
$adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
$emulator = Join-Path $env:ANDROID_HOME 'emulator\emulator.exe'
$testApk = Join-Path $root 'app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk'
$pdfVoice = $Suite -eq 'PdfScan102VoiceDeviceTest'
foreach ($file in @($adb, $emulator, $apk, $testApk)) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Brak pliku $file" }
}
if ((& $emulator -list-avds) -notcontains $name) { throw 'Brak izolowanego AVD AccessOS_I100.' }
if (((& $adb devices) -match "^$serial\s") -or (Get-NetTCPConnection -LocalPort 5578,5579 -State Listen -ErrorAction SilentlyContinue)) {
    throw 'Porty własnej nakładki są zajęte.'
}

function Device {
    & $adb -s $serial @args
    if ($LASTEXITCODE) { throw "Polecenie ADB nie powiodło się ($($args[0]))." }
}

function SendContactSpeech {
    Add-Type -AssemblyName System.Speech
    $voice = [System.Speech.Synthesis.SpeechSynthesizer]::new()
    $pcm = [IO.MemoryStream]::new()
    try {
        $voice.SelectVoice('Microsoft Paulina Desktop')
        $format = [System.Speech.AudioFormat.SpeechAudioFormatInfo]::new(16000,
            [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
        $voice.SetOutputToAudioStream($pcm, $format)
        $voice.Speak('Jan Kowalski')
        $voice.SetOutputToNull()
        if ($pcm.Length -lt 16000 -or $pcm.Length -gt 224000) { throw 'Nieprawidłowa próbka PCM.' }
        Device shell run-as pl.accessos mkdir -p files
        $start = [Diagnostics.ProcessStartInfo]::new($adb)
        $start.UseShellExecute = $false
        $start.RedirectStandardInput = $true
        foreach ($argument in @('-s', $serial, 'exec-in', "run-as pl.accessos sh -c 'cat > files/contact-voice102.pcm'")) {
            $start.ArgumentList.Add($argument)
        }
        $process = [Diagnostics.Process]::Start($start)
        try {
            $pcm.Position = 0
            $pcm.CopyTo($process.StandardInput.BaseStream)
            $process.StandardInput.Close()
            if (!$process.WaitForExit(10000) -or $process.ExitCode) { throw 'Nie udało się podać fikcyjnej mowy do APK próbnego.' }
        } finally {
            if (!$process.HasExited) { $process.Kill() }
            $process.Dispose()
        }
    } finally { $voice.Dispose(); $pcm.Dispose() }
}

$audioFlags = '-no-audio'
if ($pdfVoice) {
    if (Get-NetTCPConnection -LocalPort 8578 -State Listen -ErrorAction SilentlyContinue) { throw 'Lokalny port audio 8578 jest zajęty.' }
    $audioFlags = '-grpc 8578 -grpc-use-token -camera-back none -camera-front none'
}
$instance = Start-Process -FilePath $emulator -WindowStyle Hidden -PassThru `
    -ArgumentList "-avd $name -read-only $audioFlags -no-snapshot -no-window -port 5578 -no-boot-anim -no-metrics -timezone Europe/Warsaw" `
    -RedirectStandardOutput (Join-Path $root '.local\pdf-scan102-avd.log') `
    -RedirectStandardError (Join-Path $root '.local\pdf-scan102-avd.err')
$verified = $false
$inputProcess = $null
$questionAudio = $null
$questionReady = $null
try {
    $timeout = [DateTime]::UtcNow.AddMinutes(3)
    do {
        if ($instance.HasExited -or [DateTime]::UtcNow -gt $timeout) { throw 'Nie udało się uruchomić nakładki.' }
        Start-Sleep -Seconds 2
    } until ((& $adb devices) -match "^$serial\s+device")
    if (@(Device emu avd name)[0].Trim() -ne $name) { throw 'Niezgodna nazwa AVD.' }
    $verified = $true
    # The connectivity service can start later than adbd.
    do {
        if ($instance.HasExited -or [DateTime]::UtcNow -gt $timeout) { throw 'Nie udało się odizolować nakładki.' }
        $airplane = & $adb -s $serial shell cmd connectivity airplane-mode enable 2>$null
        if ($LASTEXITCODE -eq 0 -and [string]$airplane -notmatch 'Can.t find service') { break }
        Start-Sleep -Seconds 2
    } while ($true)
    do {
        if ($instance.HasExited -or [DateTime]::UtcNow -gt $timeout) { throw 'Przekroczono czas startu Androida.' }
        Start-Sleep -Seconds 2
    } until ((Device shell getprop sys.boot_completed) -eq '1')
    Device shell cmd connectivity airplane-mode enable
    Device shell svc wifi disable
    Device shell svc data disable
    if ((Device shell settings get global airplane_mode_on) -ne '1' -or
        (Device shell settings get global wifi_on) -ne '0' -or
        !((Device shell dumpsys connectivity) -match '^Active default network: none\s*$') -or
        (Device shell getprop ro.build.version.sdk) -ne '36' -or
        (Device shell settings get secure enabled_accessibility_services) -ne 'null') {
        throw 'Nie potwierdzono izolacji API 36 ani wyłączenia usług dostępności.'
    }
    $accounts = @((Device shell dumpsys account) -match '^\s*Accounts: [0-9]+\s*$')
    $users = @((Device shell pm list users) -match 'UserInfo\{')
    if ($users.Count -ne 1 -or $users[0] -notmatch 'UserInfo\{0:' -or $accounts.Count -ne 1 -or
        $accounts[0] -notmatch '^\s*Accounts: 0\s*$') { throw 'Nakładka zawiera obce konta lub użytkowników.' }
    Write-Output 'API 36, tryb samolotowy, brak sieci, kont i aktywnych usług dostępności.'
    Device shell input keyevent 82
    # Drop pre-existing test packages only inside this verified, disposable overlay.
    foreach ($package in @('pl.accessos.test', 'pl.accessos')) {
        if ((Device shell pm list packages -u $package) -contains "package:$package") { Device uninstall $package }
    }
    Device install $apk
    Device install -t $testApk
    if ($Suite -eq 'ContactVoice102DeviceTest') {
        Device shell pm grant pl.accessos android.permission.READ_CONTACTS
        Device shell pm grant pl.accessos android.permission.RECORD_AUDIO
        SendContactSpeech
    } else {
        Device shell pm grant pl.accessos android.permission.READ_CALENDAR
        Device shell pm grant pl.accessos android.permission.WRITE_CALENDAR
    }
    if ($pdfVoice) {
        $listeners = @(Get-NetTCPConnection -LocalPort 8578 -State Listen)
        $owners = @($listeners.OwningProcess | Sort-Object -Unique)
        if ($owners.Count -ne 1 -or @($listeners | Where-Object { $_.LocalAddress -notin @('127.0.0.1', '::1') }).Count) {
            throw 'Gniazdo do fikcyjnego dźwięku musi należeć do jednej instancji i nasłuchiwać lokalnie.'
        }
        $qaAssets = Split-Path (Split-Path $isolatedAvdHome -Parent) -Parent
        $python = Join-Path $qaAssets 'qa\Scripts\python.exe'
        if (!(Test-Path -LiteralPath $python -PathType Leaf)) { throw 'Brak istniejącego środowiska Python QA.' }
        $questionAudio = Join-Path $root ".local\pdf-scan102-question-$($instance.Id).pcm"
        $questionReady = "$questionAudio.ready"
        Add-Type -AssemblyName System.Speech
        $voice = [System.Speech.Synthesis.SpeechSynthesizer]::new()
        $stream = [IO.File]::Create($questionAudio)
        try {
            $voice.SelectVoice('Microsoft Paulina Desktop')
            $format = [System.Speech.AudioFormat.SpeechAudioFormatInfo]::new(16000,
                [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
            $voice.SetOutputToAudioStream($stream, $format)
            $voice.Speak('Gdzie jest wejście do biblioteki?')
            $voice.SetOutputToNull()
        } finally { $voice.Dispose(); $stream.Dispose() }
        $inputStart = [Diagnostics.ProcessStartInfo]::new($python)
        $inputStart.UseShellExecute = $false
        $inputStart.CreateNoWindow = $true
        foreach ($argument in @('-I', '-B', '-X', 'utf8', "$PSScriptRoot\PdfScan102Input.py", $adb, $qaAssets,
            [string]$owners[0], $questionAudio)) { $inputStart.ArgumentList.Add($argument) }
        $inputProcess = [Diagnostics.Process]::Start($inputStart)
        $inputTimeout = [DateTime]::UtcNow.AddSeconds(12)
        while (!(Test-Path -LiteralPath $questionReady -PathType Leaf)) {
            if ($inputProcess.HasExited -or [DateTime]::UtcNow -gt $inputTimeout) { throw 'Nie potwierdzono wyłączenia mikrofonu komputera.' }
            Start-Sleep -Milliseconds 150
        }
        Device shell pm grant pl.accessos android.permission.RECORD_AUDIO
    }
    $report = @(Device shell am instrument -w -e suites $Suite pl.accessos.test/pl.accessos.PilotChecks)
    $report | Write-Output
    $expected = if ($Suite -eq 'ContactVoice102DeviceTest') { @('contactVoice102') } else { @('pdfPickerOcrPlayback', 'pdfOcrCalendar') }
    if ($pdfVoice) {
        $expected += 'pdfOcrVoiceQuestion'
        if (!$inputProcess.WaitForExit(3000) -or $inputProcess.ExitCode) { throw 'Fikcyjna próbka nie przeszła przez wejście audio emulatora.' }
    }
    foreach ($key in $expected) {
        if (!($report -match "^INSTRUMENTATION_RESULT: $key=PASS")) { throw "Próba $Suite nie przeszła." }
    }
    if (!($report -match '^INSTRUMENTATION_CODE: -1\s*$')) { throw "Próba $Suite nie przeszła." }
} finally {
    if ($null -ne $inputProcess) {
        if (!$inputProcess.HasExited) { $inputProcess.Kill() }
        $inputProcess.Dispose()
    }
    foreach ($artifact in @($questionAudio, $questionReady)) {
        if ($artifact -and (Test-Path -LiteralPath $artifact -PathType Leaf)) { Remove-Item -LiteralPath $artifact }
    }
    if (!$instance.HasExited) {
        if ($verified -and ((& $adb devices) -match "^$serial\s+device") -and
            @(& $adb -s $serial emu avd name)[0].Trim() -eq $name) {
            & $adb -s $serial emu kill | Out-Null
        }
        if (!$instance.WaitForExit(10000)) { Stop-Process -InputObject $instance }
    }
}
