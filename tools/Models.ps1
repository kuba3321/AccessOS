$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Split-Path $PSScriptRoot -Parent)
New-Item .local\downloads -ItemType Directory -Force | Out-Null
function Get-SpeechPackage([string]$Url, [string]$Name, [string]$Sha, [string]$Folder) {
    $package = ".local\downloads\$Name"
    if (-not (Test-Path -LiteralPath $package)) {
        curl.exe --retry 3 -fSL $Url -o "$package.part"
        if ($LASTEXITCODE -ne 0) { throw "Blad pobierania: $Name" }
        Move-Item -LiteralPath "$package.part" -Destination $package
    }
    if ((Get-FileHash -LiteralPath $package -Algorithm SHA256).Hash -ne $Sha) {
        throw "Bledna suma SHA-256: $Name"
    }
    # Keep the 0.1.0 voice outside Android assets when upgrading the local cache.
    if ($Folder -eq 'voice' -and (Test-Path -LiteralPath '.local\models\voice\pl_PL-gosia-medium.onnx')) {
        $local = (Resolve-Path -LiteralPath '.local').Path
        $old = (Resolve-Path -LiteralPath '.local\models\voice').Path
        $backup = Join-Path $local 'voice-0.1.0'
        if ($old -ne (Join-Path $local 'models\voice') -or (Test-Path -LiteralPath $backup)) {
            throw 'Sprawdz .local\models\voice i kopie glosu 0.1.0.'
        }
        Move-Item -LiteralPath $old -Destination $backup
    }
    if ($Folder -and -not (Test-Path ".local\models\$Folder")) {
        $target = ".local\models\$Folder"
        New-Item "$target.partial" -ItemType Directory -Force | Out-Null
        tar.exe -xf $package -C "$target.partial" --strip-components 1
        if ($LASTEXITCODE -ne 0) { throw "Blad rozpakowania: $Name" }
        Rename-Item -LiteralPath "$target.partial" -NewName $Folder
    }
}
Get-SpeechPackage 'https://alphacephei.com/vosk/models/vosk-model-small-pl-0.22.zip' 'vosk.zip' 'c4cd16498ea544f446f9e9a55cbd602b71cfe5a2b6f2b0834d81e1b6fce15f0d' 'listen'
Get-SpeechPackage 'https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-pl_PL-justyna_wg_glos-medium-int8.tar.bz2' 'justyna_wg_glos.tar.bz2' '9051a597ff6b475ecec976ffcddcc411a06b96994f2c92cf74ff96499916dbc4' 'voice'
Get-SpeechPackage 'https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.29/sherpa-onnx-1.12.29.aar' 'sherpa.aar' '2beeb891a6f07043a7993d9957fdd4d6a67ec9b8ccdb573cb9fe57c4834f3376' ''
