param([switch]$Interactive)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$node = (Get-Command node.exe -ErrorAction Stop).Source
$start = New-Object System.Diagnostics.ProcessStartInfo
$start.FileName = $node
$start.WorkingDirectory = $root
$start.UseShellExecute = $false
$start.RedirectStandardOutput = $true
$start.StandardOutputEncoding = [System.Text.Encoding]::UTF8
$start.CreateNoWindow = $true
foreach ($name in @($start.EnvironmentVariables.Keys)) {
    if ($name -match '^(OPENAI_|GOOGLE_|GEMINI_|DASHSCOPE_|QWEN_|ACCESSOS_|NODE_OPTIONS$|NODE_DEBUG|NODE_EXTRA_CA_CERTS$|SSLKEYLOGFILE$|NODE_TLS_REJECT_UNAUTHORIZED$)') {
        $start.EnvironmentVariables.Remove($name)
    }
}
$start.Arguments = 'benchmark/flash-compare.mjs plan'
$plan = [System.Diagnostics.Process]::Start($start)
try {
    $metadata = $plan.StandardOutput.ReadToEnd() | ConvertFrom-Json
    $plan.WaitForExit()
    if ($plan.ExitCode -ne 0 -or $metadata.requests -ne 0 -or $metadata.cases -ne 10) { throw 'Nieprawidłowy zestaw prób.' }
} finally { $plan.Dispose() }
Write-Host 'AccessOS | Google Gemini 3.8 Flash | 10 prób | tryb planowania, bez połączenia'
Write-Host "SHA-256 $($metadata.sha256)"
if (!$Interactive) { return }

Write-Host 'Tylko test deweloperski. Google otrzyma 10 fikcyjnych pytań, kontekst, instrukcje i fikcyjne odczyty.'
Write-Host 'Bez mikrofonu, emulatora, plików prywatnych i danych taty. Globalna usługa, brak gwarancji regionu UE.'
Write-Host 'Google opisuje 55 dni retencji na potrzeby wykrywania naruszeń. Sprawdź warunki konta i projektu.'
Write-Host 'https://aistudio.google.com/docs/terms   https://aistudio.google.com/docs/usage-policies'
Write-Host 'Projekt z rozliczeniami może naliczyć opłatę. Lokalny budżet 0,20 USD na przebieg nie gwarantuje granicy rachunku.'
Write-Host 'Jeśli chcesz użyć tylko darmowego limitu, sprawdź w Google, że projekt nie ma włączonych opłat.'
Write-Host 'Wyniki będą widoczne w tym oknie. Aby zrezygnować, naciśnij Enter.'
if ((Read-Host 'Aby zatwierdzić tę próbę i jej warunki, wpisz TEST GEMINI') -cne 'TEST GEMINI') {
    Write-Host 'Anulowano. Nie wysłano pytań.'
    return
}

$items = Get-Content -LiteralPath "$root\benchmark\flash-cases.json" -Raw -Encoding utf8 | ConvertFrom-Json
$start.Arguments = 'benchmark/flash-compare.mjs gemini'
$start.EnvironmentVariables['ACCESSOS_CONFIRM'] = 'GEMINI_FIXTURES_ONLY'
$start.EnvironmentVariables['ACCESSOS_BUDGET_MICRO_USD'] = '200000'
$secret = Read-Host 'Wprowadź lokalnie klucz Gemini API. Puste pole anuluje próbę' -AsSecureString
if (!$secret -or $secret.Length -eq 0) { Write-Host 'Anulowano. Nie wysłano pytań.'; return }
try {
    $start.EnvironmentVariables['GEMINI_API_KEY'] = [System.Net.NetworkCredential]::new('', $secret).Password
    $process = [System.Diagnostics.Process]::Start($start)
} finally {
    $start.EnvironmentVariables.Remove('GEMINI_API_KEY')
    $secret.Dispose()
}
try {
    $used = 0
    $completed = 0
    while ($null -ne ($line = $process.StandardOutput.ReadLine())) {
        $row = $line | ConvertFrom-Json
        if (!$row.number) { continue }
        if ($row.stopped) {
            Write-Host "Przerwano na pytaniu $($row.number). Powód $($row.stopped). Bez ponowień."
            break
        }
        $used += $row.microUsd
        $completed++
        Write-Host ""
        Write-Host "$($row.number). $($items[$row.number - 1].q)"
        Write-Host ($row.text -replace '[\x00-\x1f\x7f-\x9f\u202a-\u202e\u2066-\u2069]', ' ')
        Write-Host "Odczyty [$($row.actual -join ', ')]   zgodność narzędzi $($row.exactTools)   kontrola źródeł $($row.evidence)   $($row.elapsedMs) ms"
    }
    $process.WaitForExit()
    Write-Host "Ukończono $completed/10. Szacunek cennikowy ukończonych odpowiedzi $($used / 1000000.0) USD."
    if ($process.ExitCode -ne 0) { Write-Host 'Sprawdź rozliczenie w Google przed następną próbą.' }
} finally { $process.Dispose() }
