[CmdletBinding()]
param([ValidateSet('local','route-delay','mock','delay','invalid','stop','gmail','walk','explore')][string]$Mode = 'local')
. "$PSScriptRoot\Environment.ps1"
$dir = Join-Path $root '.local\d4'
New-Item -ItemType Directory -Force -Path $dir | Out-Null
if ($Mode -eq 'stop') { 'stop' | Set-Content -LiteralPath "$dir\end"; return }
if ($Mode -in 'gmail','walk') { & "$PSScriptRoot\GmailPixel.ps1" -Mode Check | Out-Host }
else { & "$PSScriptRoot\PixelPlay.ps1" -Mode Check | Out-Host }
. "$PSScriptRoot\Environment.ps1"
if (Get-NetTCPConnection -LocalPort 18763,18766 -State Listen -ErrorAction SilentlyContinue) {
    throw 'Port AccessOS zajety. Zakoncz poprzednia sesje.'
}
if (Test-Path -LiteralPath "$dir\end") { Remove-Item -LiteralPath "$dir\end" }
$env:OLLAMA_HOST = '127.0.0.1:18766'
$env:OLLAMA_NO_CLOUD = '1'
$env:OLLAMA_NUM_PARALLEL = '1'
$env:OLLAMA_DEBUG_LOG_REQUESTS = 'false'
$env:OLLAMA_DEBUG = 'false'
$helper = $null
try {
    if ($Mode -in 'local','gmail','walk','explore') {
        $exe = (Get-Command ollama.exe -ErrorAction Stop).Source
        $helper = Start-Process -FilePath $exe -WindowStyle Hidden -ArgumentList 'serve' -PassThru
        $deadline = (Get-Date).AddSeconds(30)
        do {
            if ($helper.HasExited -or (Get-Date) -ge $deadline) { throw 'Brak lokalnego procesu Ollama.' }
            Start-Sleep -Milliseconds 300
            $ready = Get-NetTCPConnection -LocalAddress 127.0.0.1 -LocalPort 18766 -State Listen -OwningProcess $helper.Id -ErrorAction SilentlyContinue
        } until ($ready)
        if (!((& $exe list) -match '^qwen3-vl:8b\s')) { throw 'Brak lokalnego modelu. Nie pobieram.' }
        # Load the already installed model before advertising readiness or accepting transcripts.
        $warm = Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:18766/api/generate' -MaximumRedirection 0 -TimeoutSec 90 -ContentType 'application/json' -Body '{"model":"qwen3-vl:8b","prompt":"","stream":false,"keep_alive":"5m","options":{"num_ctx":6144}}'
        if (!$warm.done -or $warm.model -ne 'qwen3-vl:8b') { throw 'Model nie potwierdzil gotowosci.' }
    }
    if ($Mode -eq 'explore') {
        $env:ACCESSOS_QA_FFMPEG = & "$root\.local\qa\Scripts\python.exe" -I -B -c "import imageio_ffmpeg as v;print(v.get_ffmpeg_exe())"
    }
    & node.exe bridge/live.mjs $Mode
    if ($LASTEXITCODE) { throw 'Awaria mostu Live.' }
} finally {
    if ($helper -and !$helper.HasExited) {
        # Kill() on the parent alone can leave a GPU runner in memory on Windows.
        if ($ready) {
            try {
                $null = Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:18766/api/generate' -MaximumRedirection 0 -TimeoutSec 10 -ContentType 'application/json' -Body '{"model":"qwen3-vl:8b","stream":false,"keep_alive":0}'
                $until = (Get-Date).AddSeconds(4)
                while ((Get-Date) -lt $until -and (Get-CimInstance Win32_Process -Filter "ParentProcessId=$($helper.Id) AND Name='llama-server.exe'")) {
                    Start-Sleep -Milliseconds 250
                }
            } catch { Write-Warning 'Nie potwierdzono zwolnienia modelu.' }
        }
        if (!$helper.HasExited) {
            & "$env:SystemRoot\System32\taskkill.exe" /PID $helper.Id /T /F | Out-Null
            $null = $helper.WaitForExit(5000)
        }
    }
}
