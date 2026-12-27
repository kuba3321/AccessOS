# Local QA operator. Does not install apps, issue codes, enable services or alter networking.
# Prepare and Cleanup are separate one-off commands for the dedicated empty 5576 profile.
# For a run supply one approved UTF-8 prompt and a new file under the local .local directory.
#requires -Version 7.3
[CmdletBinding(DefaultParameterSetName='Read')]
param(
    [Parameter(Mandatory, ParameterSetName='Registry')][ValidateSet('Prepare','Cleanup','Inspect')][string]$Mode,
    [Parameter(Mandatory, ParameterSetName='Read')][string]$InputFile,
    [Parameter(Mandatory, ParameterSetName='Read')][string]$ResultFile,
    [Parameter(ParameterSetName='Read')][switch]$Intervene,
    # One explicit local transition, only if the existing external tab policy allows it.
    [Parameter(ParameterSetName='Registry')][switch]$AllowTab109,
    [Parameter(ParameterSetName='Registry')][switch]$AllowPage111,
    # Keep Clock104 as the only default. The other profiles are fixed, never arbitrary packages.
    [Alias('Profile')][ValidateSet('Clock104','Public105','Combined105','Owner105','Atlas107',
        'Planetario109','Defence109','Jargon109','Hours109')][string]$TrialProfile = 'Clock104'
)
$ErrorActionPreference = 'Stop'
$requested = $PSCmdlet.ParameterSetName -eq 'Read'
$atlas = $TrialProfile -eq 'Atlas107'
$external109 = @{
    Planetario109 = @('com.jacquesb.planetario_a','3312359154b1f0343388e71baeef5bba7940f08c30c94a9c35eeec45f89c3fc4')
    Defence109 = @('za.co.lukestonehm.logicaldefence','6f7a6af0fe4a333acdcf0271e46bb739276b3b9fc677df50e05f0a2175b81a48')
    Jargon109 = @('com.hackerapps.jargon','1e201d741e9a6a80e2f0989be0a0f9904bec6600243cfce72770cfb89630516d')
    Hours109 = @('com.chancehorizon.just24hoursplus','430d72015dcc9c4137d2fdcda33df0ebefb8fc44c0452f3bd2b9081aaead9a6a')
}[$TrialProfile]
if ($AllowTab109 -and !$external109) { throw 'Zmiana zakładki wymaga osobnego profilu 109.' }
if ($AllowPage111 -and (!$external109 -or $AllowTab109)) { throw 'Próba strony wymaga profilu 109 bez zgody na kliknięcie.' }
if ($external109 -and ($requested -or $Mode -ne 'Inspect')) { throw 'Profil 109 wymaga trybu Inspect bez plików.' }
if ($atlas -and ($requested -or $Mode -ne 'Inspect')) { throw 'Atlas wymaga jednorazowego trybu Inspect bez plików.' }
$listTrial = !$atlas -and !$external109 -and $TrialProfile -ne 'Clock104'
if ($listTrial -and $Intervene) { throw 'Zmiana widoku przez testera jest niedozwolona w tym profilu.' }
if ($requested) {
    $source = (Resolve-Path -LiteralPath $InputFile).Path
    $destination = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($ResultFile)
}
. "$PSScriptRoot\Environment.ps1"
$adb104 = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
$serial104 = 'emulator-5576'
$encoding104 = [Text.UTF8Encoding]::new($false,$true)
$package104 = 'pl.accessos.qa'

function Invoke-AcceptanceAdb {
    $lines = @(& $adb104 -s $serial104 @args 2>$null)
    if ($LASTEXITCODE -ne 0) { throw 'Błąd połączenia z kontrolnym AVD.' }
    $lines
}

