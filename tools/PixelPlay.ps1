[CmdletBinding()]
param(
    [ValidateSet('Check', 'Prepare', 'Start')][string]$Mode = 'Check',
    [switch]$HostMicrophone
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$local = Join-Path $root '.local'
if ((Split-Path (Split-Path $root -Parent) -Leaf) -eq '.local') { $local = Split-Path $root -Parent }
$env:JAVA_HOME = Join-Path $local 'jdk'
$env:ANDROID_HOME = Join-Path $local 'sdk'
$env:ANDROID_USER_HOME = Join-Path $local 'android'
$env:ANDROID_AVD_HOME = Join-Path $local 'play-avd'
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\cmdline-tools\latest\bin;$env:ANDROID_HOME\platform-tools;$env:ANDROID_HOME\emulator;$env:Path"
$avd = 'AccessOS_Play_QA'
$serial = 'emulator-5580'
$package = 'system-images;android-36;google_apis_playstore;x86_64'
$dir = $env:ANDROID_AVD_HOME
$ini = Join-Path $dir "$avd.ini"
$config = Join-Path $dir "$avd.avd\config.ini"
$image = Join-Path $env:ANDROID_HOME 'system-images\android-36\google_apis_playstore\x86_64'
$bin = Join-Path $env:ANDROID_HOME 'cmdline-tools\latest\bin'
$adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
$emulator = Join-Path $env:ANDROID_HOME 'emulator\emulator.exe'
foreach ($file in $adb, $emulator, "$env:JAVA_HOME\bin\java.exe", "$bin\android.exe", "$bin\avdmanager.bat") {
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) { throw "Brak narzędzia $file" }
}

