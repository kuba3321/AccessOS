param([switch]$CheckOnly, [switch]$Development)
# Local device pairing code ONLY. Never access a provider secret or use the clipboard.
$ErrorActionPreference = 'Stop'
$path = Join-Path $env:LOCALAPPDATA 'AccessOS\mila045.dpapi'
function Read-MilaPairingCode {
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
$inviteBody = '{}'
if ($Development) {
    $form.Text = 'AccessOS • Test sterowania na godzinę'
    $info.Text = "Tylko urządzenie testowe bez kont i prywatnych danych." + [Environment]::NewLine + "Kod na 5 minut. Zastępuje poprzedni kod. Dostęp testowy na godzinę." + [Environment]::NewLine + "Nie przesyłaj kodu nikomu. Esc zamyka okno."
    $inviteBody = '{"development":true}'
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
            $pin = Invoke-RestMethod -Uri 'https://accessos.invalid/v1/invite' -Method Post -Body $inviteBody -ContentType 'application/json' -MaximumRedirection 0 -TimeoutSec 12 -Headers @{Authorization=('Bearer ' + (Read-MilaPairingCode))}
            if ($pin.pin -cnotmatch '^[0-9]{8}$') { throw 'Błąd połączenia' }
            $field.Text = $pin.pin
            $timer.Start()
        } catch {
            $button.Checked = $false
            $info.Text = 'Sprawdź połączenie z internetem i konto Windows.'
        }
    }
})
$form.Add_Deactivate({$button.Checked = $false})
try {[void]$form.ShowDialog()} finally {$field.Clear(); $timer.Dispose(); $form.Dispose()}
