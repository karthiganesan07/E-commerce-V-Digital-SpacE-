param(
    [switch]$KeepDatabases
)

$ErrorActionPreference = 'Continue'
$jarDir = 'E:\ecommerce-jars'
$pidFile = Join-Path $jarDir '.deskforge-pids.json'
$pgBin = 'E:\PostgreSQL\pgsql\bin'
$pgData = 'E:\PostgreSQL\data'

Write-Host "=== Stopping V DigitaL SpacE Processes Safely ==="

if (Test-Path $pidFile) {
    try {
        $tracked = Get-Content $pidFile -Raw | ConvertFrom-Json
        foreach ($prop in $tracked.PSObject.Properties) {
            $procId = [int]$prop.Value
            $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
            if ($proc) {
                Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
                Write-Host "[STOPPED] Tracked $($prop.Name) (PID $procId)"
            }
        }
    } catch {}
    Remove-Item $pidFile -Force -ErrorAction SilentlyContinue
}

# Clean up V DigitaL SpacE JAR JVMs launched from E:\ecommerce-jars only (leaves IDE/LSP untouched)
Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue | Where-Object {
    $_.CommandLine -match 'E:\\ecommerce-jars\\'
} | ForEach-Object {
    Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
    Write-Host "[STOPPED] V DigitaL SpacE JVM PID=$($_.ProcessId)"
}

# Stop Vite frontend node process for this workspace only
Get-CimInstance Win32_Process -Filter "Name='node.exe'" -ErrorAction SilentlyContinue | Where-Object {
    $_.CommandLine -match 'vite(\.js|\s|$)|projcet full stack\\frontend|ecommerce-frontend-deps'
} | ForEach-Object {
    Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
    Write-Host "[STOPPED] V DigitaL SpacE Vite PID=$($_.ProcessId)"
}

if (-not $KeepDatabases) {
    Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue | Where-Object {
        $_.CommandLine -match 'E:\\kafka\\kraft-server\.properties'
    } | ForEach-Object {
        Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
        Write-Host "[STOPPED] V DigitaL SpacE Kafka PID=$($_.ProcessId)"
    }

    if (Test-Path (Join-Path $pgBin 'pg_ctl.exe')) {
        & (Join-Path $pgBin 'pg_ctl.exe') -D $pgData stop -m fast 2>$null
        Write-Host "[STOPPED] Portable PostgreSQL ($pgData)"
    }
}

Write-Host "Note: Windows service 'MongoDB' is left untouched (managed independently)."
