$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\..\..\tools\Environment.ps1"
$dir = Join-Path $root '.local\probe-020'
New-Item $dir -ItemType Directory -Force | Out-Null
$classes = Join-Path $root 'app\build\intermediates\built_in_kotlinc\debug\compileDebugKotlin\classes'
$stdlib = Get-ChildItem "$env:GRADLE_USER_HOME\caches\modules-2\files-2.1\org.jetbrains.kotlin\kotlin-stdlib\2.2.10" -Filter 'kotlin-stdlib-2.2.10.jar' -Recurse | Select-Object -First 1
if (!$stdlib -or !(Test-Path "$classes\pl\accessos\OfflineDemo.class")) {throw 'Build 0.2.0 first'}
Add-Type -AssemblyName System.Speech
$voice = New-Object System.Speech.Synthesis.SpeechSynthesizer
try {
    $voice.SelectVoice('Microsoft Paulina Desktop')
    $format = [System.Speech.AudioFormat.SpeechAudioFormatInfo]::new(16000, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
    $n = 0
    foreach ($row in Import-Csv "$PSScriptRoot\pairs.tsv" -Delimiter ([char]9) -Encoding UTF8) {
        foreach ($text in $row.known,$row.variant) {
            $voice.SetOutputToWaveFile("$dir\$n.wav", $format)
            $voice.Speak($text)
            $voice.SetOutputToNull()
            $n++
        }
    }
} finally { $voice.Dispose() }
& "$root\.local\qa\Scripts\python.exe" "$PSScriptRoot\probe.py" "$classes;$($stdlib.FullName)"
if ($LASTEXITCODE) {throw 'Probe failed.'}
& java.exe '-Dfile.encoding=UTF-8' -cp "$classes;$($stdlib.FullName)" "$PSScriptRoot\RepeatProbe.java"
if ($LASTEXITCODE) {throw 'Repeat probe failed.'}
