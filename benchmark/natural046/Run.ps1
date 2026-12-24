# Only the fixed synthetic corpus. PowerShell 7. No transcripts from devices.
param([Parameter(Mandatory)][string]$OutDir,[switch]$Approved)
$ErrorActionPreference='Stop'
if(!$Approved -or (Test-Path $OutDir)){throw 'One new authorized run only'}
$base='https://accessos.invalid'
$device=ConvertTo-SecureString (Get-Content (Join-Path $env:LOCALAPPDATA 'AccessOS\mila045.dpapi') -Raw).Trim()
$headers=@{Authorization='Bearer '+[Net.NetworkCredential]::new('', $device).Password}
$device.Dispose()
$cases=Get-Content "$PSScriptRoot/questions.json" -Raw -Encoding utf8|ConvertFrom-Json
if($cases.Count -ne 10){throw 'cases'}
$null=New-Item $OutDir -ItemType Directory
$id=0
foreach($dialog in $cases){
 $history=@()
 foreach($item in $dialog){
  $id++
  $timer=[diagnostics.stopwatch]::StartNew()
  $params=@{text=$item.q;voices=@('local','elara','lira','hekate');history=$history}
  $body=[Text.Encoding]::UTF8.GetBytes(($params|ConvertTo-Json -Compress -Depth 6))
  $result=[ordered]@{id=$id;http=0;ms=0;answer='';kind='error'}
  try{
   $res=Invoke-WebRequest "$base/v2/turn" -Headers $headers -Method Post -Body $body -ContentType application/json -TimeoutSec 29 -SkipHttpErrorCheck -MaximumRedirection 0
   $result.http=[int]$res.StatusCode
   if($res.StatusCode -eq 200){
    $s=if($res.Content -is [string]){$res.Content}else{[Text.Encoding]::UTF8.GetString($res.Content)}
    $events=@($s.Trim() -split "\n"|ForEach-Object {$_|ConvertFrom-Json})
    if($events[-1].type -ne 'done'){throw 'truncated'}
    $kind=$events[0].type
    $answer=''
    if($kind -eq 'say'){$answer=($events|Where-Object type -eq 'say'|ForEach-Object text) -join ' '}
    if($kind -eq 'plan'){$kind+=':'+$events[0].steps; $answer='['+$kind+']'}
    if($kind -eq 'voice'){$kind+=':'+$events[0].id}
    if($answer){$history+=@{user=$item.q;answer=$answer}}
    $result.answer=$answer
    $result.kind=$kind
   }
  }catch{$result.kind='error'}
  $result.ms=$timer.ElapsedMilliseconds
  $result|ConvertTo-Json -Compress|Add-Content "$OutDir/results.jsonl" -Encoding utf8NoBOM
  if($result.http -in 401,403,429,503){break}
  Start-Sleep -Milliseconds ([Math]::Max(1,5250-$timer.ElapsedMilliseconds))
 }
 if($result.http -in 401,403,429,503){break}
}