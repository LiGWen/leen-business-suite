[CmdletBinding()]
param([switch]$Rebuild)
$ErrorActionPreference='Stop'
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
    if (!$env:LEEN_DEMO_PASSWORD) {
        $env:LEEN_DEMO_PASSWORD=([System.Net.NetworkCredential]::new('',(Read-Host 'Set a temporary local demo password (12-72 ASCII characters)' -AsSecureString))).Password
        $temporary=$true
    }
    Write-Host 'Open http://127.0.0.1:8080 after startup. Sign in as admin or manager.'
    & "$env:JAVA_HOME\bin\java.exe" -jar $jar --server.address=127.0.0.1 --server.port=8080 '--spring.datasource.url=jdbc:h2:file:./data/leen;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE'
} finally {
    if ($temporary) { Remove-Item Env:LEEN_DEMO_PASSWORD }
    Pop-Location
}
