param([switch]$CheckOnly, [switch]$Development, [switch]$Reader, [switch]$ScopeOnly, [switch]$Pilot74Owner, [switch]$Pilot75Owner)
# Local device pairing code ONLY. Never access a provider secret or use the clipboard.
$ErrorActionPreference = 'Stop'
$pilotOwner = $Pilot74Owner -or $Pilot75Owner
if (($Pilot74Owner -and $Pilot75Owner) -or ($Reader -and $Development) -or ($pilotOwner -and ($Reader -or $Development))) { throw 'Wybierz jeden zakres zaproszenia.' }
$inviteBody = if ($pilotOwner) { '{"owner":true,"version":106}' } elseif ($Reader) { '{"reader":true}' } elseif ($Development) { '{"development":true}' } else { '{}' }
# Offline scope preview. Return before opening the credential store or any GUI.
if ($ScopeOnly) {
    $inviteBody
    return
}
$path = Join-Path $env:LOCALAPPDATA 'AccessOS\mila045.dpapi'
$base = if ($Pilot75Owner) { 'https://oai-stageclose---mila-example.invalid' } elseif ($Pilot74Owner) { 'https://oai-pilot74---mila-example.invalid' } else { 'https://accessos.invalid' }
if ($pilotOwner) {
    Add-Type -AssemblyName System.Security
    $common = git -C $PSScriptRoot rev-parse --path-format=absolute --git-common-dir
    if ($LASTEXITCODE -or !$common) { throw 'Brak lokalnego repozytorium.' }
    $path = Join-Path (Split-Path -Parent $common) '.local\openai101\trial.protected'
}
function Read-MilaPairingCode {
    if ($pilotOwner) {
        $raw = [Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($path), $null,
            [Security.Cryptography.DataProtectionScope]::CurrentUser)
        try {
            if ($raw.Length -ne 32) {throw 'Niepoprawny profil pilota.'}
            return [Convert]::ToBase64String($raw).TrimEnd('=').Replace('+','-').Replace('/','_')
        } finally { [Array]::Clear($raw,0,$raw.Length) }
    }
    $value = ConvertTo-SecureString (Get-Content -LiteralPath $path -Raw).Trim()
    try {
        $text = [Net.NetworkCredential]::new('', $value).Password
        if ($text -cnotmatch '^[A-Za-z0-9_-]{43}$') { throw 'Nieprawidłowy kod.' }
        return $text
    } finally { $value.Dispose() }
}
if ($CheckOnly) {
    $null = Read-MilaPairingCode
    'OK'
    return
}
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[Windows.Forms.Application]::EnableVisualStyles()
$form = [Windows.Forms.Form]::new()
$form.Text = 'AccessOS • Połącz Milę'
$form.Font = [Drawing.Font]::new('Segoe UI',12)
$form.AutoSize = $true
$form.AutoSizeMode = 'GrowAndShrink'
$form.StartPosition = 'CenterScreen'
$form.MaximizeBox = $false
$panel = [Windows.Forms.FlowLayoutPanel]::new()
$panel.AutoSize = $true
$panel.FlowDirection = 'TopDown'
$panel.Padding = [Windows.Forms.Padding]::new(16)
$panel.WrapContents = $false
$form.Controls.Add($panel)
$info = [Windows.Forms.Label]::new()
$info.AutoSize = $true
$info.Text = "Wpisz kod tylko w AccessOS na własnym telefonie. Nie przesyłaj go nikomu." + [Environment]::NewLine + "8 cyfr. Ważny 5 minut. Kolejny kod zastępuje poprzedni. Esc zamyka okno."
if ($pilotOwner) {
    $form.Text = if ($Pilot75Owner) { 'AccessOS • Pilot 75 OWNER' } else { 'AccessOS • Pilot 74 OWNER' }
    $info.Text = "Tylko test bez kont i prywatnych danych. Nowe parowanie właściciela zastąpi poprzednie." + [Environment]::NewLine +
        "Wybierz w aplikacji profil właściciela 106. Dostęp trwa do odłączenia. Obraz wybranych aplikacji lub zgodnych aplikacji z wyjątkami. Mikrofon za osobną zgodą." + [Environment]::NewLine +
        "Kod ważny 5 minut. Nie przesyłaj go nikomu. Esc zamyka okno."
} elseif ($Development) {
    $form.Text = 'AccessOS • Test sterowania na godzinę'
    $info.Text = "Tylko urządzenie testowe bez kont i prywatnych danych." + [Environment]::NewLine + "Kod na 5 minut. Zastępuje poprzedni kod. Dostęp testowy na godzinę." + [Environment]::NewLine + "Nie przesyłaj kodu nikomu. Esc zamyka okno."
} elseif ($Reader) {
    $form.Text = 'AccessOS • Odczyt po powrocie'
    $info.Text = "Tylko własny telefon. Parowanie zastąpi dotychczasowe połączenie telefonu." + [Environment]::NewLine +
        "Zezwoli na wybór aplikacji i odczyt po powrocie do czasu odłączenia lub zmiany parowania." + [Environment]::NewLine +
        "Wymaga zgód na telefonie. Nie zezwala na gesty ani wysyłanie obrazu." + [Environment]::NewLine +
        "Kod na 5 minut. Zastępuje poprzedni kod. Nie przesyłaj go nikomu. Esc zamyka okno."
}
$panel.Controls.Add($info)
$button = [Windows.Forms.CheckBox]::new()
$button.AutoSize = $true
$button.Text = '&Pokaż kod telefonu. Czytnik ekranu może go odczytać na głos.'
$panel.Controls.Add($button)
$field = [Windows.Forms.TextBox]::new()
$field.Width = 750
$field.Font = [Drawing.Font]::new('Consolas',18)
$field.ReadOnly = $true
$field.ShortcutsEnabled = $false
$field.ContextMenuStrip = [Windows.Forms.ContextMenuStrip]::new()
$field.AccessibleName = 'Kod telefonu'
$panel.Controls.Add($field)
$close = [Windows.Forms.Button]::new()
$close.Text = '&Zamknij'
$close.AutoSize = $true
$close.Add_Click({$form.Close()})
$panel.Controls.Add($close)
$form.CancelButton = $close
$timer = [Windows.Forms.Timer]::new()
$timer.Interval = 300000
$timer.Add_Tick({$button.Checked = $false})
$button.Add_CheckedChanged({
    $timer.Stop()
    $field.Clear()
    if ($button.Checked) {
        try {
            $pin = Invoke-RestMethod -Uri "$base/v1/invite" -Method Post -Body $inviteBody -ContentType 'application/json' -MaximumRedirection 0 -TimeoutSec 12 -Headers @{Authorization=('Bearer ' + (Read-MilaPairingCode))}
            if ($pin.pin -cnotmatch '^[0-9]{8}$') { throw 'Błąd połączenia' }
            $field.Text = $pin.pin
            $pin = $null
            $timer.Start()
        } catch {
            $button.Checked = $false
            $info.Text = if ($Reader) { 'Brak potwierdzenia zaproszenia do odczytu. Sprawdź obsługę wersji 96 i połączenie.' }
                else { 'Sprawdź połączenie z internetem i konto Windows.' }
        }
    }
})
$form.Add_Deactivate({$button.Checked = $false})
try {[void]$form.ShowDialog()} finally {$field.Clear(); $timer.Dispose(); $form.Dispose()}
