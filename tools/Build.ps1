. "$PSScriptRoot\Environment.ps1"
& "$PSScriptRoot\Models.ps1"
& .\gradlew.bat testDebugUnitTest lintDebug assembleDebug
if ($LASTEXITCODE -ne 0) { throw 'Gradle: blad kompilacji lub testow.' }
Write-Host "APK: $apk"
