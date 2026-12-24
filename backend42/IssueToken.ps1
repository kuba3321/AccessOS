param([switch]$SelfTest, [switch]$Approved)

$ErrorActionPreference = 'Stop'

function ConvertTo-AccessOSPairing([byte[]]$Bytes) {
    if ($Bytes.Length -ne 32) { throw 'Nieprawidłowa długość danych.' }
    $token = [Convert]::ToBase64String($Bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
    $encoded = [Text.Encoding]::ASCII.GetBytes($token)
    $sha = [Security.Cryptography.SHA256]::Create()
    try {
        $digest = [BitConverter]::ToString($sha.ComputeHash($encoded)).Replace('-','').ToLowerInvariant()
        return @{ Token = $token; Digest = $digest }
    } finally {
        [Array]::Clear($encoded,0,$encoded.Length)
        $sha.Dispose()
    }
}

if ($SelfTest) {
    # Fixed zero vector used exclusively by the loopback stub. No RNG, file, network or clipboard access.
    $qa = ConvertTo-AccessOSPairing ([byte[]]::new(32))
    if ($qa.Token -cne ('A' * 43) -or $qa.Digest -cne '0f007385b6f9d4b7eeb2748605afe1a984a0a3bfa3f014d09e2a784ce9e5cd1a') {
        throw 'Test kodowania nie powiódł się.'
    }
    'OK'
    return
}
if (-not $Approved) {
    'Po uzyskaniu zgody na wydanie tokenu uruchom skrypt z parametrem -Approved.'
    return
}

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[Windows.Forms.Application]::EnableVisualStyles()

$form = [Windows.Forms.Form]::new()
$form.Text = 'AccessOS – token jednego telefonu'
$form.Font = [Drawing.Font]::new('Segoe UI',11)
$form.AutoSize = $true
$form.AutoSizeMode = 'GrowAndShrink'
$form.StartPosition = 'CenterScreen'
$form.MaximizeBox = $false
$panel = [Windows.Forms.FlowLayoutPanel]::new()
$panel.AutoSize = $true
$panel.FlowDirection = 'TopDown'
$panel.WrapContents = $false
$panel.Padding = [Windows.Forms.Padding]::new(16)
$form.Controls.Add($panel)

function Add-AccessOSField([Windows.Forms.Control]$Field, [string]$Name) {
    $Field.TabIndex = $panel.Controls.Count
    $Field.AccessibleName = $Name.Replace('&','')
    if ($Field -is [Windows.Forms.TextBox]) {
        $Field.Width = 680
        $Field.ReadOnly = $true
        $Field.Enabled = $false
    } else {
        $Field.Text = $Name
        $Field.AutoSize = $true
    }
    $panel.Controls.Add($Field)
    return $Field
}

[void](Add-AccessOSField ([Windows.Forms.Label]::new()) 'Użyj słuchawek. Okno zamknie się 5 minut po wydaniu tokenu. Esc zamyka je od razu.')
$issue = Add-AccessOSField ([Windows.Forms.Button]::new()) '&Wydaj token dla telefonu'
$reveal = Add-AccessOSField ([Windows.Forms.CheckBox]::new()) '&Pokaż token. Czytnik ekranu może odczytać go na głos.'
$reveal.Enabled = $false
[void](Add-AccessOSField ([Windows.Forms.Label]::new()) 'Token wpisz wyłącznie w telefonie. Nie wysyłaj go w wiadomości.')
$secret = Add-AccessOSField ([Windows.Forms.TextBox]::new()) 'Token telefonu, 43 znaki'
$secret.UseSystemPasswordChar = $true
$secret.ShortcutsEnabled = $false
$secret.ContextMenuStrip = [Windows.Forms.ContextMenuStrip]::new()
[void](Add-AccessOSField ([Windows.Forms.Label]::new()) 'Do Secret Managera skopiuj tylko skrót DEVICE_TOKEN_SHA256.')
$hash = Add-AccessOSField ([Windows.Forms.TextBox]::new()) 'Skrót tokenu do konfiguracji serwera'
$close = Add-AccessOSField ([Windows.Forms.Button]::new()) '&Zamknij i wyczyść'
$close.DialogResult = 'Cancel'
$form.CancelButton = $close
$timer = [Windows.Forms.Timer]::new()
$timer.Interval = 300000
$timer.Add_Tick({ $form.Close() })
$reveal.Add_CheckedChanged({ $secret.UseSystemPasswordChar = -not $reveal.Checked })
$issue.Add_Click({
    $bytes = [byte[]]::new(32)
    try {
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        $pair = ConvertTo-AccessOSPairing $bytes
        $secret.Text = $pair.Token
        $hash.Text = $pair.Digest
        $secret.Enabled = $true
        $hash.Enabled = $true
        $reveal.Enabled = $true
        $issue.Enabled = $false
        $timer.Start()
        [void]$reveal.Focus()
    } catch {
        [void][Windows.Forms.MessageBox]::Show('Nie udało się wydać tokenu. Zamknij okno i spróbuj ponownie.')
        $form.Close()
    } finally {
        [Array]::Clear($bytes,0,$bytes.Length)
        $pair = $null
    }
})
try {
    [void]$form.ShowDialog()
} finally {
    $timer.Dispose()
    $secret.Clear()
    $hash.Clear()
    $form.Dispose()
}
