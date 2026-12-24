param([string]$DailyId, [string]$PlanSha256)
. "$PSScriptRoot\Environment.ps1"
if ($DailyId -or $PlanSha256) {
    if ($DailyId -cnotmatch '^\d{8}-\d{6}-[a-f0-9]{8}$' -or $PlanSha256 -notmatch '^[a-f0-9]{64}$') {
        throw 'Nieprawidłowy identyfikator lub brak skrótu planu pytań.'
    }
    $folder = "$root\.local\daily\$DailyId"
    $bytes = [IO.File]::ReadAllBytes("$folder\plan.json")
    $stream = [IO.MemoryStream]::new($bytes, $false)
    try {
        if ((Get-FileHash -InputStream $stream -Algorithm SHA256).Hash -ne $PlanSha256) {
            throw 'Plan pytań zmienił się przed syntezą. Przerwano próbę.'
        }
    } finally { $stream.Dispose() }
    # Synthesize from the verified snapshot, never from a second read of plan.json.
    $plan = [Text.UTF8Encoding]::new($false, $true).GetString($bytes).TrimStart([char]0xFEFF) | ConvertFrom-Json
}
Add-Type -AssemblyName System.Speech
$voice = New-Object System.Speech.Synthesis.SpeechSynthesizer
try {
    $voice.SelectVoice('Microsoft Paulina Desktop')
    if ($DailyId) {
        $format = [System.Speech.AudioFormat.SpeechAudioFormatInfo]::new(16000, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
        $index = 0
        foreach ($turn in $plan.turns) {
            $index++
            $voice.SetOutputToWaveFile("$folder\input$index.wav", $format)
            $voice.Speak($turn.q)
            $voice.SetOutputToNull()
        }
    }
    $phrases = Get-Content "$PSScriptRoot\voice-samples.json" -Raw -Encoding UTF8 | ConvertFrom-Json
    foreach ($pair in $phrases.PSObject.Properties) {
        $rate = if ($pair.Name.StartsWith('v-input')) { 16000 } else { 24000 }
        $format = [System.Speech.AudioFormat.SpeechAudioFormatInfo]::new($rate, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
        $voice.SetOutputToWaveFile("$root\.local\$($pair.Name).wav", $format)
        $voice.Speak($pair.Value)
        $voice.SetOutputToNull()
    }
} finally { $voice.Dispose() }
