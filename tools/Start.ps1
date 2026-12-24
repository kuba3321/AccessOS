param([switch]$QA, [switch]$InstallOnly)
. "$PSScriptRoot\Environment.ps1"
if (-not (Test-Path $apk)) { & "$PSScriptRoot\Build.ps1" }
if (-not (Test-Path "$env:ANDROID_AVD_HOME\$avd.ini")) { throw "Brak $avd. Zobacz README.md." }
$devices = adb.exe devices
if ($LASTEXITCODE -ne 0) { throw 'ADB nie odpowiada.' }
if (-not ($devices -match "^$serial\s")) {
    $flags = "-avd $avd -port 5574 -memory 4096 -gpu auto -timezone Europe/Warsaw -no-snapshot -no-boot-anim -no-metrics"
    if ($QA) { $flags += ' -grpc 8556 -grpc-use-token -no-window' }
    else { $flags += ' -allow-host-audio' }
    Write-Host "Uruchamiam $avd. Pierwszy start moze potrwac okolo minuty."
    $launch = @{}
    if ($QA) { $launch.WindowStyle = 'Hidden' }
    Start-Process -FilePath "$env:ANDROID_HOME\emulator\emulator.exe" -ArgumentList $flags -RedirectStandardOutput "$root\.local\start.log" -RedirectStandardError "$root\.local\start.err" @launch
}
$deadline = (Get-Date).AddMinutes(3)
# PowerShell resolves uninitialised variables in the caller's scope. LocalAI may
# already have a ready Ollama listener while the emulator is still booting.
$androidReady = $false
do {
    if ((Get-Date) -gt $deadline) { throw 'Emulator nie wystartowal. Sprawdz .local\start.log i .local\start.err.' }
    Start-Sleep -Seconds 1
    $listed = adb.exe devices
    if ($listed -match "^$serial\s+device\s*$") {
        $name = @(adb.exe -s $serial emu avd name)
        if (-not $name -or $name[0].Trim() -ne $avd) { throw "Port 5574 nie nalezy do $avd." }
        $androidReady = (adb.exe -s $serial shell getprop sys.boot_completed) -eq '1'
    }
} until ($androidReady)
adb.exe -s $serial install -r $apk
if ($LASTEXITCODE -ne 0) { throw 'Instalacja APK na emulatorze nie powiodla sie.' }
if ($InstallOnly) { return }
adb.exe -s $serial shell am start -S -W -n pl.accessos/.MainActivity
if ($LASTEXITCODE -ne 0) { throw 'Nie udalo sie otworzyc AccessOS.' }
