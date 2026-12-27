$ErrorActionPreference = 'Stop'
$folder = Join-Path (Split-Path $PSScriptRoot -Parent) '.local\ocr101'
New-Item -Path (Join-Path $folder 'assets\ocr101') -ItemType Directory -Force | Out-Null

function Get-PolishOcrArtifact101([string]$Url,[string]$Name,[string]$Sha) {
    $target = Join-Path $folder $Name
    if (-not (Test-Path -LiteralPath $target)) {
        $staged = Join-Path $folder ([guid]::NewGuid().ToString() + '.partial')
        curl.exe --proto '=https' --proto-redir '=https' --max-filesize 16000000 --max-time 120 -fsSL $Url -o $staged
        if ($LASTEXITCODE -ne 0 -or (Get-FileHash -LiteralPath $staged -Algorithm SHA256).Hash -ne $Sha) {
            throw "Nie pobrano zweryfikowanego pliku OCR $Name"
        }
        Move-Item -LiteralPath $staged -Destination $target
    }
    if ((Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash -ne $Sha) { throw "Bledna suma OCR $Name" }
}

$android = 'https://raw.githubusercontent.com/adaptech-cz/Tesseract4Android/15c534717b1cb58261b58d4e4c1200c7f81f668c'
$cpp = "$android/tesseract4android/src/main/cpp"
$pol = 'https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/87416418657359cb625c412a48b6e1d6d41c29bd'
Get-PolishOcrArtifact101 'https://jitpack.io/cz/adaptech/tesseract4android/tesseract4android/4.9.0/tesseract4android-4.9.0.aar' 'tess.aar' 'bce5d6413a1a5ae3d7240033fbbc851ba3217d0a08d9769400e17a077f42cb2a'
Get-PolishOcrArtifact101 "$pol/pol.traineddata" 'assets\ocr101\pol.traineddata' 'c4476cdbc0e33d898d32345122b7be1cbf85ace15f920f06c7714756e1ef79b2'
Get-PolishOcrArtifact101 "$android/LICENSE" 'assets\ocr101\android.txt' 'c71d239df91726fc519c6eb72d318ec65820627232b2f796219e87dcf35d0ab4'
Get-PolishOcrArtifact101 "$pol/LICENSE" 'assets\ocr101\tessdata.txt' 'cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30'
Get-PolishOcrArtifact101 "$cpp/tesseract/src/LICENSE" 'assets\ocr101\tess.txt' 'cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30'
Get-PolishOcrArtifact101 "$cpp/leptonica/src/leptonica-license.txt" 'assets\ocr101\lept.txt' '87829abb5bbb00b55a107365da89e9a33f86c4250169e5a1e5588505be7d5806'
Get-PolishOcrArtifact101 "$cpp/libpng/src/LICENSE" 'assets\ocr101\png.txt' '16d9daaafbf63a31a5bdc91d4600972548fef5aaa1244202393288dbd079c49a'
Get-PolishOcrArtifact101 "$cpp/libjpeg/src/README" 'assets\ocr101\jpeg.txt' '7c25493a9f64fed34d01445467341bda77bc1cdbeccbe33558659ef173fb9ff2'
