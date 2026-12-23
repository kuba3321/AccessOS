. "$PSScriptRoot\Environment.ps1"
$python = "$root\.local\qa\Scripts\python.exe"
if (-not (Test-Path $python)) {
    python.exe -m venv .local\qa
    & $python -m pip install grpcio-tools==1.86.1
    if ($LASTEXITCODE -ne 0) { throw 'Brak grpcio-tools.' }
}
$proto = "$env:ANDROID_HOME\emulator\lib"
& $python -m grpc_tools.protoc "-I$proto" --python_out=.local --grpc_python_out=.local "$proto\emulator_controller.proto"
if ($LASTEXITCODE -ne 0) { throw 'Brak definicji protokolu emulatora.' }
Add-Type -AssemblyName System.Speech
$voice = New-Object System.Speech.Synthesis.SpeechSynthesizer
try {
    $voice.SelectVoice('Microsoft Paulina Desktop')
    $format = [System.Speech.AudioFormat.SpeechAudioFormatInfo]::new(16000, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
    $phrases = @{time="Kt$([char]0xF3)ra jest godzina?"; read="Przeczytaj d$([char]0x142)ugi tekst."}
    foreach ($pair in $phrases.GetEnumerator()) {
        $voice.SetOutputToWaveFile("$root\.local\$($pair.Key).wav", $format)
        $voice.Speak($pair.Value)
        $voice.SetOutputToNull()
    }
} finally { $voice.Dispose() }
& $python "$PSScriptRoot\AudioCheck.py"
if ($LASTEXITCODE -ne 0) { throw 'Test audio nie przeszedl.' }
