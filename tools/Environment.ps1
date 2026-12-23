$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
Set-Location -LiteralPath $root
if (Test-Path '.local\jdk\bin\java.exe') { $env:JAVA_HOME = "$root\.local\jdk" }
if (Test-Path '.local\sdk\platform-tools\adb.exe') { $env:ANDROID_HOME = "$root\.local\sdk" }
$env:ANDROID_USER_HOME = "$root\.local\android"
$env:ANDROID_AVD_HOME = "$env:ANDROID_USER_HOME\avd"
$env:GRADLE_USER_HOME = "$root\.local\gradle"
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\cmdline-tools\latest\bin;$env:ANDROID_HOME\platform-tools;$env:ANDROID_HOME\emulator;$env:Path"
$avd = 'AccessOS_API36'
$serial = 'emulator-5574'
$apk = "$root\app\build\outputs\apk\debug\app-debug.apk"
