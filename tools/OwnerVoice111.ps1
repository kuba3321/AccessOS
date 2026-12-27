#requires -Version 7.3
# One OWNER106 trial on a disposable AVD. Run from pwsh -NoProfile -File with
# redirected stdin (eight ASCII digits, optional final newline, then EOF).
# -Consent explicitly approves this single paid QA run with synthetic speech
# only and READ for one approved offline app, optionally with a status question.
# -ReadCorrection129 permits a synthetic correction and second READ in Logical Defense.
# -AllowPage111 instead permits one verified page change for hours109 only.
# -PageRecovery134 with -AllowPage111 tests two controller moves, a tester change
# before dispatch and a fresh decision on the changed hours109 page.
# The source bounds the grant. The model still selects the app and reading.
# -Text166 -Stroke170 -Source111 touch132 observes only a transient region
# change, a completed stroke and playback. It cannot certify an app outcome.
# -VoiceImage168 on AccessOS_stage158 (5586) alone enables READ + hybrid
# and a separate voice grant. The operator approves the single public image
# on the AVD panel. -Pcm supplies the goal and -NavPcm a synthetic status
# question released only when the image connection opens. No PC microphone.
# No preset decision or fallback to another source.
# Input: headerless mono s16le 16 kHz, 0.5–15 s. Output: s16le, see rate111.
[CmdletBinding()]
param(
    [switch]$Consent,
    # Synthetic text instead of microphone input. Private local files only.
    [switch]$Stroke170,
    [switch]$Broad174,
    [switch]$Invite174,
    [switch]$Text166,
    [switch]$A4166,
    [switch]$Stage166,
    [switch]$VoiceImage168,
    [Parameter(Mandatory)][string]$Pcm,
    [string]$NavPcm,
    [string]$Resume178,
    [Parameter(Mandatory)][string]$ResultPcm,
    [ValidateSet('clock','hours109','defence109','planetario109','stoic166','period166','jargon109','touch132',IgnoreCase=$false)]
    [string]$Source111 = 'clock',
    [switch]$AllowPage111,
    [switch]$ReadCorrection129,
    [switch]$PageRecovery134
)
$ErrorActionPreference = 'Stop'
if (!$Consent -or (!$Invite174 -and ![Console]::IsInputRedirected)) { throw 'Wymagane -Consent i przekierowane wejście standardowe.' }
$withNav = $PSBoundParameters.ContainsKey('NavPcm')
$pause178 = $PSBoundParameters.ContainsKey('Resume178')
if ($pause178 -and (!$VoiceImage168 -or !$Invite174 -or $Source111 -cnotin 'period166','defence109','hours109')) {
    throw 'Wznowienie tylko w odizolowanej próbie obrazu i głosu.'
}
if ($VoiceImage168 -and (!$withNav -or $Text166 -or $A4166 -or $AllowPage111 -or $ReadCorrection129 -or
        $PageRecovery134 -or (!$pause178 -and $Source111 -cnotin 'defence109','hours109'))) {
    throw 'Opcja -VoiceImage168 wymaga -NavPcm oraz -Source111 defence109 lub hours109 i wyklucza inne scenariusze.'
}
if (($A4166 -and !$Text166) -or ($Text166 -and ($withNav -or $AllowPage111 -or $ReadCorrection129 -or
        $PageRecovery134 -or $Source111 -ceq 'clock')) -or
        (!$Text166 -and !$VoiceImage168 -and $Source111 -cin 'stoic166','period166','jargon109')) { throw 'Sprzeczne opcje próby.' }
