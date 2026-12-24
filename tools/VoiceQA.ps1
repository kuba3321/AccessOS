param([switch]$Interactive, [switch]$Offline, [switch]$Full, [switch]$QwenOnly, [switch]$Device,
    [switch]$Daily, [switch]$ApprovedQwenDailyOnce, [string]$RepeatOffline, [switch]$CheckSizes, [switch]$Journey,
    [ValidateSet('1','2','3','4','5')][string]$Challenge, [switch]$ScreenChecks)
. "$PSScriptRoot\Environment.ps1"
# Start the emulator and helpers in a clean environment. A cloud run takes
# masked input or a DPAPI-protected value after consent. Never put keys in command lines.
foreach ($key in [Environment]::GetEnvironmentVariables().Keys) {
    if ($key -match '^(OPENAI_|GOOGLE_|GEMINI_|DASHSCOPE_|QWEN_|ACCESSOS_|NODE_OPTIONS$|NODE_DEBUG|NODE_EXTRA_CA_CERTS$|NODE_USE_ENV_PROXY|SSLKEYLOGFILE$|NODE_TLS_REJECT_UNAUTHORIZED$|PYTHONPATH$|PYTHONHOME$)') {
        [Environment]::SetEnvironmentVariable($key, $null, 'Process')
    }
}
$live = $false
$dailyId = ''
$dailyPlanSha256 = ''
$saved = $false
if ($ScreenChecks -and (!$Offline -or $Daily -or $Interactive -or $ApprovedQwenDailyOnce)) { throw 'ScreenChecks wymaga -Offline.' }
if ($Interactive -and $Offline) { throw 'Wybierz jeden tryb.' }
if ($Challenge -and (!$Daily -or $RepeatOffline -or $CheckSizes -or $Journey)) { throw 'Wybierz jeden zestaw pytań.' }
if ($Journey -and (!$Daily -or $RepeatOffline -or $CheckSizes)) { throw 'Wybierz jeden zestaw pytań.' }
if ($CheckSizes -and (!$Daily -or $RepeatOffline)) { throw 'Wybierz jeden zestaw pytań.' }
if ($RepeatOffline -and (!$Offline -or !$Daily -or $RepeatOffline -cnotmatch '^\d{8}-\d{6}-[a-f0-9]{8}$')) { throw 'Powtórka wymaga symulatora.' }
if ($ApprovedQwenDailyOnce -and (!$Daily -or $Interactive -or $Offline)) { throw 'Wybierz jedną zatwierdzoną próbę.' }
if ($Daily) {
    $Device = $true
    if (!$Offline -and !$Interactive -and !$ApprovedQwenDailyOnce) { return }
    if (!$Offline) {
        . "$PSScriptRoot\QwenCredential.ps1"
        $saved = Test-AccessOSQwenCredential
        if ($ApprovedQwenDailyOnce -and !$saved) { throw 'Brak lokalnego klucza QwenCloud. Użyj Zapisz-Klucz-Qwen.cmd.' }
    }
    $scope = if ($Offline) { 'offline' } else { 'online' }
    $argsPlan = @($scope)
    if ($RepeatOffline) { $argsPlan += $RepeatOffline }
    if ($CheckSizes) { $argsPlan += 'size-check' }
    if ($Journey) { $argsPlan += 'journey' }
    if ($Challenge) { $argsPlan += "challenge-$Challenge" }
    $dailyId = & "$root\.local\qa\Scripts\python.exe" -I -B -X utf8 "$PSScriptRoot\DailyPlan.py" @argsPlan
    if ($LASTEXITCODE -or $dailyId -isnot [string] -or $dailyId -cnotmatch '^\d{8}-\d{6}-[a-f0-9]{8}$') { throw 'Nie udało się przygotować pytań.' }
    # Hash exactly the bytes used for the preview. Do not reopen the file to display it.
    $dailyPlanPath = "$root\.local\daily\$dailyId\plan.json"
    $previewBytes = [IO.File]::ReadAllBytes($dailyPlanPath)
    $previewStream = [IO.MemoryStream]::new($previewBytes, $false)
    try { $dailyPlanSha256 = (Get-FileHash -InputStream $previewStream -Algorithm SHA256).Hash }
    finally { $previewStream.Dispose() }
    $plan = [Text.UTF8Encoding]::new($false, $true).GetString($previewBytes).TrimStart([char]0xFEFF) | ConvertFrom-Json
    if ($plan.mode -cne $scope -or $plan.turns.Count -notin 3..5) { throw 'Nieprawidłowy plan pytań.' }
    if ($Challenge) {
        if ($plan.scenes.Count -ne 1 -or $plan.turns.Count -notin 4..5) { throw 'Nieprawidłowy scenariusz.' }
        Write-Host "Stały scenariusz $Challenge. Jedna rozmowa."
    }
    Write-Host "Sesja $dailyId. Komputer przeczyta poniższe pytania."
    foreach ($turn in $plan.turns) { Write-Host " - $($turn.q)" }
    if ($saved) { Write-Host 'Ta próba użyje klucza chronionego przez system Windows.' }
}
Write-Host 'AccessOS 0.4.0 | Test na odrębnym emulatorze Androida 36'
if ($Device) { $QwenOnly = $true }
Write-Host 'Bez mikrofonu PC, danych taty i połączenia z telefonem.'
if ($Interactive) {
    $choice = if ($QwenOnly) { 'QWEN' } else { Read-Host 'Wybierz QWEN (jeden klucz), API (Qwen i GPT) lub OFFLINE (symulacja)' }
    if ($choice -in @('API','QWEN')) {
        $QwenOnly = $choice -eq 'QWEN'
        $phrases = Get-Content "$PSScriptRoot\voice-samples.json" -Raw -Encoding UTF8 | ConvertFrom-Json
        $question = if ($QwenOnly) { $phrases.'v-input5' } else { $phrases.'v-input4' }
        if ($Daily) {
            Write-Host 'Nagranie, pomiary i wybrane fakty z AVD zostaną na tym komputerze.'
        } elseif ($Device) {
            Write-Host 'Sześć pytań przeczyta komputer. Rozmowa z mikrofonu PC jest wyłączona.'
            foreach ($number in 6..11) {
                $field = "v-input$number"
                Write-Host "$($number-5). $($phrases.$field)"
            }
        } else {
            Write-Host "1. $question"
            Write-Host "2. $($phrases.'v-input2')"
        }
        Write-Host 'QwenCloud (Singapur) otrzyma dźwięk emulatora, styl, instrukcje i wyniki narzędzi.'
        Write-Host 'Możliwe odczyty z emulatora to bateria, pamięć, zegar oraz model i wersja Androida.'
        if ($Device) {
            Write-Host 'Dodatkowo stan zasilania, sieci, Wi-Fi, Bluetooth, poziomy i wyjścia dźwięku, RAM i funkcje systemu.'
            Write-Host 'Uprawnienia AccessOS i widoczność Gmaila, Map, Chrome, YouTube i Sklepu Play. Bez kont, nazw sieci lub akcesoriów.'
            Write-Host 'Możliwy jest też odczyt panelu demonstracyjnego i fikcyjnej korespondencji. Bez prywatnych wiadomości i obrazów ekranu.'
        }
        Write-Host 'Miejsce obliczeń zależy od konfiguracji. Zakres Global dopuszcza Chiny kontynentalne. Retencję sprawdź dla swojego konta.'
        Write-Host 'https://docs.qwencloud.com/developer-guides/getting-started/singapore-regional-access-information'
        Write-Host 'https://docs.qwencloud.com/developer-guides/security-compliance/data-security'
        if ($QwenOnly) {
            $approval = 'TEST QWEN'
            Write-Host 'Tylko Qwen Realtime. OpenAI wyłączone. Brak gwarancji regionu UE.'
            Write-Host 'Jedna sesja do 180 s. Próg lokalny 0,05 USD, rzeczywisty koszt może być wyższy.'
            if ($Daily) {
                $approval = 'TEST PYTANIA'
                Write-Host "Wyniki .local\daily\$dailyId. Enter anuluje."
            } elseif ($Device) {
                $approval = 'TEST URZADZENIE'
                Write-Host 'Nowe nagranie, kopia do odsłuchu i raport zastąpią pliki .local\device-live*.'
            } else {
                Write-Host 'Nagranie odpowiedzi zostanie na komputerze w .local\qwen-live.wav.'
            }
        } else {
            $approval = 'TEST QWEN SOL'
            Write-Host 'OpenAI otrzyma opis zadania jako tekst. Wynik otrzyma Qwen. API globalne, store=false. Logi ochronne zwykle do 30 dni z wyjątkami.'
            Write-Host 'https://developers.openai.com/api/docs/guides/your-data'
            Write-Host 'Bez gwarancji regionu UE. Nagranie odpowiedzi testowych zostanie w .local\voice-live.wav na tym komputerze.'
            Write-Host 'Jedna sesja do 180 s. Progi lokalne 0,05 USD Qwen i 0,05 USD OpenAI. Rachunek może przekroczyć progi.'
        }
        Write-Host 'Qwen rozlicza odpowiedzi po ich wygenerowaniu. Anulowanie nie cofa naliczonej opłaty. Sprawdź limity u dostawców.'
        if ((Read-Host "Aby zaakceptować zakres danych, warunki i możliwe opłaty, wpisz $approval") -cne $approval) {
            Write-Host 'Anulowano bez wysłania danych.'
            return
        }
        $live = $true
    } elseif ($choice -cne 'OFFLINE') { return }
} elseif ($ApprovedQwenDailyOnce) {
    Write-Host 'Jedna zatwierdzona sesja syntetyczna QwenCloud (Singapur), 180 s. Próg 0,05 USD po wygenerowaniu odpowiedzi.'
    $live = $true
} elseif (!$Offline) { return }