function Assert-AcceptanceDevice([switch]$AfterRun) {
    $name = @(Invoke-AcceptanceAdb emu avd name)
    if ($name[0].Trim() -cne 'AccessOS_I100' -or
        (Invoke-AcceptanceAdb shell getprop ro.kernel.qemu) -ne '1' -or
        (Invoke-AcceptanceAdb shell getprop ro.build.version.sdk) -ne '36' -or
        (Invoke-AcceptanceAdb shell am get-current-user) -ne '0') { throw 'Niezweryfikowane środowisko 5576.' }
    $counts = @(Invoke-AcceptanceAdb shell "dumpsys account | grep -E '^[[:space:]]*Accounts:[[:space:]]*[0-9]+[[:space:]]*$'")
    if ($counts.Count -ne 1 -or $counts[0].Trim() -notmatch '^Accounts:\s*0$' -or
        (Invoke-AcceptanceAdb shell "pm list users | grep -c 'UserInfo{'") -ne '1') { throw 'Wymagany jeden profil bez kont.' }
    $enabled = Invoke-AcceptanceAdb shell settings get secure enabled_accessibility_services
    if ($enabled -cne 'pl.accessos.qa/pl.accessos.NavService' -or
        (!$AfterRun -and (Invoke-AcceptanceAdb shell settings get secure accessibility_enabled) -ne '1')) {
        throw 'Wymagana wyłącznie wcześniej włączona testowa NavService.'
    }
    if ($atlas -or $external109) {
        if ((Invoke-AcceptanceAdb shell settings get global airplane_mode_on) -ne '1' -or
            (Invoke-AcceptanceAdb shell settings get global wifi_on) -ne '0') { throw 'Wymagany tryb samolotowy bez Wi-Fi.' }
        $pkg,$hash = if ($atlas) { 'pl.test.atlas','e67c77bbe44ca6f3fd25f9f930db726740e7adbf5e02998bec016fe8956d4748' }
                     else { $external109 }
        $paths = @(Invoke-AcceptanceAdb shell pm path $pkg)
        if ($paths.Count -ne 1 -or $paths[0] -cnotmatch '^package:(/data/app/[A-Za-z0-9_~=/.-]+/base\.apk)$') {
            throw 'Brak zatwierdzonej wersji aplikacji offline.'
        }
        $checksums = @(Invoke-AcceptanceAdb shell sha256sum $Matches[1])
        if ($checksums.Count -ne 1 -or $checksums[0] -cnotmatch "^$hash\s") {
            throw 'Niezgodna suma APK aplikacji offline.'
        }
    }
    if ($listTrial) {
        $paths = @(Invoke-AcceptanceAdb shell pm path com.sidhant.periodictable)
        if ($paths.Count -ne 1 -or $paths[0] -cnotmatch '^package:(/data/app/[A-Za-z0-9_~=/.-]+/base\.apk)$') {
            throw 'Brak zatwierdzonej wersji aplikacji publicznej.'
        }
        $digest = @(Invoke-AcceptanceAdb shell sha256sum $Matches[1])
        if ($digest.Count -ne 1 -or $digest[0] -cnotmatch '^a65b7137b808255782d379bfd23e6d186c52294c1d57fc840718145324baee46\s') {
            throw 'Niezgodna suma APK dla próby publicznej.'
        }
    }
}

function Invoke-AcceptanceTransfer([string]$Command, [byte[]]$Bytes) {
    $p = [Diagnostics.Process]::new()
    $start = $p.StartInfo
    $start.FileName = $adb104
    $start.UseShellExecute = $false
    $start.CreateNoWindow = $true
    $start.RedirectStandardInput = $true
    $start.RedirectStandardOutput = $true
    $start.RedirectStandardError = $true
    # adb shell has a text transport. Retrieve binary audio via exec-out.
    $arguments = if ($null -eq $Bytes) { @('-s',$serial104,'exec-out',$Command) }
                 else { @('-s',$serial104,'shell','-T',$Command) }
    foreach ($arg in $arguments) { $start.ArgumentList.Add($arg) }
    $stream = [IO.MemoryStream]::new()
    try {
        if (!$p.Start()) { throw 'Brak połączenia z AVD.' }
        $stdout = $p.StandardOutput.BaseStream.CopyToAsync($stream)
        $stderr = $p.StandardError.ReadToEndAsync()
        if ($Bytes) { $p.StandardInput.BaseStream.Write($Bytes,0,$Bytes.Length) }
        $p.StandardInput.Close()
        if (!$p.WaitForExit(12000)) { $p.Kill(); throw 'Timeout przesyłania. Nie powtarzaj próby.' }
        $stdout.GetAwaiter().GetResult() | Out-Null
        if ($p.ExitCode -ne 0 -or $stderr.GetAwaiter().GetResult()) { throw 'Niepotwierdzony transfer pliku QA.' }
        return ,$stream.ToArray()
    } finally { $stream.Dispose(); $p.Dispose() }
}