if ($Stroke170 -ne ($Source111 -ceq 'touch132') -or ($Stroke170 -and (!$Text166 -or $A4166))) {throw 'Oddzielna próba jednego gestu wymaga -Text166 -Stroke170 -Source111 touch132.'}
if ($Broad174 -and (!$Stroke170 -or !$Text166 -or $Source111 -cne 'touch132')) {throw 'Wymagany testowy cel gestu.'}
$isolated166 = $Text166 -or $Stage166 -or $VoiceImage168
$serial111 = if ($isolated166) {'emulator-5586'} else {'emulator-5576'}
$avd111 = if ($isolated166) {'AccessOS_stage158'} else {'AccessOS_I100'}
$ext111 = if ($Text166) {'.txt'} else {'.pcm'}
if ($PageRecovery134 -and (!$AllowPage111 -or $ReadCorrection129 -or $withNav -or $Source111 -cne 'hours109')) {
    throw 'Opcja -PageRecovery134 wymaga -AllowPage111 i -Source111 hours109 oraz wyklucza -NavPcm i -ReadCorrection129.'
}
if ($ReadCorrection129 -and ($Source111 -cne 'defence109' -or !$withNav -or $AllowPage111)) {
    throw 'Opcja -ReadCorrection129 wymaga -Source111 defence109 i -NavPcm oraz wyklucza -AllowPage111.'
}
if ($AllowPage111 -and ($Source111 -cne 'hours109' -or $withNav)) {
    throw 'Opcja -AllowPage111 wymaga -Source111 hours109 i wyklucza -NavPcm.'
}
$common = git -C $PSScriptRoot rev-parse --path-format=absolute --git-common-dir
if ($LASTEXITCODE) { throw 'Brak lokalnego repozytorium.' }
$localRoot = [IO.Path]::GetFullPath((Join-Path (Split-Path $common -Parent) '.local'))

