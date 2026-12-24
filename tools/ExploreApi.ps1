[CmdletBinding()]
param([Parameter(Mandatory)][switch]$ConfirmSingapore5580)
if (!$ConfirmSingapore5580) {throw 'Approval required'}
. "$PSScriptRoot\Environment.ps1"
. "$PSScriptRoot\QwenCredential.ps1"
foreach($name in [Environment]::GetEnvironmentVariables().Keys) {
    if($name -match '^(OPENAI_|GOOGLE_|GEMINI_|DASHSCOPE_|QWEN_|ACCESSOS_|NODE_|SSLKEYLOGFILE|PYTHONPATH|PYTHONHOME)') {
        [Environment]::SetEnvironmentVariable($name,$null,'Process')
    }
}
& "$PSScriptRoot\PixelPlay.ps1" -Mode Check | Out-Null
if (Get-NetTCPConnection -LocalPort 18763 -State Listen -ErrorAction SilentlyContinue) {throw 'Port busy'}
$env:ACCESSOS_QA_FFMPEG = & "$root\.local\qa\Scripts\python.exe" -I -B -c "import imageio_ffmpeg as v;print(v.get_ffmpeg_exe())"
if (Test-Path .local\d4\end) {Remove-Item -LiteralPath .local\d4\end}
$proc = New-Object System.Diagnostics.ProcessStartInfo
$proc.FileName = (Get-Command node.exe).Source
$proc.Arguments = 'bridge/live.mjs explore-api'
$proc.UseShellExecute = $false
$proc.CreateNoWindow = $true
$proc.RedirectStandardOutput = $true
$proc.WorkingDirectory = $root
$proc.EnvironmentVariables['ACCESSOS_CONFIRM'] = 'EXPLORE_QA_5580_SG'
$key=Get-AccessOSQwenCredential
try {
    $proc.EnvironmentVariables['DASHSCOPE_API_KEY'] = [Net.NetworkCredential]::new('', $key).Password
    $child = [Diagnostics.Process]::Start($proc)
} finally {
    $proc.EnvironmentVariables.Remove('DASHSCOPE_API_KEY')
    $key.Dispose()
}
while ($null -ne ($line=$child.StandardOutput.ReadLine())) { [Console]::WriteLine($line) }
$child.WaitForExit()
exit $child.ExitCode