Assert-AcceptanceDevice
if ($requested) {
    $common = (git rev-parse --path-format=absolute --git-common-dir)
    if ($LASTEXITCODE) { throw 'Nie ustalono katalogu lokalnego.' }
    $local = [IO.Path]::GetFullPath((Join-Path (Split-Path $common -Parent) '.local')) + '\'
    if (!$source.StartsWith($local,[StringComparison]::OrdinalIgnoreCase) -or
        !$destination.StartsWith($local,[StringComparison]::OrdinalIgnoreCase) -or
        !(Test-Path -LiteralPath (Split-Path $destination -Parent) -PathType Container) -or
        (Test-Path -LiteralPath $destination) -or $destination -notmatch '\.json$' -or $source -notmatch '\.txt$') {
        throw 'Wskaż lokalne wejście TXT i nowy wynik JSON poza Git.'
    }
    $bytes = [IO.File]::ReadAllBytes($source)
    $text = $encoding104.GetString($bytes)
    if ($bytes.Length -gt 2000 -or $text.Length -gt 500 -or !$text.Trim() -or
        $text -match '[\p{Cc}\p{Cf}@]') { throw 'Wymagane pojedyncze fikcyjne polecenie bez końcowego przejścia do nowego wiersza.' }
    $pinCheck=if($TrialProfile -eq 'Owner105'){'test ! -e files/one.pin'}else{'test -s files/one.pin'}
    Invoke-AcceptanceAdb shell "run-as $package104 sh -c '$pinCheck && test ! -e files/acceptance104.txt && test ! -e files/acceptance104.json && test ! -e files/acceptance104.pcm'" | Out-Null
    $null = Invoke-AcceptanceTransfer "run-as $package104 sh -c 'umask 077; set -C; cat > files/acceptance104.txt'" $bytes
    $digest = [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($bytes))
    if ((Invoke-AcceptanceAdb shell run-as $package104 sha256sum files/acceptance104.txt) -notmatch "^$digest\s") {
        throw 'Weryfikacja wejścia nie powiodła się.'
    }
    $action = if ($Intervene) { 'intervene' } else { 'read' }
} else { $action = $Mode.ToLowerInvariant() }
if ($AllowTab109) { $action = 'tab' }
if ($AllowPage111) { $action = 'page' }
if ($listTrial -or $atlas -or $external109) { $action = $TrialProfile.ToLowerInvariant() + '_' + $action }

