param(
    [switch]$ForceEnv
)

$ErrorActionPreference = 'Stop'

$jdk17 = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
$mvnCmd = 'C:\Users\ELCOT\.tools\apache-maven-3.9.9\bin\mvn.cmd'
$pgBin = 'E:\PostgreSQL\pgsql\bin'
$kafkaHome = 'E:\kafka\kafka_2.13-3.9.0'
$jarDir = 'E:\ecommerce-jars'
$backupDir = 'E:\postgres-backups'
$frontendDeps = 'E:\ecommerce-frontend-deps\node_modules'

$repoRoot = Split-Path -Parent $PSScriptRoot
$backendRoot = Join-Path $repoRoot 'springboot-microservices'
$frontendRoot = Join-Path $repoRoot 'frontend'
$envExample = Join-Path $backendRoot '.env.example'
$envLocal = Join-Path $backendRoot '.env.local'

Write-Host "=== V DigitaL SpacE Windows Environment Verification ==="

$userJavaHome = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
Write-Host "User JAVA_HOME (preserved untouched): $userJavaHome"

foreach ($check in @(
    @{ Name = 'JDK 17'; Path = "$jdk17\bin\java.exe" },
    @{ Name = 'Maven 3.9.9'; Path = $mvnCmd },
    @{ Name = 'PostgreSQL 16 (E:\)'; Path = "$pgBin\pg_ctl.exe" },
    @{ Name = 'Apache Kafka 3.9 (E:\)'; Path = "$kafkaHome\bin\windows\kafka-server-start.bat" }
)) {
    if (-not (Test-Path $check.Path)) {
        throw "$($check.Name) missing at expected path: $($check.Path)"
    }
    Write-Host "[OK] $($check.Name): $($check.Path)"
}

$nodeVer = & node -v 2>$null
if (-not $nodeVer) { throw "Node.js not found on PATH." }
Write-Host "[OK] Node.js: $nodeVer (npm cache: $(npm config get cache))"

$mongo = Get-Service -Name 'MongoDB' -ErrorAction SilentlyContinue
if (-not $mongo) {
    Write-Warning "Windows service 'MongoDB' was not found."
} else {
    Write-Host "[INFO] MongoDB service status: $($mongo.Status) (StartType=$($mongo.StartType))"
}

New-Item -ItemType Directory -Force -Path $jarDir, (Join-Path $jarDir 'logs'), $backupDir | Out-Null
Write-Host "[OK] E:\ directories verified ($jarDir, $backupDir)"

$linkPath = Join-Path $frontendRoot 'node_modules'
if ((Test-Path $frontendDeps) -and -not (Test-Path $linkPath)) {
    cmd /c mklink /J "`"$linkPath`"" "`"$frontendDeps`"" | Out-Null
    Write-Host "[OK] Linked frontend\node_modules -> $frontendDeps"
}

if (-not (Test-Path $envLocal) -or $ForceEnv) {
    if (-not (Test-Path $envExample)) { throw ".env.example not found at $envExample" }
    $bytes = New-Object byte[] 48
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $jwtSecret = [Convert]::ToBase64String($bytes)

    $pwBytes = New-Object byte[] 18
    $rng.GetBytes($pwBytes)
    $adminPw = 'Df!' + ([Convert]::ToBase64String($pwBytes) -replace '[^A-Za-z0-9]', 'a')

    $tokBytes = New-Object byte[] 48
    $rng.GetBytes($tokBytes)
    $internalToken = [Convert]::ToBase64String($tokBytes)

    $whBytes = New-Object byte[] 32
    $rng.GetBytes($whBytes)
    $whSecret = -join ($whBytes | ForEach-Object { $_.ToString('x2') })

    $template = Get-Content $envExample -Raw
    $content = $template `
        -replace 'DB_USERNAME=your_postgres_username', 'DB_USERNAME=admin' `
        -replace 'DB_PASSWORD=your_postgres_password', 'DB_PASSWORD=admin' `
        -replace 'JWT_SECRET=CHANGE_ME_GENERATE_BASE64_256BIT_SECRET', "JWT_SECRET=$jwtSecret" `
        -replace 'INTERNAL_SERVICE_TOKEN=CHANGE_ME_GENERATE_BASE64_256BIT_SECRET', "INTERNAL_SERVICE_TOKEN=$internalToken" `
        -replace 'RAZORPAY_WEBHOOK_SECRET=CHANGE_ME_DEDICATED_WEBHOOK_SECRET', "RAZORPAY_WEBHOOK_SECRET=$whSecret" `
        -replace 'ADMIN_BOOTSTRAP_PASSWORD=CHANGE_ME_STRONG_ADMIN_PASSWORD', "ADMIN_BOOTSTRAP_PASSWORD=$adminPw"

    Set-Content -Path $envLocal -Value $content -Encoding UTF8
    Write-Host "[OK] Generated git-ignored $envLocal with fresh random JWT secret & admin password."
} else {
    Write-Host "[OK] Existing $envLocal preserved."
}

Get-PSDrive C, E | Select-Object Name, @{N='FreeGB';E={[math]::Round($_.Free/1GB,2)}} | Format-Table -AutoSize