$python = "$root\.local\qa\Scripts\python.exe"
foreach ($path in $python, $apk, "$root\.local\emulator_controller_pb2.py", "$root\.local\flash-qa-avd\AccessOS_Flash_QA.ini") {
    if (!(Test-Path -LiteralPath $path -PathType Leaf)) { throw "Brak składnika środowiska QA. $path" }
}
if ([int](& node.exe -p 'parseInt(process.versions.node)') -lt 24) { throw 'Wymagany Node.js 24.' }
$serial = 'emulator-5578'
$avd = 'AccessOS_Flash_QA'
if ((adb.exe devices) -match "^$serial\s" -or (Get-NetTCPConnection -LocalPort 5578,5579,8560 -State Listen -ErrorAction SilentlyContinue)) {
    throw 'Port QA jest już zajęty. Nie zmieniono działających urządzeń.'
}

$instance = $null
$started = $false
$dailyPlanLock = $null
try {
    # Hold a read-only share through synthesis, Android QA and report generation.
    if ($Daily) {
        $dailyPlanLock = [IO.File]::OpenRead($dailyPlanPath)
        if ((Get-FileHash -InputStream $dailyPlanLock -Algorithm SHA256).Hash -cne $dailyPlanSha256) {
            throw 'Plan pytań zmienił się po wyświetleniu. Przerwano próbę.'
        }
    }
    & "$PSScriptRoot\VoiceSamples.ps1" -DailyId $dailyId -PlanSha256 $dailyPlanSha256
    # VoiceSamples loads Environment.ps1, which sets the default AVD directory.
    $env:ANDROID_AVD_HOME = "$root\.local\flash-qa-avd"
    Write-Host 'Uruchamiam testowy emulator z wyłączonym mikrofonem PC.'
    $flags = "-avd $avd -port 5578 -memory 3072 -gpu auto -timezone Europe/Warsaw -no-snapshot -no-boot-anim -no-metrics -grpc 8560 -grpc-use-token -no-window"
    $instance = Start-Process -FilePath "$env:ANDROID_HOME\emulator\emulator.exe" -WindowStyle Hidden -ArgumentList $flags -PassThru -RedirectStandardOutput "$root\.local\voice-avd.log" -RedirectStandardError "$root\.local\voice-avd.err"
    $deadline = (Get-Date).AddSeconds(150)
    $boot = $false
    do {
        Start-Sleep -Seconds 2
        if ((Get-Date) -gt $deadline) { throw 'Przekroczono czas startu AVD.' }
        if ((adb.exe devices) -match "^$serial\s+device") {
            if (@(adb.exe -s $serial emu avd name)[0].Trim() -ne $avd) { throw 'Nieprawidłowy AVD.' }
            $started = $true
            $boot = (adb.exe -s $serial shell getprop sys.boot_completed) -eq '1'
        }
    } until ($boot)
    adb.exe -s $serial shell cmd connectivity airplane-mode enable
    adb.exe -s $serial shell svc wifi disable
    adb.exe -s $serial shell input keyevent 82
    & $python -I -B -X utf8 -c "import sys; sys.path.insert(0,'tools'); import GeminiCheck; GeminiCheck.verify()"
    if ($LASTEXITCODE) { throw 'Nie potwierdzono izolacji AVD.' }
    adb.exe -s $serial install -r $apk
    if ($LASTEXITCODE) { throw 'Błąd instalacji APK.' }
    if (!((adb.exe -s $serial shell dumpsys package pl.accessos) -match 'versionName=0\.4\.0\s*$')) {
        throw 'Nieprawidłowa wersja APK.'
    }
    if ($ScreenChecks) {
        adb.exe -s $serial install -r "$root\app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk"
        if ($LASTEXITCODE) { throw 'Test APK' }
        & $python -I -B -u -X utf8 tools/ScreenQA.py
        if ($LASTEXITCODE) { throw 'Screen QA' }
        return
    }
    $start = New-Object System.Diagnostics.ProcessStartInfo
    $start.FileName = $python
    $start.WorkingDirectory = $root
    $start.Arguments = '-I -B -u -X utf8 tools/VoiceCheck.py'
    $start.UseShellExecute = $false
    $process = $null
    try {
        if ($live) {
            $keys = @('DASHSCOPE_API_KEY')
            if ($Device) {
                $start.Arguments += ' --device-live'
                $start.EnvironmentVariables['ACCESSOS_CONFIRM'] = 'QWEN_SG_DEVICE_SYNTHETIC_ONCE'
            } elseif ($QwenOnly) {
                $start.Arguments += ' --qwen-live'
                $start.EnvironmentVariables['ACCESSOS_CONFIRM'] = 'QWEN_SG_SYNTHETIC_ONCE'
            } else {
                $start.Arguments += ' --live'
                $start.EnvironmentVariables['ACCESSOS_CONFIRM'] = 'QWEN_SG_SOL_SYNTHETIC_ONCE'
                $keys += 'OPENAI_API_KEY'
            }
            foreach ($name in $keys) {
                $label = if ($name -eq 'DASHSCOPE_API_KEY') { 'QwenCloud, Singapur' } else { 'OpenAI, GPT-6.2 Sol' }
                $secret = if ($Daily -and $saved -and $name -ceq 'DASHSCOPE_API_KEY') { Get-AccessOSQwenCredential }
                          else { Read-Host "Klucz $label (ukryty, Enter anuluje)" -AsSecureString }
                try {
                    if (!$secret -or $secret.Length -eq 0) { Write-Host 'Anulowano przed połączeniem.'; return }
                    $start.EnvironmentVariables[$name] = [System.Net.NetworkCredential]::new('', $secret).Password
                } finally { if ($secret) { $secret.Dispose() } }
            }
        } elseif ($Device) { $start.Arguments += ' --device' }
        elseif ($QwenOnly) { $start.Arguments += ' --qwen' }
        elseif (!$Full) { $start.Arguments += ' --quick' }
        if ($Daily) { $start.EnvironmentVariables['ACCESSOS_DAILY_ID'] = $dailyId }
        $process = [System.Diagnostics.Process]::Start($start)
    } finally {
        $start.EnvironmentVariables.Remove('DASHSCOPE_API_KEY')
        $start.EnvironmentVariables.Remove('OPENAI_API_KEY')
    }
    try {
        $process.WaitForExit()
        if ($process.ExitCode) { throw 'Próba nieukończona. Bez automatycznego ponowienia.' }
    } finally { $process.Dispose() }
    if ($Daily) {
        Write-Host "Nagrania i raport w $root\.local\daily\$dailyId"
        if (!$live) { Write-Host 'Próba techniczna symulatora. Nie ocenia modelu.' }
    } elseif ($Device) {
        $name = if ($live) { 'device-live' } else { 'device-offline' }
        Write-Host "Nagranie $root\.local\$name.wav i pomiary $root\.local\$name.json"
        if ($live) {
            Write-Host 'Sprawdź wymowę, poprawność odpowiedzi i faktyczny rachunek QwenCloud.'
            if ((Read-Host 'Aby odsłuchać kopię ze skorygowanym poziomem dźwięku, wpisz TAK') -eq 'TAK') {
                $player = [System.Media.SoundPlayer]::new("$root\.local\$name-replay.wav")
                try { $player.PlaySync() } finally { $player.Dispose() }
            }
        } else {
            Write-Host 'Test lokalny zakończony. Odpowiedzi symulowane, bez połączenia z QwenCloud.'
        }
    } elseif ($live -and $QwenOnly) {
        Write-Host "Próba zakończona. Odpowiedzi są w $root\.local\qwen-live.wav"
        Write-Host 'Sprawdź wymowę, stan baterii i rachunek w QwenCloud.'
        if ((Read-Host 'Aby odsłuchać odpowiedzi, wpisz TAK') -eq 'TAK') {
            $player = [System.Media.SoundPlayer]::new("$root\.local\qwen-live.wav")
            try { $player.PlaySync() } finally { $player.Dispose() }
        }
    } elseif ($live) {
        Write-Host 'Sprawdź wymowę i zgodność odczytu w .local\voice-live.wav oraz faktyczny rachunek obu usług.'
    } elseif ($QwenOnly) {
        Write-Host 'Test lokalny zakończony. Nagranie symulacji w .local\qwen-demo.wav.'
    } else {
        Write-Host 'Test lokalny zakończony. Nagranie symulacji w .local\voice-demo.wav.'
    }
} finally {
    if ($dailyPlanLock) { $dailyPlanLock.Dispose() }
    if ($started -and (adb.exe devices) -match "^$serial\s+device" -and @(adb.exe -s $serial emu avd name)[0].Trim() -eq $avd) {
        adb.exe -s $serial emu kill
    }
    if ($instance) { $instance.Dispose() }
}
