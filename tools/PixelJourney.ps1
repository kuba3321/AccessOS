[CmdletBinding()]
param([Parameter(Mandatory)][ValidatePattern('^[a-zA-Z0-9]+$')][string]$Name,
      [Parameter(Mandatory)][string[]]$Questions, [switch]$Explore)
. "$PSScriptRoot\Environment.ps1"
$serial='emulator-5582'
$avd='AccessOS_Gmail_QA'
$service='pl.accessos/pl.accessos.WalkService'
$extra=''
if ($Explore) {
    $serial='emulator-5580'
    $avd='AccessOS_Play_QA'
    $service='pl.accessos/pl.accessos.NavService:pl.accessos/pl.accessos.ExploreService'
    $extra=' --explore'
}
$base="$root\.local\d4\$Name"
if ((adb.exe -s $serial emu avd name | Select-Object -First 1) -cne $avd -or
    (adb.exe -s $serial shell settings get global airplane_mode_on) -ne '1' -or
    (adb.exe -s $serial shell settings get global wifi_on) -ne '0' -or
    (adb.exe -s $serial shell settings get secure enabled_accessibility_services) -ne $service -or
    !(adb.exe -s $serial reverse --list | Select-String 'localabstract:pl.accessos.nav tcp:18763')) {throw 'Expected paired isolated AVD'}
if ($Questions.Count -lt 1 -or $Questions.Count -gt 5 -or
    ($Questions | Where-Object { !$_.Trim() -or $_.Length -gt 240 -or $_ -match '[@\r\n]' })) {throw 'Use QA questions only'}
if (Get-ChildItem "$base.*" -ErrorAction SilentlyContinue) {throw 'New name required'}
$recorder=Start-Process -FilePath "$root\.local\qa\Scripts\python.exe" -WindowStyle Hidden -PassThru -ArgumentList "-I -B -X utf8 -u tools/WalkRecord.py $Name$extra" -RedirectStandardOutput "$base.capture" -RedirectStandardError "$base.err"
$until=(Get-Date).AddSeconds(16)
while (!(Test-Path "$base.ready")) {
    if ($recorder.HasExited -or (Get-Date) -gt $until) {throw 'Recorder failed to start'}
    Start-Sleep -Milliseconds 160
}
try {
    Start-Sleep -Milliseconds 800
    $t=(adb.exe -s $serial shell date '+%m-%d_%H:%M:%S.000').Trim().Replace('_',' ')
    $OutputEncoding=[Text.UTF8Encoding]::new($false)
    ($Questions -join [char]10) | adb.exe -s $serial shell -T "run-as pl.accessos sh -c 'umask 077; cat > files/walk.once'"
    if ($LASTEXITCODE) {throw 'Ticket failed'}
    # The only invocation. No taps, navigation ADB commands, or injected model replies.
    adb.exe -s $serial shell am broadcast -a pl.accessos.WALK -n pl.accessos/.WalkStart
    $until=(Get-Date).AddSeconds(128)
    do {
        Start-Sleep -Milliseconds 500
        $events=@(adb.exe -s $serial logcat -d -v time MilaWalk:I '*:S' | Where-Object {
            $_.Length -gt 18 -and $_.Substring(0,18) -ge $t -and $_ -match 'MilaWalk\(' })
        if ($recorder.HasExited) {throw 'Recorder stopped'}
    } until (($events -match 'end=') -or (Get-Date) -gt $until)
    $events | Set-Content -Encoding utf8 "$base.trace"
    $events | Where-Object { $_ -match 'end=|selected=|task=|played' }
    Start-Sleep -Milliseconds 900
} finally {
    'end' | Set-Content "$base.end"
    if (!$recorder.WaitForExit(35000) -or $recorder.ExitCode -ne 0) {throw 'Recording not finalized'}
}
if (!($events -match 'end=success')) {throw 'Walk incomplete'}
