# Windows PowerShell 5.1. Dot-sourcing defines functions only, even before a paid run is approved.
function New-AccessOSQwenAcl([bool]$Directory) {
    $sid = [Security.Principal.WindowsIdentity]::GetCurrent().User
    if ($Directory) {
        $acl = [Security.AccessControl.DirectorySecurity]::new()
        $inherit = [Security.AccessControl.InheritanceFlags]'ContainerInherit, ObjectInherit'
    } else {
        $acl = [Security.AccessControl.FileSecurity]::new()
        $inherit = [Security.AccessControl.InheritanceFlags]::None
    }
    $acl.SetOwner($sid)
    $acl.SetAccessRuleProtection($true, $false)
    $acl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new(
        $sid, 'FullControl', $inherit, 'None', 'Allow'))
    return $acl
}

# Never repair permissions or follow a junction/symlink left in the application's path.
function Test-AccessOSQwenItem([string]$Path, [bool]$Directory) {
    try { $attrs = [IO.File]::GetAttributes($Path) }
    catch [IO.FileNotFoundException] { return $false }
    catch [IO.DirectoryNotFoundException] { return $false }
    if (($attrs -band [IO.FileAttributes]::ReparsePoint) -or
        [bool]($attrs -band [IO.FileAttributes]::Directory) -ne $Directory) { throw 'Nieprawidłowa ścieżka.' }
    $acl = if ($Directory) { [IO.Directory]::GetAccessControl($Path) } else { [IO.File]::GetAccessControl($Path) }
    $sid = [Security.Principal.WindowsIdentity]::GetCurrent().User
    $rules = $acl.GetAccessRules($true, $true, [Security.Principal.SecurityIdentifier])
    if (!$acl.AreAccessRulesProtected -or $acl.GetOwner($sid.GetType()) -ne $sid -or
        $rules.Count -ne 1 -or $rules[0].IdentityReference -ne $sid -or
        $rules[0].AccessControlType -ne 'Allow' -or $rules[0].FileSystemRights -ne 'FullControl') {
        throw 'Nieprawidłowe uprawnienia.'
    }
    return $true
}

