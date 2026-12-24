[CmdletBinding()]
param(
    [ValidateSet('Check', 'Inspect')][string]$Mode = 'Check',
    [string]$RdbSerial
)

# Local readiness by default. No sign-in, pairing, reservations, package transfer or connection creation.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$local = Join-Path $root '.local'
if ((Split-Path (Split-Path $root -Parent) -Leaf) -eq '.local') { $local = Split-Path $root -Parent }
$adb = Join-Path $local 'sdk\platform-tools\adb.exe'
$rdb = Join-Path $local 'samsung-rdb\rdb.exe'
if (-not (Test-Path -LiteralPath $adb -PathType Leaf)) { throw 'Brak lokalnego adb.exe z Android SDK.' }

if ($Mode -eq 'Check') {
    if ($RdbSerial) { throw 'Tryb Check działa lokalnie i nie przyjmuje danych urządzenia.' }
    $version = @(& $adb version)
    if ($LASTEXITCODE -ne 0) { throw 'Nie udało się sprawdzić wersji ADB.' }
    $present = Test-Path -LiteralPath $rdb -PathType Leaf
    $digest = $null
    if ($present) { $digest = (Get-FileHash -LiteralPath $rdb -Algorithm SHA256).Hash }
    [pscustomobject]@{
        Adb = $version[0]
        SamsungRdbPresent = $present
        SamsungRdbSha256 = $digest
        Source = 'https://developer.samsung.com/remote-test-lab'
        DeviceQueried = $false
    }
    return
}

# The desktop client is already connected by the operator to an authorized lab session.
# Use the exact local endpoint provided by RDB. Never discover/choose a USB device.
if ($RdbSerial -cnotmatch '\A(?:localhost|127\.0\.0\.1):([1-9][0-9]{3,4})\z') {
    throw 'Podaj dokładny lokalny adres z klienta RDB dla bieżącej rezerwacji.'
}
$port = [int]$Matches[1]
if ($port -lt 1024 -or $port -gt 65535 -or $port -eq 5037 -or
    ($port -ge 5554 -and $port -le 5683) -or ($port -in 8556, 8560, 8562)) {
    throw 'Nieprawidłowy port RDB lub port narzędzi lokalnych.'
}
$env:ANDROID_USER_HOME = Join-Path $local 'android'
function Read-RtlProperty([string]$Property) {
    $value = @(& $adb -s $RdbSerial shell getprop $Property)
    if ($LASTEXITCODE -ne 0 -or $value.Count -gt 1) { throw 'Nie udało się potwierdzić właściwości telefonu.' }
    return ($value -join '').Trim()
}
$state = & $adb -s $RdbSerial get-state
if ($LASTEXITCODE -ne 0 -or $state -cne 'device') { throw 'Brak gotowego połączenia ADB po stronie RDB.' }
if ((Read-RtlProperty 'ro.product.manufacturer') -ne 'samsung' -or
    (Read-RtlProperty 'ro.kernel.qemu') -eq '1') { throw 'Cel nie jest telefonem Samsung.' }
$model = Read-RtlProperty 'ro.product.model'
if ($model -cnotmatch '^SM-S948B(/DS)?$') { throw 'Oczekiwano europejskiej wersji Galaxy S26 Ultra.' }
[pscustomobject]@{
    Device = 'Galaxy S26 Ultra'
    Model = $model
    Android = Read-RtlProperty 'ro.build.version.release'
    Api = Read-RtlProperty 'ro.build.version.sdk'
    OneUiProperty = Read-RtlProperty 'ro.build.version.oneui'
    DeviceQueried = $true
}
