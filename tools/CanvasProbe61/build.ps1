param([string]$ProjectRoot = (Join-Path $PSScriptRoot '..\..'))
$ErrorActionPreference = 'Stop'
$ProjectRoot = (Resolve-Path -LiteralPath $ProjectRoot).Path
$java = Join-Path $ProjectRoot '.local\jdk\bin'
$sdk = Join-Path $ProjectRoot '.local\sdk'
$tools = Join-Path $sdk 'build-tools\36.0.0'
$android = Join-Path $sdk 'platforms\android-36\android.jar'
$out = Join-Path $ProjectRoot '.local\dev61'
$work = Join-Path $out ('atlas-' + [guid]::NewGuid().ToString('N'))
$apk = Join-Path $out 'Atlas.apk'
$key = Join-Path $work 'qa.p12'
if ($env:ATLAS_QA_TEMP) { throw 'ATLAS_QA_TEMP already in use.' }

function Invoke-AtlasTool {
    param([string]$Tool, [string[]]$Arguments)
    & $Tool @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Tool failed ($LASTEXITCODE) $Tool" }
}

$originalJavaHome = $env:JAVA_HOME
New-Item -ItemType Directory -Path $work -Force | Out-Null
Push-Location -LiteralPath $work
try {
    $env:JAVA_HOME = Split-Path -Parent $java
    New-Item -ItemType Directory -Path classes,tests | Out-Null
    Invoke-AtlasTool "$java\javac.exe" @('-encoding','UTF-8','--release','17','-cp',$android,
        '-d','classes',"$PSScriptRoot\Atlas.java","$PSScriptRoot\AtlasModel.java")
    Invoke-AtlasTool "$java\javac.exe" @('-encoding','UTF-8','--release','17','-cp','classes',
        '-d','tests',"$PSScriptRoot\AtlasTest.java")
    Invoke-AtlasTool "$java\java.exe" @('-cp','classes;tests','pl.test.atlas.AtlasTest')
    Invoke-AtlasTool "$java\jar.exe" @('--create','--file','atlas.jar','--no-manifest','-C','classes','pl')
    Invoke-AtlasTool "$tools\d8.bat" @('--min-api','34','--lib',$android,'--output','.','atlas.jar')
    Invoke-AtlasTool "$tools\aapt2.exe" @('link','-I',$android,'--manifest',
        "$PSScriptRoot\AndroidManifest.xml",'-o','atlas-base.apk')
    Invoke-AtlasTool "$tools\aapt.exe" @('add','atlas-base.apk','classes.dex')
    Invoke-AtlasTool "$tools\zipalign.exe" @('-f','4','atlas-base.apk','atlas-aligned.apk')
    # One short-lived local test key. No pilot signing material is accessed.
    $env:ATLAS_QA_TEMP = [guid]::NewGuid().ToString('N')
    Invoke-AtlasTool "$java\keytool.exe" @('-genkeypair','-alias','atlas','-dname','CN=Atlas test',
        '-keystore',$key,'-storetype','PKCS12','-storepass:env','ATLAS_QA_TEMP',
        '-keyalg','RSA','-keysize','2048','-validity','14','-noprompt')
    Invoke-AtlasTool "$tools\apksigner.bat" @('sign','--ks',$key,'--ks-pass','env:ATLAS_QA_TEMP',
        '--v4-signing-enabled','false','--out','signed.apk','atlas-aligned.apk')
    Invoke-AtlasTool "$tools\apksigner.bat" @('verify','signed.apk')
    $permissions = Invoke-AtlasTool "$tools\aapt2.exe" @('dump','permissions','signed.apk')
    if ($permissions -match 'uses-permission') { throw 'Unexpected permission.' }
    $info = Invoke-AtlasTool "$tools\aapt2.exe" @('dump','badging','signed.apk')
    if (!($info -match "package: name='pl.test.atlas'") -or
        !($info -match "launchable-activity: name='pl.test.atlas.Atlas'")) { throw 'Wrong package.' }
    Copy-Item -LiteralPath 'signed.apk' -Destination $apk
    Get-FileHash -LiteralPath $apk -Algorithm SHA256
} finally {
    $env:ATLAS_QA_TEMP = $null
    $env:JAVA_HOME = $originalJavaHome
    Pop-Location
    if (Test-Path -LiteralPath $key -PathType Leaf) { Remove-Item -LiteralPath $key -Force }
}