function Resolve-OwnerPcm111([string]$Path) {
    $full = [IO.Path]::GetFullPath($ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Path))
    if (!$full.StartsWith("$localRoot\",[StringComparison]::OrdinalIgnoreCase) -or
        $full.Substring($localRoot.Length) -match ':' -or [IO.Path]::GetExtension($full) -ine $ext111) {
        throw 'Wymagane lokalne pliki .pcm w .local.'
    }
    for ($dir = [IO.Directory]::GetParent($full); $dir.FullName.Length -ge $localRoot.Length; $dir = $dir.Parent) {
        if (!$dir.Exists -or ($dir.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            throw 'Wymagany istniejący katalog lokalny bez przekierowań.'
        }
    }
    $full
}

function Read-OwnerPcm111([string]$Path) {
    $file = [IO.FileInfo]::new((Resolve-OwnerPcm111 $Path))
    if (!$file.Exists -or ($file.Attributes -band [IO.FileAttributes]::ReparsePoint) -or
        $file.Length -lt 16000 -or $file.Length -gt 480000 -or $file.Length % 2) {
        throw 'Wymagany syntetyczny PCM mono s16le 16 kHz o długości od 0,5 do 15 sekund.'
    }
    $bytes = [IO.File]::ReadAllBytes($file.FullName)
    if ($bytes.Length -ne $file.Length -or [Text.Encoding]::ASCII.GetString($bytes,0,4) -in 'RIFF','OggS','fLaC') {
        throw 'Wymagany surowy PCM bez nagłówka.'
    }
    return ,$bytes
}

if ($Text166) {
    $file=[IO.FileInfo]::new((Resolve-OwnerPcm111 $Pcm))
    if (!$file.Exists -or ($file.Attributes -band [IO.FileAttributes]::ReparsePoint) -or
        $file.Length -notin 1..2000) { throw 'Wyłącznie syntetyczny cel testowy.' }
    $question=[IO.File]::ReadAllBytes($file.FullName)
    $text=[Text.UTF8Encoding]::new($false,$true).GetString($question)
    if ($text.Length -notin 1..500 -or $text -match '[\p{C}]') {throw 'Format celu QA.'}
} else { $question = Read-OwnerPcm111 $Pcm }
if ($withNav) { $navQuestion = Read-OwnerPcm111 $NavPcm }
if ($pause178) { $resumeQuestion = Read-OwnerPcm111 $Resume178 }
$destination = Resolve-OwnerPcm111 $ResultPcm
if (Test-Path -LiteralPath $destination) { throw 'Wskaż nowy plik wyniku.' }
. "$PSScriptRoot\Environment.ps1"
$adb111 = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
$service111 = 'pl.accessos.qa/pl.accessos.NavService'
$inputs111 = 'files/owner111.pin files/owner111.pcm files/owner111-nav.pcm files/owner111-resume.pcm files/owner111-result.pcm'

if ($Text166) { $inputs111+=' files/owner166-goal.txt files/owner166-result.txt' }

# Do not inherit stdin, print instrumentation output or put input bytes in argv.
function Invoke-OwnerAdb111([string[]]$Command, [byte[]]$Data, [int]$Timeout = 15000, [switch]$Binary) {
    $process = [Diagnostics.Process]::new()
    $info = $process.StartInfo
    $info.FileName = $adb111
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardInput = $info.RedirectStandardOutput = $info.RedirectStandardError = $true
    foreach ($part in (@('-s',$serial111) + $Command)) { $info.ArgumentList.Add($part) }
    $buffer = [IO.MemoryStream]::new()
    try {
        if (!$process.Start()) { throw 'Brak ADB.' }
        $outputTask = $process.StandardOutput.BaseStream.CopyToAsync($buffer)
        $errorTask = $process.StandardError.BaseStream.CopyToAsync([IO.Stream]::Null)
        if ($Data) {
            $write = $process.StandardInput.BaseStream.WriteAsync($Data,0,$Data.Length)
            if (!$write.Wait($Timeout)) { throw 'Przerwany transfer QA.' }
        }
        $process.StandardInput.Close()
        if (!$process.WaitForExit($Timeout) -or $process.ExitCode -ne 0 -or
            !$outputTask.Wait(3000) -or !$errorTask.Wait(3000)) { throw 'Niepotwierdzony wynik ADB.' }
        if ($Binary) { return ,$buffer.ToArray() }
        [Text.Encoding]::UTF8.GetString($buffer.ToArray()).Trim()
    } finally {
        try { if (!$process.HasExited) { $process.Kill() } } finally { $process.Dispose(); $buffer.Dispose() }
    }
}

function Invoke-OwnerShell111([string]$Command) {
    Invoke-OwnerAdb111 @('shell','-T',$Command)
}

function Assert-OwnerDevice111 {
    if ((Invoke-OwnerAdb111 @('emu','avd','name')) -cnotmatch ('^'+$avd111+'(?:[\r\n]+OK)?$') -or
        (Invoke-OwnerShell111 'getprop ro.kernel.qemu') -ne '1' -or
        (Invoke-OwnerShell111 'getprop ro.hardware') -cne 'ranchu' -or
        (Invoke-OwnerShell111 'getprop ro.build.version.sdk') -ne '36' -or
        (Invoke-OwnerShell111 'am get-current-user') -ne '0') { throw "Niezweryfikowany emulator $serial111." }
}

function Assert-OwnerIsolation111 {
    Assert-OwnerDevice111
    if ((Invoke-OwnerShell111 "pm list users | grep -c 'UserInfo{'") -ne '1' -or
        (Invoke-OwnerShell111 "dumpsys account | grep -E '^[[:space:]]*Accounts:'") -cnotmatch '^Accounts:[ \t]*0$' -or
        (Invoke-OwnerShell111 "dumpsys package pl.accessos.qa | grep 'android.permission.RECORD_AUDIO: granted='") -cnotmatch '^android\.permission\.RECORD_AUDIO: granted=false(?:,.*)?$') {
        throw 'Wymagany pojedynczy profil bez kont i odmowa mikrofonu QA.'
    }
    if ($Source111 -ceq 'clock' -and (Invoke-OwnerShell111 'pm list packages -s com.android.deskclock') -cne 'package:com.android.deskclock') {
        throw 'Wymagany systemowy Zegar.'
    }
}

function Assert-OwnerDigest111([string]$Package,[string]$Digest) {
    $installed = Invoke-OwnerShell111 "pm path $Package"
    if ($installed -cnotmatch '^package:(/data/app/[A-Za-z0-9_~=/.-]+/base\.apk)$' -or
        (Invoke-OwnerShell111 "sha256sum $($Matches[1])") -notmatch "^$digest\s") {
        throw "Na AVD brak zatwierdzonego APK dla $Package."
    }
}

function Assert-OwnerApk111([string]$Package,[string]$Apk) {
    $digest = (Get-FileHash -LiteralPath (Join-Path $root "app/build/outputs/apk/$Apk") -Algorithm SHA256).Hash
    Assert-OwnerDigest111 $Package $digest
}

function Send-OwnerInput111([string]$Name,[byte[]]$Data) {
    # adb shell on Windows treats 0x1a as EOF even without a PTY. Keep binary
    # clips on stdin, encoded only for this transfer. Never place a PIN in argv.
    $binary=$Name.EndsWith('.pcm')
    $reader=if ($binary) {'base64 -d'} else {'cat'}
    $wire=if ($binary) {,[Text.Encoding]::ASCII.GetBytes([Convert]::ToBase64String($Data))} else {,$Data}
    $command = "run-as pl.accessos.qa sh -c 'umask 077; set -C; $reader > files/$Name && wc -c < files/$Name'"
    try { $written=Invoke-OwnerAdb111 @('shell','-T',$command) $wire }
    finally { if ($binary) { [Array]::Clear($wire) } }
    if ($written -cnotmatch '^[0-9]{1,6}$' -or [int]$written -ne $Data.Length) {
        $size=if($written -cmatch '^[0-9]{1,6}$'){$written}else{'unknown'}
        throw "Niepotwierdzony transfer do prywatnego katalogu QA ($size / $($Data.Length))."
    }
}

# Authorised stageclose QA only. Keep an invite in-process instead of piping
# its value through another shell. Never pass the owner token to the emulator.
function Send-OwnerInvite174 {
    if (!$Consent -or !$isolated166 -or $serial111 -cne 'emulator-5586' -or
        $avd111 -cne 'AccessOS_stage158' -or (!$Broad174 -and !$VoiceImage168)) {throw 'QA scope'}
    $origin='https://oai-stageclose---mila-example.invalid'
    $raw=$null
    $digits=$null
    $auth=$null
    $reply=$null
    try {
        $raw=[Security.Cryptography.ProtectedData]::Unprotect(
            [IO.File]::ReadAllBytes((Join-Path $localRoot 'openai101/trial.protected')),
            $null,[Security.Cryptography.DataProtectionScope]::CurrentUser)
        if ($raw.Length -ne 32) {throw 'QA key'}
        $auth=@{Authorization='Bearer '+[Convert]::ToBase64String($raw).TrimEnd('=').Replace('+','-').Replace('/','_')}
        $state=Invoke-RestMethod -Uri "$origin/v1/sessions" -Headers $auth -MaximumRedirection 0 -TimeoutSec 10
        if (!$state -or $state.development -or $state.paired -or $state.owner) {throw 'busy'}
        $cost=Invoke-RestMethod -Uri "$origin/v1/budget" -Headers $auth -MaximumRedirection 0 -TimeoutSec 10
        if ($cost.blocked -ne $false -or $cost.overrun -ne 0 -or $null -eq $cost.trial -or $cost.trial -lt 0 -or
            $cost.trial -gt 1380000000 -or $cost.limit -ne 10000000000 -or $cost.otherMeterNano -ne 0) {throw 'budget'}
        $reply=Invoke-RestMethod -Uri "$origin/v1/invite" -Headers $auth -MaximumRedirection 0 -Method Post -TimeoutSec 10 -ContentType 'application/json' -Body '{"owner":true,"version":106}'
        if ($reply.pin -cnotmatch '^[0-9]{8}$') {throw 'invitation'}
        $digits=[Text.Encoding]::ASCII.GetBytes($reply.pin)
        Send-OwnerInput111 'owner111.pin' $digits
    } catch {throw "Nie udało się przygotować jednorazowego zaproszenia QA. Wiersz $($_.InvocationInfo.ScriptLineNumber)."}
    finally {
        if ($null -ne $digits) {[Array]::Clear($digits)}
        if ($null -ne $raw) {[Array]::Clear($raw)}
        $auth=$null
        $reply=$null
    }
}

function Send-OwnerPin111 {
    $stream = [Console]::OpenStandardInput()
    $digits = [byte[]]::new(8)
    try {
        for ($i = 0; $i -lt 8; $i++) {
            $b = $stream.ReadByte()
            if ($b -lt 48 -or $b -gt 57) { throw 'Nieprawidłowy format zaproszenia QA.' }
            $digits[$i] = $b
        }
        $end = $stream.ReadByte()
        if ($end -eq 13) { $end = $stream.ReadByte() }
        if ($end -eq 10) { $end = $stream.ReadByte() }
        if ($end -ne -1) { throw 'Nieprawidłowy format zaproszenia QA.' }
        Send-OwnerInput111 'owner111.pin' $digits
    } finally { [Array]::Clear($digits); $stream.Dispose() }
}

function Assert-OwnerOffline111 {
    if ((Invoke-OwnerShell111 'settings get global airplane_mode_on') -ne '1' -or
        (Invoke-OwnerShell111 'settings get global wifi_on') -ne '0') {
        throw 'Wymagany tryb samolotowy i wyłączone Wi-Fi.'
    }
}

function Restore-OwnerDevice111 {
    Assert-OwnerDevice111
    $restoreServices = if ($services -eq 'null') { 'settings delete secure enabled_accessibility_services' }
                       else { "settings put secure enabled_accessibility_services ''" }
    $restoreEnabled = if ($enabled -eq 'null') { 'settings delete secure accessibility_enabled' }
                      else { 'settings put secure accessibility_enabled 0' }
    $failed = $false
    foreach ($command in @('svc wifi disable', 'cmd connectivity airplane-mode enable', $restoreServices,
            'am force-stop pl.accessos.qa', $restoreEnabled, "run-as pl.accessos.qa rm -f $inputs111")) {
        try { $null = Invoke-OwnerShell111 $command } catch { $failed = $true }
    }
    for ($i=0; $i -lt 12 -and (Invoke-OwnerShell111 'settings get global wifi_on') -ne '0'; $i++) {
        Start-Sleep -Milliseconds 250
    }
    Assert-OwnerOffline111
    if ($failed -or (Invoke-OwnerShell111 'settings get secure enabled_accessibility_services') -cne $services -or
        (Invoke-OwnerShell111 'settings get secure accessibility_enabled') -cne $enabled) {
        throw 'Nie potwierdzono przywrócenia izolacji QA. Sprawdź AVD przed dalszą pracą.'
    }
    Assert-OwnerIsolation111
}

Assert-OwnerIsolation111
Assert-OwnerOffline111
Assert-OwnerApk111 'pl.accessos.qa' 'mobileQa/app-mobileQa.apk'
Assert-OwnerApk111 'pl.accessos.qa.test' 'androidTest/mobileQa/app-mobileQa-androidTest.apk'
# Match ExternalApp109 before transferring the invitation or enabling networking.
if ($Source111 -cne 'clock') {
    $package111,$digest111 = @{
        touch132 = @('com.msapps.touchdetector','fb5d13c3921bb0ff27c763246480e0caad384e0f722dffef2fd6988cdf85259c')
        period166 = @('com.sidhant.periodictable','a65b7137b808255782d379bfd23e6d186c52294c1d57fc840718145324baee46')
        stoic166 = @('app.reading.stoic.stoicreading2','91d832e67662da6e97dfed911bf059a32cbeec1251b708367b2470680ff9d252')
        jargon109 = @('com.hackerapps.jargon','1e201d741e9a6a80e2f0989be0a0f9904bec6600243cfce72770cfb89630516d')
        hours109 = @('com.chancehorizon.just24hoursplus','430d72015dcc9c4137d2fdcda33df0ebefb8fc44c0452f3bd2b9081aaead9a6a')
        defence109 = @('za.co.lukestonehm.logicaldefence','6f7a6af0fe4a333acdcf0271e46bb739276b3b9fc677df50e05f0a2175b81a48')
        planetario109 = @('com.jacquesb.planetario_a','3312359154b1f0343388e71baeef5bba7940f08c30c94a9c35eeec45f89c3fc4')
    }[$Source111]
    Assert-OwnerDigest111 $package111 $digest111
}
$services = Invoke-OwnerShell111 'settings get secure enabled_accessibility_services'
$enabled = Invoke-OwnerShell111 'settings get secure accessibility_enabled'
if ($services -cnotin @('null','') -or $enabled -cnotin @('null','0')) { throw 'Aktywna usługa dostępności.' }
$null = Invoke-OwnerShell111 "run-as pl.accessos.qa sh -c 'mkdir -p files && for f in files/one.pin $inputs111; do test ! -e `$f || exit 1; done'"

try {
    if ($Text166) { Send-OwnerInput111 'owner166-goal.txt' $question }
    else { Send-OwnerInput111 'owner111.pcm' $question }
    if ($withNav) { Send-OwnerInput111 'owner111-nav.pcm' $navQuestion }
    if ($pause178) { Send-OwnerInput111 'owner111-resume.pcm' $resumeQuestion }
    if ($Invite174) { Send-OwnerInvite174 } else { Send-OwnerPin111 }
    $null = Invoke-OwnerShell111 "settings put secure enabled_accessibility_services $service111"
    $null = Invoke-OwnerShell111 'settings put secure accessibility_enabled 1'
    $null = Invoke-OwnerShell111 'cmd connectivity airplane-mode disable'
    # The disposable emulator may have mobile data disabled. Use its virtual
    # Wi-Fi, known to be off on entry, without changing the mobile data setting.
    $null = Invoke-OwnerShell111 'svc wifi enable'
    for ($i = 0; $i -lt 30; $i++) {
        $ready = Invoke-OwnerShell111 "dumpsys connectivity | grep -cE 'Active default network: [0-9]+' || true"
        if ($ready -eq '1') { break }
        Start-Sleep -Milliseconds 500
    }
    Assert-OwnerIsolation111
    if ($ready -ne '1' -or (Invoke-OwnerShell111 'settings get global airplane_mode_on') -ne '0' -or
        (Invoke-OwnerShell111 'settings get secure enabled_accessibility_services') -cne $service111 -or
        (Invoke-OwnerShell111 'settings get secure accessibility_enabled') -ne '1') {
        throw 'Nie potwierdzono sieci i wyłącznej usługi dostępności QA.'
    }
    $nav = if ($withNav) { 'yes' } else { 'no' }
    $sourceArg = if ($Source111 -cne 'clock') { " -e source111 $Source111" } else { '' }
    $pageArg = if ($AllowPage111) { ' -e page111 yes' } else { '' }
    $correctionArg = if ($ReadCorrection129) { ' -e correction129 yes' } else { '' }
    $recoveryArg = if ($PageRecovery134) { ' -e recovery134 yes' } else { '' }
    $testArg=if ($Stroke170) {
        if ($Broad174) { [Console]::Error.WriteLine('Na 5586 potwierdź wyłącznie konkretny ruch na odizolowanej planszy QA. STOP przerywa próbę.') }
        else { [Console]::Error.WriteLine('Na 5586 sprawdź osobno zgodę na obraz pustej planszy i na pojedynczy ruch. STOP przerywa próbę.') }
        ' -e text166 yes -e stroke170 one-swipe'
    } elseif ($VoiceImage168) {
        [Console]::Error.WriteLine('Na AVD 5586 potwierdź osobiście tylko zgodę na obraz publicznego okna tej próby. STOP przerywa zadanie.')
        if ($pause178) { ' -e voiceImage168 yes -e pause178 yes' } else { ' -e voiceImage168 yes' }
    } elseif ($A4166) {' -e text166 yes -e a4166 yes'} elseif ($Text166) {' -e text166 yes'} else {''}
    $command = "am instrument -w -e suites OwnerTrial111Test -e serial111 $serial111 -e nav111 $nav$testArg$sourceArg$pageArg$correctionArg$recoveryArg pl.accessos.qa.test/pl.accessos.PilotChecks"
    $report = (Invoke-OwnerAdb111 @('shell','-T',$command) -Timeout 180000) -split '\r?\n'
    $fields = @{stage111='unknown'}
    $trialLine = 'unknown'
    $reason = 'unknown'
    foreach ($line in $report) {
        if ($line -cmatch '^INSTRUMENTATION_RESULT: reason111=(identity|digest|permissions|offer|route|decision|status|correction|recovery|reading|playback|citation|pause)$') {
            $reason = $Matches[1]
        }
        if ($line -cmatch '^INSTRUMENTATION_RESULT: problem=Owner trial stopped at ([0-9]{1,4})$') {
            $trialLine = $Matches[1]
        }
        if ($line -cmatch '^INSTRUMENTATION_RESULT: stage111=(input|service|pair|grant|scribe|plan|navigate|proof|cleanup|complete)$') {
            $fields.stage111 = $Matches[1]
        }
        if ($line -cmatch '^INSTRUMENTATION_RESULT: page111=' -and
            (!$AllowPage111 -or $line -cne 'INSTRUMENTATION_RESULT: page111=VERIFIED')) {
            throw 'Niezgodny wynik zmiany strony QA. Nie powtarzaj próby.'
        }
        if ($line -cmatch '^INSTRUMENTATION_RESULT: correction129=' -and
            (!$ReadCorrection129 -or $line -cne 'INSTRUMENTATION_RESULT: correction129=VERIFIED')) {
            throw 'Niezgodny wynik korekty odczytu QA. Nie powtarzaj próby.'
        }
        if ($line -cmatch '^INSTRUMENTATION_RESULT: recovery134=' -and
            (!$PageRecovery134 -or $line -cne 'INSTRUMENTATION_RESULT: recovery134=VERIFIED')) {
            throw 'Niezgodny wynik wznowienia nawigacji QA. Nie powtarzaj próby.'
        }
        if (($AllowPage111 -or $ReadCorrection129) -and $line -cmatch '^INSTRUMENTATION_RESULT: calls111=' -and
            $line -cnotmatch '^INSTRUMENTATION_RESULT: calls111=[0-9]+$') {
            throw 'Nieprawidłowy licznik wywołań QA. Nie powtarzaj próby.'
        }
        if ($line -cmatch '^INSTRUMENTATION_RESULT: (stroke170|voiceImage168|pause178|phase178|text166|a4166|read166|moves166|source111|owner111|calls111|delay111|nav111|page111|correction129|recovery134|rate111|samples111|revoked111|denied111|cleared111)=([a-zA-Z0-9_]+)$') {
            if ($fields.ContainsKey($Matches[1])) { throw 'Niejednoznaczny wynik QA.' }
            $fields[$Matches[1]] = $Matches[2]
        }
    }
    if ($Stroke170) {
        [pscustomobject]$fields |ConvertTo-Json -Compress
        if ($report -cnotcontains 'INSTRUMENTATION_CODE: -1' -or $fields.source111 -cne 'touch132' -or
            $fields.stroke170 -cne 'OBSERVED' -or $fields.calls111 -cne $(if ($Broad174) {'2'} else {'3'}) -or $fields.stage111 -cne 'complete' -or
            $fields.revoked111 -cne '204' -or $fields.denied111 -cne '401' -or $fields.cleared111 -cne 'true') {
            throw "Niepotwierdzony gest. Etap $($fields.stage111), powód $reason, wiersz $trialLine."
        }
        return
    }
    if ($Text166) {
        if ($report -cnotcontains 'INSTRUMENTATION_CODE: -1' -or $fields.source111 -cne $Source111 -or
            $fields.text166 -cne 'VERIFIED' -or $fields.stage111 -cne 'complete' -or
            $fields.revoked111 -cne '204' -or $fields.denied111 -cne '401' -or $fields.cleared111 -cne 'true' -or
            [int]$fields.calls111 -notin 2..8 -or ($A4166 -and $fields.a4166 -cne 'VERIFIED')) {
            [pscustomobject]$fields | ConvertTo-Json -Compress
            throw "Niepotwierdzona próba tekstowa. Etap $($fields.stage111), powód $reason, wiersz $trialLine."
        }
        $audio = Invoke-OwnerAdb111 @('exec-out','run-as pl.accessos.qa cat files/owner166-result.txt') -Binary
        if ($audio.Length -notin 1..8192) {throw 'Niepoprawny odczyt tekstu QA.'}
        $pcm166=Invoke-OwnerAdb111 @('exec-out','run-as pl.accessos.qa cat files/owner111-result.pcm') -Binary
        if ($pcm166.Length -ne 2 * [int]$fields.samples111) {throw 'Niepełny dźwięk odczytu QA.'}
        $out166=[IO.File]::Open("$destination.pcm",[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None)
        try { $out166.Write($pcm166,0,$pcm166.Length) } finally { $out166.Dispose() }
    } else {
    if ($pause178) {
        [pscustomobject]$fields |ConvertTo-Json -Compress
        if ($fields.pause178 -cne 'VERIFIED' -or [int]$fields.calls111 -notin 5..6) {
            throw "Niezweryfikowana pauza, wznowienie lub odczyt ($reason, $trialLine). Sprawdź etap i koszt przed kolejną próbą."
        }
    }
    $expectedCalls = if ($pause178) { $fields.calls111 } elseif ($PageRecovery134) { '5' } elseif ($ReadCorrection129) { '4' } elseif ($withNav -or $AllowPage111) { '3' } else { '2' }
    if ($report -cnotcontains 'INSTRUMENTATION_CODE: -1' -or $fields.owner111 -cne 'PLAYED' -or
        ($AllowPage111 -and $fields.page111 -cne 'VERIFIED') -or
        ($PageRecovery134 -and $fields.recovery134 -cne 'VERIFIED') -or
        ($ReadCorrection129 -and $fields.correction129 -cne 'VERIFIED') -or
        ($VoiceImage168 -and $fields.voiceImage168 -cne 'VERIFIED') -or
        (!$VoiceImage168 -and $fields.ContainsKey('voiceImage168')) -or
        $fields.stage111 -cne 'complete' -or $fields.source111 -cne $Source111 -or
        $fields.revoked111 -cne '204' -or $fields.denied111 -cne '401' -or $fields.cleared111 -cne 'true' -or
        ($fields.calls111 -cne $expectedCalls -and !($VoiceImage168 -and $fields.calls111 -ceq '4')) -or $fields.rate111 -notmatch '^[0-9]{4,5}$' -or
        [int]$fields.rate111 -lt 8000 -or [int]$fields.rate111 -gt 48000 -or
        $fields.samples111 -notmatch '^[1-9][0-9]{0,6}$' -or
        (!$withNav -and $fields.nav111 -cne 'OFF') -or ($withNav -and $fields.nav111 -cne 'ANSWERED')) {
        throw "Niepotwierdzony wynik lub odwołanie sesji OWNER ($Source111, $($fields.stage111), $reason, linia $trialLine, wywołania $($fields.calls111), sygnał $($fields.nav111), odwołanie $($fields.revoked111), odmowa $($fields.denied111), sprzątanie $($fields.cleared111)). Nie powtarzaj próby."
    }
    $audio = Invoke-OwnerAdb111 @('exec-out','run-as pl.accessos.qa cat files/owner111-result.pcm') -Binary
    if ($audio.Length -ne 2 * [int]$fields.samples111) { throw 'Niepełny wynik PCM.' }
    }
} finally {
    Restore-OwnerDevice111
}

$outFile = [IO.File]::Open($destination,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None)
try { $outFile.Write($audio,0,$audio.Length) } finally { $outFile.Dispose() }
[pscustomobject]$fields | ConvertTo-Json -Compress
