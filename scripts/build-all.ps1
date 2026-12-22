param(
    [string[]]$Services = @('config-server', 'discovery', 'gateway', 'customer', 'product', 'order', 'payment', 'notification'),
    [switch]$SkipTests,
    [switch]$SkipFrontend,
    [switch]$KeepTargets
)

$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
$mvn = 'C:\Users\ELCOT\.tools\apache-maven-3.9.9\bin\mvn.cmd'
$jarDir = 'E:\ecommerce-jars'
$repoRoot = Split-Path -Parent $PSScriptRoot
$backendRoot = Join-Path $repoRoot 'springboot-microservices'
$frontendRoot = Join-Path $repoRoot 'frontend'

New-Item -ItemType Directory -Force -Path $jarDir | Out-Null

# Refuse to overwrite JARs held open by running Java services
$running = Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue |
    Where-Object { $_.CommandLine -match 'E:\\ecommerce-jars\\' }
if ($running) {
    Write-Warning "V DigitaL SpacE JAR processes are currently running. Run scripts\stop-all.ps1 before rebuilding locked JARs."
}

foreach ($svc in $Services) {
    $svcDir = Join-Path $backendRoot $svc
    if (-not (Test-Path $svcDir)) { throw "Unknown service directory: $svcDir" }
    Write-Host "=== Building $svc ==="
    Push-Location $svcDir
    try {
        if ($SkipTests) {
            & $mvn -o clean package -DskipTests -q
        } else {
            & $mvn -o clean test "-Dtest=!*ApplicationTests"
            if ($LASTEXITCODE -ne 0) { throw "Unit tests failed in $svc" }
            & $mvn -o package -DskipTests -q
        }
        if ($LASTEXITCODE -ne 0) { throw "Maven build failed in $svc" }

        $jar = Get-ChildItem (Join-Path $svcDir 'target\*.jar') | Where-Object { $_.Name -notlike '*.original' } | Select-Object -First 1
        if (-not $jar) { throw "Built JAR not found for $svc" }
        $destJar = Join-Path $jarDir "$svc.jar"
        Move-Item $jar.FullName $destJar -Force
        Write-Host "[OK] Packaged $destJar"
    } finally {
        if (-not $KeepTargets) {
            Remove-Item (Join-Path $svcDir 'target') -Recurse -Force -ErrorAction SilentlyContinue
        }
        Pop-Location
    }
}

if (-not $SkipFrontend) {
    Write-Host "=== Building & Testing Frontend ==="
    Push-Location $frontendRoot
    try {
        if (-not $SkipTests) {
            npm test
            if ($LASTEXITCODE -ne 0) { throw "Frontend Vitest tests failed" }
        }
        npm run build
        if ($LASTEXITCODE -ne 0) { throw "Frontend Vite build failed" }
        Write-Host "[OK] Frontend tests & production build succeeded"
    } finally {
        Pop-Location
    }
}

Get-PSDrive C, E | Select-Object Name, @{N='FreeGB';E={[math]::Round($_.Free/1GB,2)}} | Format-Table -AutoSize
