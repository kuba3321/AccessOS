. "$PSScriptRoot\..\..\tools\Environment.ps1"
$classes = Join-Path $root 'app\build\intermediates\built_in_kotlinc\debug\compileDebugKotlin\classes'
$stdlib = Get-ChildItem "$env:GRADLE_USER_HOME\caches\modules-2\files-2.1\org.jetbrains.kotlin\kotlin-stdlib\2.2.10" -Filter 'kotlin-stdlib-2.2.10.jar' -Recurse | Select-Object -First 1
if (!$stdlib -or !(Test-Path "$classes\pl\accessos\LocalPlanner.class")) { throw 'Build the pilot with Gradle first.' }
foreach ($probe in 'baseline\RepeatProbe','pilot\Pairs','pilot\Extra') {
    & java.exe '-Dfile.encoding=UTF-8' -cp "$classes;$($stdlib.FullName)" "benchmark\$probe.java"
    if ($LASTEXITCODE) {throw "Probe failed: $probe"}
}
