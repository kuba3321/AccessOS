param([ValidateSet("holdout","second")] [string]$Set = "holdout")
. "$PSScriptRoot\Environment.ps1"
$kotlin = Get-ChildItem "$env:GRADLE_USER_HOME\caches\modules-2\files-2.1\org.jetbrains.kotlin\kotlin-stdlib" -Filter 'kotlin-stdlib-2.2.10.jar' -Recurse | Select-Object -First 1
if (!$kotlin) { throw 'Missing Kotlin standard library' }
$classes = "$root\app\build\intermediates\built_in_kotlinc\debug\compileDebugKotlin\classes"
& java "-Dfile.encoding=UTF-8" -cp "$classes;$($kotlin.FullName)" benchmark/Diagnostic044.java "benchmark/diagnostics044-$Set.tsv"
if ($LASTEXITCODE) { throw 'Check diagnostic cases.' }