function Get-AccessOSQwenPath([switch]$Create) {
    $base = $env:LOCALAPPDATA
    if ($PSVersionTable.PSEdition -ne 'Desktop' -or $base -notmatch '^[A-Za-z]:\\[^:]+$') {
        throw 'Wymagany jest lokalny profil Windows.'
    }
    $dir = [IO.DirectoryInfo]::new($base)
    if ($dir.FullName -ne $base.TrimEnd('\') -or [IO.DriveInfo]::new($dir.Root.Name).DriveType -ne 'Fixed') {
        throw 'Nieprawidłowa ścieżka profilu.'
    }
    for ($part = $dir; $null -ne $part; $part = $part.Parent) {
        if (!$part.Exists -or ($part.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            throw 'Nieprawidłowa ścieżka profilu.'
        }
    }
    $project = [IO.DirectoryInfo]::new($PSScriptRoot).Parent.FullName + '\'
    $folder = $dir.FullName
    foreach ($name in 'AccessOS', 'QwenQA') {
        $folder = [IO.Path]::Combine($folder, $name)
        if (($folder + '\').StartsWith($project, [StringComparison]::OrdinalIgnoreCase)) {
            throw 'Zapis w projekcie jest zablokowany.'
        }
        if (!(Test-AccessOSQwenItem $folder $true)) {
            if (!$Create) { return $null }
            [void][IO.Directory]::CreateDirectory($folder, (New-AccessOSQwenAcl $true))
            if (!(Test-AccessOSQwenItem $folder $true)) { throw 'Brak katalogu.' }
        }
    }
    $path = [IO.Path]::Combine($folder, 'qwen.dpapi')
    if (!(Test-AccessOSQwenItem $path $false) -and !$Create) { return $null }
    return $path
}

function Test-AccessOSQwenCredential {
    $ErrorActionPreference = 'Stop'
    try { return $null -ne (Get-AccessOSQwenPath) } catch { return $false }
}

# Return only a SecureString. The caller must dispose it after starting the selected helper.
function Get-AccessOSQwenCredential {
    $ErrorActionPreference = 'Stop'
    $plain = $null
    $key = $null
    try {
        $path = Get-AccessOSQwenPath
        if (!$path) { throw 'Brak pliku.' }
        $reader = [IO.BinaryReader]::new([IO.File]::OpenRead($path))
        try {
            $size = $reader.BaseStream.Length
            if ($size -lt 1 -or $size -gt 4096) { throw 'Nieprawidłowy rozmiar.' }
            $blob = $reader.ReadBytes([int]$size)
        } finally { $reader.Dispose() }
        Add-Type -AssemblyName System.Security
        $plain = [Security.Cryptography.ProtectedData]::Unprotect(
            $blob, [Text.Encoding]::ASCII.GetBytes('AccessOS/QwenQA/v1'), [Security.Cryptography.DataProtectionScope]::CurrentUser)
        if ($plain.Length -lt 1 -or $plain.Length -gt 512) { throw 'Nieprawidłowy rozmiar.' }
        $key = [Security.SecureString]::new()
        foreach ($octet in $plain) {
            if ($octet -lt 33 -or $octet -gt 126) { throw 'Nieprawidłowy znak.' }
            $key.AppendChar([char]$octet)
        }
        $key.MakeReadOnly()
        return $key
    } catch {
        if ($null -ne $key) { $key.Dispose() }
        throw 'Nie można bezpiecznie odczytać lokalnego klucza QwenCloud.'
    } finally {
        if ($null -ne $plain) { [Array]::Clear($plain, 0, $plain.Length) }
    }
}

function Confirm-AccessOSQwenChange([string]$Operation, [string]$Word) {
    $reply = Read-Host "Aby $Operation lokalny klucz, wpisz $Word. Enter anuluje. Wpis jest ukryty" -AsSecureString
    $ptr = [IntPtr]::Zero
    try {
        if (!$reply -or $reply.Length -ne $Word.Length) { return $false }
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToGlobalAllocUnicode($reply)
        for ($i = 0; $i -lt $Word.Length; $i++) {
            if ([Runtime.InteropServices.Marshal]::ReadInt16($ptr, 2 * $i) -ne [int]$Word[$i]) { return $false }
        }
        return $true
    } finally {
        if ($ptr -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeGlobalAllocUnicode($ptr) }
        if ($null -ne $reply) { $reply.Dispose() }
    }
}

function Invoke-AccessOSQwenCredential([string]$Action) {
    $ErrorActionPreference = 'Stop'
    if ($Action -cnotin @('Save','Remove') -or $Host.Name -ne 'ConsoleHost' -or
        ![Environment]::UserInteractive -or [Console]::IsInputRedirected -or
        [Console]::IsOutputRedirected -or [Console]::IsErrorRedirected) {
        throw 'Wymagana jest interaktywna konsola Windows.'
    }
    Write-Host 'AccessOS | Klucz QwenCloud, Singapur. Ta operacja nie uruchamia płatnej próby.'
    $existing = Get-AccessOSQwenPath
    if ($Action -ceq 'Remove') {
        if (!$existing) { Write-Host 'Brak lokalnego klucza.'; return }
        if (!(Confirm-AccessOSQwenChange 'usunąć' 'KASUJ')) { Write-Host 'Anulowano.'; return }
        if ((Get-AccessOSQwenPath) -ne $existing) { throw 'Zmiana pliku.' }
        [IO.File]::Delete($existing)
        Write-Host 'Usunięto lokalną kopię. Aby unieważnić klucz, usuń go również w QwenCloud.'
        return
    }
    Write-Host 'Windows DPAPI chroni plik na tym koncie. Inne programy działające na tym koncie też mogą go odczytać.'
    Write-Host 'Użyj zaufanego komputera. Po wklejeniu wyczyść schowek i jego historię. Klucz nie jest sprawdzany online.'
    if ($existing -and !(Confirm-AccessOSQwenChange 'zastąpić' 'NADPISZ')) { Write-Host 'Anulowano.'; return }
    Add-Type -AssemblyName System.Security
    $key = Read-Host 'Klucz QwenCloud. Wpis jest ukryty. Enter anuluje' -AsSecureString
    $ptr = [IntPtr]::Zero
    $plain = $null
    try {
        if (!$key -or !$key.Length) { Write-Host 'Anulowano.'; return }
        if ($key.Length -gt 512) { throw 'Nieprawidłowy rozmiar.' }
        $plain = [byte[]]::new($key.Length)
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToGlobalAllocUnicode($key)
        for ($i = 0; $i -lt $key.Length; $i++) {
            $code = [Runtime.InteropServices.Marshal]::ReadInt16($ptr, 2 * $i)
            if ($code -lt 33 -or $code -gt 126) { throw 'Nieprawidłowy znak.' }
            $plain[$i] = [byte]$code
        }
        $blob = [Security.Cryptography.ProtectedData]::Protect(
            $plain, [Text.Encoding]::ASCII.GetBytes('AccessOS/QwenQA/v1'), [Security.Cryptography.DataProtectionScope]::CurrentUser)
    } finally {
        if ($null -ne $plain) { [Array]::Clear($plain, 0, $plain.Length) }
        if ($ptr -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeGlobalAllocUnicode($ptr) }
        if ($null -ne $key) { $key.Dispose() }
    }

    # Create an already protected, encrypted file. Never truncate the previous credential.
    $path = Get-AccessOSQwenPath -Create
    $temp = [IO.Path]::Combine([IO.Path]::GetDirectoryName($path), [IO.Path]::GetRandomFileName())
    $stream = [IO.FileStream]::new($temp, 'CreateNew', [Security.AccessControl.FileSystemRights]::FullControl,
        'None', 4096, 'WriteThrough', (New-AccessOSQwenAcl $false))
    try {
        try {
            $stream.Write($blob, 0, $blob.Length)
            $stream.Flush($true)
        } finally { $stream.Dispose() }
        if (!(Test-AccessOSQwenItem $temp $false) -or (Get-AccessOSQwenPath) -ne $existing) {
            throw 'Zmiana pliku.'
        }
        if ($existing) {
            [IO.File]::Replace($temp, $path, [Management.Automation.Language.NullString]::Value)
        } else {
            [IO.File]::Move($temp, $path)
        }
        $temp = $null
        Write-Host 'Zapisano lokalny klucz QwenCloud. Samo zapisanie nie uruchamia płatnych testów.'
    } finally {
        if ($temp -and (Test-AccessOSQwenItem $temp $false)) { [IO.File]::Delete($temp) }
    }
}

if ($MyInvocation.InvocationName -ne '.') {
    try {
        if ($args.Count -ne 1) { throw 'Wybierz zapis albo usunięcie.' }
        Invoke-AccessOSQwenCredential $args[0]
    } catch {
        Write-Host 'Nie udało się wykonać operacji. Użyj własnego okna Windows PowerShell, lokalnego profilu i poprawnego klucza bez spacji.'
        exit 1
    }
}