function Assert-PlayDirectory {
    foreach ($path in $dir, "$dir\$avd.avd", $ini, $config) {
        if ((Test-Path -LiteralPath $path) -and
            ((Get-Item -LiteralPath $path -Force).Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            throw 'Katalog Play AVD nie może przekierowywać do innego profilu.'
        }
    }
}

function Confirm-PlayProfile {
    Assert-PlayDirectory
    if (-not (Test-Path -LiteralPath $config) -or -not (Test-Path -LiteralPath $ini)) {
        throw 'Brak profilu. Uruchom skrypt z -Mode Prepare.'
    }
    $profile = Get-Content -LiteralPath $ini -Encoding UTF8
    $properties = Get-Content -LiteralPath $config -Encoding UTF8
    if ($profile -notcontains "path=$dir\$avd.avd" -or $profile -notcontains 'target=android-36' -or
        $properties -notcontains 'hw.device.name=pixel_10_pro_xl' -or
        $properties -notcontains 'image.sysdir.1=system-images\android-36\google_apis_playstore\x86_64\' -or
        $properties -notcontains 'tag.id=google_apis_playstore' -or
        $properties -notcontains 'abi.type=x86_64') { throw 'Nieprawidłowa ścieżka, profil lub obraz AVD.' }
}

function Assert-PlayPortsFree {
    $occupied = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners() |
        Where-Object { $_.Port -in 5580, 5581, 8562 }
    if ($occupied) { throw 'Port QA jest zajęty. Nie przejmuję procesu. Do sprawdzenia służy -Mode Check.' }
}

function Read-PlayAdb([string[]]$Arguments) {
    $ErrorActionPreference = 'Continue'
    $result = & $adb -s $serial @Arguments 2>$null
    if ($LASTEXITCODE -ne 0) { return '' }
    return ($result -join " ").Trim()
}

function Confirm-PlayInstance {
    $listeners = @(Get-NetTCPConnection -State Listen -LocalPort 5580,5581,8562)
    if (@($listeners | Select-Object -ExpandProperty OwningProcess -Unique).Count -ne 1 -or
        @($listeners | Select-Object -ExpandProperty LocalPort -Unique).Count -ne 3 -or
        ($listeners | Where-Object { $_.LocalAddress -notin '127.0.0.1', '::1' })) {
        throw 'Nieprawidłowe porty lub nasłuch spoza pętli zwrotnej.'
    }
    $ownerId = $listeners[0].OwningProcess
    $instance = Get-CimInstance Win32_Process -Filter "ProcessId=$ownerId"
    $command = $instance.CommandLine
    if (-not $instance.ExecutablePath -or
        -not $instance.ExecutablePath.StartsWith("$env:ANDROID_HOME\emulator\", [StringComparison]::OrdinalIgnoreCase) -or
        $command -notmatch '\s-grpc-use-token(\s|$)' -or $command -notmatch '\s-no-window(\s|$)' -or
        $command -notmatch '\s-gpu\s+host(\s|$)' -or
        (($command -match '\s-allow-host-audio(\s|$)') -ne $HostMicrophone.IsPresent)) {
        throw 'Proces ma inne parametry GPU, mikrofonu, okna lub gRPC niż oczekiwano.'
    }
    if ((Read-PlayAdb @('emu','avd','name')) -notmatch '^AccessOS_Play_QA\s+OK$') {
        throw 'Serial nie należy do profilu Play QA.'
    }
}

Assert-PlayDirectory
if ($Mode -eq 'Prepare') {
    if ($HostMicrophone) { throw 'Przygotowanie profilu nie korzysta z mikrofonu.' }
    Assert-PlayPortsFree
    if (-not (Test-Path -LiteralPath "$image\package.xml")) {
        # The installed SDK license may be reused. Never auto-accept a new agreement.
        'no' | & "$bin\android.exe" --no-metrics sdk install $package
        if ($LASTEXITCODE -ne 0) { throw 'Sprawdź licencję i komunikat menedżera SDK.' }
    }
    if (-not (Test-Path -LiteralPath "$image\system.img")) { throw 'Brak obrazu Androida 16 Google Play.' }
    if (-not (Test-Path -LiteralPath $dir)) { New-Item -ItemType Directory -Path $dir | Out-Null }
    if (-not (Test-Path -LiteralPath $ini) -and -not (Test-Path -LiteralPath "$dir\$avd.avd")) {
        'no' | & "$bin\avdmanager.bat" create avd -n $avd -k $package -d pixel_10_pro_xl
        if ($LASTEXITCODE -ne 0) { throw 'Tworzenie profilu Pixel 10 Pro XL nie powiodło się.' }
        Confirm-PlayProfile
        $changes = @{
            'PlayStore.enabled' = 'yes'; 'hw.gpu.enabled' = 'yes'; 'hw.gpu.mode' = 'host'
            'hw.lcd.vsync' = '120'; 'hw.ramSize' = '4G'; 'hw.camera.back' = 'none'; 'showDeviceFrame' = 'no'
        }
        $lines = Get-Content -LiteralPath $config -Encoding UTF8 | ForEach-Object {
            $key = ($_ -split '=', 2)[0]
            if ($changes.ContainsKey($key)) { "$key=$($changes[$key])" } else { $_ }
        }
        [IO.File]::WriteAllLines($config, [string[]]$lines, [Text.UTF8Encoding]::new($false))
    }
    Confirm-PlayProfile
    Write-Output 'Profil Pixel 10 Pro XL dla Androida 16 Google Play jest gotowy.'
    return
}

Confirm-PlayProfile
if ($Mode -eq 'Start') {
    Assert-PlayPortsFree
    $flags = "-avd $avd -port 5580 -memory 4096 -gpu host -vsync-rate 120 -timezone Europe/Warsaw -no-snapshot -no-boot-anim -no-metrics -grpc 8562 -grpc-use-token -no-window -camera-back none -camera-front none"
    if ($HostMicrophone) {
        if ((Read-Host 'To odrębna próba z prawdziwym mikrofonem PC. Aby go włączyć, wpisz MIKROFON') -cne 'MIKROFON') {
            throw 'Brak potwierdzenia. Niczego nie uruchomiono.'
        }
        $flags += ' -allow-host-audio'
    }
    $launcher = Start-Process -FilePath $emulator -ArgumentList $flags -WindowStyle Hidden -PassThru -RedirectStandardOutput "$dir\play.log" -RedirectStandardError "$dir\play.err"
    $limit = (Get-Date).AddMinutes(4)
    while ((Read-PlayAdb @('shell','getprop','sys.boot_completed')) -ne '1') {
        if ($launcher.HasExited -or (Get-Date) -ge $limit) {
            throw 'Start Play QA nie powiódł się. Sprawdź .local/play-avd/play.log i play.err.'
        }
        Start-Sleep -Seconds 2
    }
    Confirm-PlayInstance
    & $adb -s $serial shell cmd connectivity airplane-mode enable
    if ($LASTEXITCODE -ne 0) { throw 'Nie udało się włączyć trybu samolotowego.' }
    & $adb -s $serial shell svc wifi disable
    if ($LASTEXITCODE -ne 0) { throw 'Nie udało się wyłączyć Wi-Fi.' }
    Start-Sleep -Seconds 2
}
Confirm-PlayInstance
$checks = [ordered]@{
    'getprop sys.boot_completed' = '^1$'
    'getprop ro.build.version.sdk' = '^36$'
    'getprop ro.build.type' = '^user$'
    'getprop ro.debuggable' = '^0$'
    'id -u' = '^2000$'
    'settings get secure user_setup_complete' = '^1$'
    'settings get secure navigation_mode' = '^2$'
    'settings get global airplane_mode_on' = '^1$'
    'settings get global wifi_on' = '^0$'
    'wm size' = '1344x2992'
    'wm density' = '480'
    'pm path com.android.vending' = '^package:'
    'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME' = 'com.google.android.apps.nexuslauncher/'
}
foreach ($entry in $checks.GetEnumerator()) {
    if ((Read-PlayAdb @('shell', $entry.Key)) -notmatch $entry.Value) { throw "Nieudana kontrola $($entry.Key)" }
}
$display = Read-PlayAdb @('shell','dumpsys display')
if ($display -notmatch 'width=1344, height=2992, fps=120(\.0[0-9]*)?, vsync=120(\.0[0-9]*)?') {
    throw 'Panel emulatora nie udostępnia oczekiwanego trybu 120 Hz.'
}
if ($display -notmatch 'renderFrameRate ([0-9.]+)') { throw 'Brak informacji o aktualnym trybie renderowania.' }
$currentRate = $Matches[1]
[pscustomobject]@{
    AVD = $avd; Serial = $serial; gRPC = 'loopback 8562'; Android = '16, API 36 Google Play'
    Profile = 'Pixel 10 Pro XL, 1344x2992, 480 dpi, 120 Hz'; GestureNavigation = $true
    ReportedRenderRateHz = $currentRate
    HostMicrophoneFlag = $HostMicrophone.IsPresent; AirplaneMode = $true; WiFi = $false
}
