[CmdletBinding()]
param([switch]$Rebuild)
$ErrorActionPreference='Stop'
# Match AccountLookup: count Unicode code points, but apply BCrypt's limit in UTF-8 bytes.
function Test-DemoPassword([string]$Value) {
    if ([string]::IsNullOrWhiteSpace($Value) -or [Text.Encoding]::UTF8.GetByteCount($Value) -gt 72) {
        return $false
    }
    return ($Value -replace '[\uD800-\uDBFF][\uDC00-\uDFFF]', 'x').Length -ge 12
}

$originalPassword = $env:LEEN_DEMO_PASSWORD
$temporary = $false
Push-Location $PSScriptRoot
try {
    if (!$env:JAVA_HOME) { throw 'Set JAVA_HOME to JDK 21' }
    $jar='backend/leen-app/target/leen-suite-0.12.0.jar'
    if ($Rebuild -or !(Test-Path $jar)) {
        npm.cmd --prefix web ci
        if ($LASTEXITCODE) { throw 'npm ci failed' }
        npm.cmd --prefix web run build
        if ($LASTEXITCODE) { throw 'Vue build failed' }
        mvn.cmd -B -ntp clean package
        if ($LASTEXITCODE) { throw 'Server verification failed' }
    }
    # Per-role settings take precedence over the shared demo password.
    foreach ($role in 'ADMIN','MANAGER','SALES','FACTORY','WAREHOUSE','QUALITY','OFFICE','VIEWER') {
        $key = "LEEN_PASSWORD_$role"
        $override = [Environment]::GetEnvironmentVariable($key)
        if ($null -ne $override -and !(Test-DemoPassword $override)) {
            throw "Invalid $key. Set at least 12 non-blank characters (max 72 UTF-8 bytes) or unset it to use the demo password."
        }
    }
    if (!(Test-DemoPassword $originalPassword)) {
        if ($originalPassword) { Write-Warning 'Invalid LEEN_DEMO_PASSWORD. Enter a temporary password for this run.' }
        do {
            $inputPassword = Read-Host 'Set a temporary demo password (12-72 ASCII characters recommended)' -AsSecureString
            if ($null -eq $inputPassword) { throw 'Password input cancelled.' }
            try {
                $candidate = [System.Net.NetworkCredential]::new('', $inputPassword).Password
            } finally {
                $inputPassword.Dispose()
            }
            $valid = Test-DemoPassword $candidate
            if (!$valid) { Write-Warning 'Try again: at least 12 characters, not all spaces, and at most 72 UTF-8 bytes.' }
        } until ($valid)
        $temporary = $true
        $env:LEEN_DEMO_PASSWORD = $candidate
        $candidate = $null
    }
    Write-Host 'Open http://127.0.0.1:8080 after startup. Sign in as admin or manager.'
    & "$env:JAVA_HOME\bin\java.exe" -jar $jar --server.address=127.0.0.1 --server.port=8080 '--spring.datasource.url=jdbc:h2:file:./data/leen;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE'
} finally {
    if ($temporary) { $env:LEEN_DEMO_PASSWORD = $originalPassword }
    Pop-Location
}
