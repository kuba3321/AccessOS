[CmdletBinding()]
param([ValidateSet('Check','Start','Offline')][string]$Mode='Check')
. "$PSScriptRoot\Environment.ps1"
$env:ANDROID_AVD_HOME = "$root\.local\gmail-avd"
$dir = $env:ANDROID_AVD_HOME
$avd = 'AccessOS_Gmail_QA'
$serial = 'emulator-5582'
$cfg = "$dir\$avd.avd\config.ini"
$img = 'system-images;android-36;google_apis_playstore;x86_64'
if ($Mode -eq 'Start') {
    if (Get-NetTCPConnection -LocalPort 5582,5583,8564 -State Listen -ErrorAction SilentlyContinue) { throw 'Port QA zajety' }
    if (!(Test-Path -LiteralPath $dir)) { New-Item -ItemType Directory -Path $dir | Out-Null }
    if (!(Test-Path -LiteralPath "$dir\$avd.ini") -and !(Test-Path -LiteralPath "$dir\$avd.avd")) {
        'no' | & "$env:ANDROID_HOME\cmdline-tools\latest\bin\avdmanager.bat" create avd -n $avd -k $img -d pixel_10_pro_xl
        if ($LASTEXITCODE) {throw 'Blad tworzenia AVD'}
        $settings = @{'PlayStore.enabled'='yes';'hw.gpu.enabled'='yes';'hw.gpu.mode'='host';'showDeviceFrame'='no';'hw.camera.back'='none';'hw.camera.front'='none';'hw.ramSize'='3G'}
        $lines = Get-Content -LiteralPath $cfg -Encoding UTF8 | ForEach-Object {
            $key=($_ -split '=',2)[0]
            if ($settings.ContainsKey($key)) { "$key=$($settings[$key])" } else { $_ }
        }
        [IO.File]::WriteAllLines($cfg,[string[]]$lines,[Text.UTF8Encoding]::new($false))
    }
    if ((Get-Content "$dir\$avd.ini") -notcontains "path=$dir\$avd.avd" -or (Get-Content $cfg) -notcontains 'tag.id=google_apis_playstore') { throw 'Bledny profil' }
    # This window is for the account owner. No screen, audio, log or keyboard capture.
    $flags="-avd $avd -port 5582 -memory 3072 -gpu host -timezone Europe/Warsaw -no-snapshot -no-boot-anim -no-metrics -grpc 8564 -grpc-use-token -camera-back none -camera-front none"
    $process=Start-Process -FilePath "$env:ANDROID_HOME\emulator\emulator.exe" -WindowStyle Normal -ArgumentList $flags -PassThru
    $until=(Get-Date).AddMinutes(3)
    do {
        if ($process.HasExited -or (Get-Date) -gt $until) {throw 'AVD nie wystartowal'}
        Start-Sleep -Seconds 2
        $ErrorActionPreference = 'Continue'
        try { $ready = & adb.exe -s $serial shell getprop sys.boot_completed 2>$null }
        finally { $ErrorActionPreference = 'Stop' }
    } until ($ready -eq '1')
}
if ((Get-Content "$dir\$avd.ini") -notcontains "path=$dir\$avd.avd" -or
    (Get-Content $cfg) -notcontains 'image.sysdir.1=system-images\android-36\google_apis_playstore\x86_64\' -or
    (Get-Content $cfg) -notcontains 'abi.type=x86_64') { throw 'Bledny profil' }
$ports = @(Get-NetTCPConnection -LocalPort 5582,5583,8564 -State Listen)
if (@($ports.OwningProcess | Select-Object -Unique).Count -ne 1 -or
    @($ports.LocalPort | Select-Object -Unique).Count -ne 3 -or
    ($ports | Where-Object { $_.LocalAddress -notin '127.0.0.1','::1' })) { throw 'Bledne porty' }
$proc=Get-CimInstance Win32_Process -Filter "ProcessId=$($ports[0].OwningProcess)"
if (!$proc.ExecutablePath.StartsWith("$env:ANDROID_HOME\emulator\",[StringComparison]::OrdinalIgnoreCase) -or
    $proc.CommandLine -notmatch ' -avd AccessOS_Gmail_QA ' -or $proc.CommandLine -notmatch ' -grpc-use-token( |$)' -or
    $proc.CommandLine -match ' -allow-host-audio') { throw 'Bledny proces AVD' }
if ((& adb.exe -s $serial emu avd name | Select-Object -First 1) -cne $avd) { throw 'Bledny AVD' }
if ((& adb.exe -s $serial shell getprop ro.debuggable) -ne '0' -or
    (& adb.exe -s $serial shell getprop ro.build.version.sdk) -ne '36' -or
    @(& adb.exe -s $serial shell pm list packages -s -e --user 0 com.google.android.gm) -notcontains 'package:com.google.android.gm' -or
    !(& adb.exe -s $serial shell cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p com.google.android.gm | Select-String '^com\.google\.android\.gm/')) { throw 'Brak Gmail lub bledny obraz' }
if ($Mode -eq 'Offline') {
    & adb.exe -s $serial shell cmd connectivity airplane-mode enable
    & adb.exe -s $serial shell svc wifi disable
    Start-Sleep -Seconds 2
    if ((& adb.exe -s $serial shell settings get global airplane_mode_on) -ne '1' -or
        (& adb.exe -s $serial shell settings get global wifi_on) -ne '0') {throw 'AVD nadal online'}
}
Write-Output "$avd $serial Gmail installed"
