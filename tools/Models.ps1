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
    if ($Folder -and -not (Test-Path ".local\models\$Folder")) {
        $target = ".local\models\$Folder"
        New-Item "$target.partial" -ItemType Directory -Force | Out-Null
        tar.exe -xf $package -C "$target.partial" --strip-components 1
        if ($LASTEXITCODE -ne 0) { throw "Blad rozpakowania: $Name" }
        Rename-Item -LiteralPath "$target.partial" -NewName $Folder
    }
}
Get-SpeechPackage 'https://alphacephei.com/vosk/models/vosk-model-small-pl-0.22.zip' 'vosk.zip' 'c4cd16498ea544f446f9e9a55cbd602b71cfe5a2b6f2b0834d81e1b6fce15f0d' 'listen'
Get-SpeechPackage 'https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-pl_PL-gosia-medium-int8.tar.bz2' 'gosia.tar.bz2' '72acac4c4b031725c41a61b3af0314a3d30e1ec2cd83ee410ea5f9e6d2d9d4fb' 'voice'
Get-SpeechPackage 'https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.29/sherpa-onnx-1.12.29.aar' 'sherpa.aar' '2beeb891a6f07043a7993d9957fdd4d6a67ec9b8ccdb573cb9fe57c4834f3376' ''
