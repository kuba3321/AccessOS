param([string]$MilaOrigin = '', [switch]$VoicePreviews)
# Run locally as the owner. Never copy the signing material to QA or version control.
. "$PSScriptRoot\Environment.ps1"
if ($VoicePreviews) {
    & python "$root\tools\Voices045.py" install
    if ($LASTEXITCODE) { throw 'Preview verification failed' }
}
$folder = Join-Path $root ".local\private43"
$vault = Join-Path $folder "signing.dpapi"
$store = Join-Path $folder "pilot.p12"
if ($MilaOrigin -and $MilaOrigin -cnotmatch '^https://[a-z0-9][a-z0-9-]{0,62}(\.[a-z0-9][a-z0-9-]{0,62}){0,3}\.run\.app\z') { throw 'Invalid service origin' }
if (!(Test-Path $folder)) { New-Item -ItemType Directory $folder | Out-Null }
if (!(Test-Path $vault)) {
    if (Test-Path $store) { throw 'Restore the matching Windows-protected signing password.' }
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force | ConvertFrom-SecureString | Set-Content -LiteralPath $vault
}
$secret = ConvertTo-SecureString (Get-Content -LiteralPath $vault -Raw).Trim()
try {
    $env:MILA_SIGN_PASSWORD = [Net.NetworkCredential]::new("",$secret).Password
    if (!(Test-Path $store)) {
        & keytool.exe -genkeypair -storetype PKCS12 -keystore $store -alias pilot -storepass:env MILA_SIGN_PASSWORD -keyalg RSA -keysize 3072 -dname "CN=AccessOS Private Pilot" -validity 10000
        if ($LASTEXITCODE) { throw 'Signing setup failed' }
    }
    & .\gradlew.bat --offline --no-daemon --no-configuration-cache --max-workers=3 "-PmilaOrigin=$MilaOrigin" "-PvoicePreviews=$($VoicePreviews.IsPresent.ToString().ToLowerInvariant())" :app:assemblePilot :fixture:assemblePilot
    if ($LASTEXITCODE) { throw 'Build failed' }
} finally {
    Remove-Item Env:MILA_SIGN_PASSWORD -ErrorAction SilentlyContinue
    $secret.Dispose()
}
$pilot = "$root\app\build\outputs\apk\pilot\app-pilot.apk"
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" verify --verbose $pilot
if ($LASTEXITCODE) { throw 'Signature check failed' }
if ($VoicePreviews) {
    & python "$root\tools\Voices045.py" verify $pilot
    if ($LASTEXITCODE) { throw 'Unexpected previews in pilot' }
}
Get-FileHash $pilot
