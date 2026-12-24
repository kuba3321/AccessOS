param([switch]$QA, [switch]$Probe, [switch]$DeviceProbe, [switch]$DeviceFresh)
. "$PSScriptRoot\Environment.ps1"
$env:GEMINI_API_KEY = $null
$env:GOOGLE_API_KEY = $null
$env:OPENAI_API_KEY = $null
$env:DASHSCOPE_API_KEY = $null
$env:QWEN_API_KEY = $null
$env:ACCESSOS_CONFIRM = $null

# Offline only. Never download a model, connect to a running service or choose another AVD.
$exe = (Get-Command ollama.exe -ErrorAction Stop).Source
$node = (Get-Command node.exe -ErrorAction Stop).Source
if ([int](& $node -p 'parseInt(process.versions.node)') -lt 24) { throw 'Wymagany Node.js 24.' }
if (Get-NetTCPConnection -LocalPort 18766,18765 -State Listen -ErrorAction SilentlyContinue) {
    throw 'Port AccessOS AI jest zajety. Zakoncz wczesniejsza sesje i uruchom ponownie.'
}
$env:OLLAMA_HOST = '127.0.0.1:18766'
$env:OLLAMA_NO_CLOUD = '1'
$env:OLLAMA_NUM_PARALLEL = '1'
$env:OLLAMA_KEEP_ALIVE = '5m'
$env:OLLAMA_DEBUG_LOG_REQUESTS = 'false'
$env:OLLAMA_DEBUG = 'false'
$helper = Start-Process -FilePath $exe -WindowStyle Hidden -ArgumentList 'serve' -PassThru
try {
    $deadline = (Get-Date).AddSeconds(30)
    do {
        if ($helper.HasExited -or (Get-Date) -ge $deadline) { throw 'Brak lokalnego procesu Ollama.' }
        Start-Sleep -Milliseconds 300
        $ready = Get-NetTCPConnection -LocalAddress 127.0.0.1 -LocalPort 18766 -State Listen -OwningProcess $helper.Id -ErrorAction SilentlyContinue
    } until ($ready)
    if (!$Probe -and !$DeviceProbe -and !$DeviceFresh) {
        & "$PSScriptRoot\Start.ps1" -QA:$QA -InstallOnly
        Write-Host 'Ladowanie modelu na PC. Poczekaj na sygnal gotowosci AccessOS.'
    }
    if ($DeviceFresh) {
        & $node benchmark/device-fresh.mjs
    } elseif ($DeviceProbe) {
        & $node benchmark/device-probe.mjs
    } elseif ($Probe) {
        & $node benchmark/phone-probe.mjs
    } elseif ($QA) {
        & "$root\.local\qa\Scripts\python.exe" -X utf8 -u tools/AiCheck.py
    } else {
        Write-Host 'Rozmowa testowa z Qwen na tym PC. Pozostaw okno otwarte. Enter konczy sesje.'
        & $node bridge/start.mjs local
    }
    if ($LASTEXITCODE) { throw 'Sprawdz AccessOS_API36, model qwen3-vl:8b i porty.' }
} finally {
    # Windows PowerShell Process.Kill() leaves the GPU runner alive. Close our own tree only.
    if (!$helper.HasExited) {
        & "$env:SystemRoot\System32\taskkill.exe" /PID $helper.Id /T /F | Out-Null
        if (!$helper.WaitForExit(5000)) { Write-Warning 'Nie potwierdzono zakonczenia Ollama.' }
    }
    $helper.Dispose()
}