$run = @(Invoke-AcceptanceAdb shell am instrument -w -e acceptance104 $action 'pl.accessos.qa.test/pl.accessos.PilotChecks')
if ($external109) {
    $run | Where-Object { $_ -cmatch '^INSTRUMENTATION_RESULT: (?:stage104|result104|grant109|reads109|tabs109|moves109|actions109|dispatch109|window109|after109|event109|implicitDenied109|browse(?:Page|Field|Auto|Ask|Deny|Scroll|Moves)106|browse106_(?:NAVIGATION|POPUP|CHOICE|CELL|ROW|PAGER)|(?:pageOffer|pageProof|pageEvents|direction|pageScroll|nativeScroll|pageNodes|scrollNodes|emptyPopup|pagerRoots)111)=[A-Za-z0-9_]+$' }
    $read = !$AllowPage111 -and $run -ccontains 'INSTRUMENTATION_RESULT: result104=READ_CONFIRMED' -and
        !($run -cmatch '^INSTRUMENTATION_RESULT: dispatch109=')
    $tab = $AllowTab109 -and $run -ccontains 'INSTRUMENTATION_RESULT: result104=TAB_CONFIRMED' -and
        $run -ccontains 'INSTRUMENTATION_RESULT: dispatch109=ACCEPTED' -and
        $run -ccontains 'INSTRUMENTATION_RESULT: event109=true' -and
        ($run -cmatch '^INSTRUMENTATION_RESULT: after109=[1-9][0-9]*$')
    $page = $AllowPage111 -and $run -ccontains 'INSTRUMENTATION_RESULT: result104=PAGE_CONFIRMED' -and
        $run -ccontains 'INSTRUMENTATION_RESULT: dispatch109=ACCEPTED' -and
        $run -ccontains 'INSTRUMENTATION_RESULT: pageProof111=VERIFIED' -and
        $run -ccontains 'INSTRUMENTATION_RESULT: browseMoves106=1' -and
        @($run -cmatch '^INSTRUMENTATION_RESULT: direction111=(?:left|right)$').Count -eq 1 -and
        ($run -cmatch '^INSTRUMENTATION_RESULT: after109=[1-9][0-9]*$')
    if ($run -cnotcontains 'INSTRUMENTATION_CODE: -1' -or
        @($run -cmatch '^INSTRUMENTATION_RESULT: result104=').Count -ne 1 -or
        !($run -cmatch '^INSTRUMENTATION_RESULT: reads109=[1-9][0-9]*$') -or
        $run -cnotcontains 'INSTRUMENTATION_RESULT: grant109=REMOVED' -or !($read -or $tab -or $page)) {
        throw 'Niepotwierdzony odczyt, wynik ruchu lub wycofanie zgody. Nie ponawiaj próby.'
    }
    return
}
if ($atlas) {
    $run | Where-Object { $_ -cmatch '^INSTRUMENTATION_RESULT: (?:stage104|result104|grant107|capture107|ocr107Ms)=[A-Za-z0-9_]+$' }
    if ($run -cnotcontains 'INSTRUMENTATION_CODE: -1' -or
        $run -cnotcontains 'INSTRUMENTATION_RESULT: grant107=REMOVED' -or
        $run -cnotcontains 'INSTRUMENTATION_RESULT: result104=ATLAS_CONFIRMED') {
        throw 'Nie potwierdzono odczytu Atlasu lub usunięcia zgody. Sprawdź stan AVD, nie ponawiaj automatycznie.'
    }
    return
}
$run | Where-Object { $_ -cmatch '^INSTRUMENTATION_RESULT: (?:\w+104|devRevoked|ownerRevoked|revokedDenied)=[A-Za-z0-9_-]+$' }
if ($run -notcontains 'INSTRUMENTATION_CODE: -1') {
    throw 'Próba nieukończona. Sprawdź etap i stan sesji przed dalszymi działaniami.'
}
if (!$requested) { return }
$revoked=if($TrialProfile -eq 'Owner105'){'ownerRevoked'}else{'devRevoked'}
if ($run -notcontains "INSTRUMENTATION_RESULT: $revoked=204" -or
    $run -notcontains 'INSTRUMENTATION_RESULT: revokedDenied=401') {
    throw 'Brak potwierdzenia odwołania profilu. Nie powtarzaj próby.'
}
if ($run -contains 'INSTRUMENTATION_RESULT: result104=NO_NAVIGATION') { return }
# After am instrument exits, Android can stop the only bound service and reset the global bit.
# Recheck the sole component and isolated account state before pulling the sanitised report.
Assert-AcceptanceDevice -AfterRun
$payload = Invoke-AcceptanceTransfer "run-as $package104 cat files/acceptance104.json" $null
if (!$payload -or $payload.Length -gt 32768) { throw 'Błędny rozmiar wyniku.' }
try { $data = $encoding104.GetString($payload) | ConvertFrom-Json -AsHashtable } catch { throw 'Błędny format wyniku.' }
if ($data.status -cnotmatch '^[A-Z_]{1,32}$' -or $run -notcontains ('INSTRUMENTATION_RESULT: result104=' + $data.status)) {
    throw 'Niezgodny wynik kontroli.'
}
if (($listTrial -and $data.profile -ne $TrialProfile) -or (!$listTrial -and $data.ContainsKey('profile'))) {
    throw 'Niezgodny profil wyniku.'
}
$stream = [IO.File]::Open($destination,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None)
try { $stream.Write($payload,0,$payload.Length); $stream.Flush($true) } finally { $stream.Dispose() }
if ((Get-FileHash -LiteralPath $destination -Algorithm SHA256).Hash -cne [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($payload))) {
    throw 'Niepewne utrwalenie wyniku.'
}
if ($data.pcmRate) {
    $pcm = Invoke-AcceptanceTransfer "run-as $package104 cat files/acceptance104.pcm" $null
    if (!$pcm -or $pcm.Length -gt 3000000 -or $pcm.Length%2) { throw 'Błędny rozmiar PCM.' }
    if ($listTrial -and (!$data.samplesPerClip -or
        ($data.samplesPerClip | Where-Object { $_ -le 0 } | Measure-Object).Count -ne 0 -or
        2 * ($data.samplesPerClip | Measure-Object -Sum).Sum -ne $pcm.Length)) {
        throw 'Długość PCM nie odpowiada potwierdzonym fragmentom.'
    }
    $clip = [IO.Path]::ChangeExtension($destination, '.pcm')
    $stream = [IO.File]::Open($clip,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None)
    try { $stream.Write($pcm,0,$pcm.Length); $stream.Flush($true) } finally { $stream.Dispose() }
    $sum=(Get-FileHash -LiteralPath $clip -Algorithm SHA256).Hash
    if ((Invoke-AcceptanceAdb shell run-as $package104 sha256sum files/acceptance104.pcm) -notmatch "^$sum\s") {
        throw 'Niezgodny sygnał audio.'
    }
    Invoke-AcceptanceAdb shell run-as $package104 rm files/acceptance104.pcm | Out-Null
}
Invoke-AcceptanceAdb shell run-as $package104 rm files/acceptance104.json | Out-Null
