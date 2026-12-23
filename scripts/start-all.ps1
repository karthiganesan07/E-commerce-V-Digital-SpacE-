param(
    [switch]$WithFrontend,
    [switch]$WithMailDev,
    [switch]$SkipInfra,
    [string]$EnvFile
)

$ErrorActionPreference = 'Stop'
$javaExe = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot\bin\java.exe'
$pgBin = 'E:\PostgreSQL\pgsql\bin'
$pgData = 'E:\PostgreSQL\data'
$kafkaHome = 'E:\kafka\kafka_2.13-3.9.0'
$kafkaCfg = 'E:\kafka\kraft-server.properties'
$jarDir = 'E:\ecommerce-jars'
$logDir = Join-Path $jarDir 'logs'
$pidFile = Join-Path $jarDir '.deskforge-pids.json'
$repoRoot = Split-Path -Parent $PSScriptRoot
$backendRoot = Join-Path $repoRoot 'springboot-microservices'
$frontendRoot = Join-Path $repoRoot 'frontend'
if (-not $EnvFile) { $EnvFile = Join-Path $backendRoot '.env.local' }

if (-not (Test-Path $EnvFile)) {
    throw "Missing environment file: $EnvFile. Run scripts\setup-env.ps1 first."
}
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

# Load environment variables safely without echoing secrets
Get-Content $EnvFile | ForEach-Object {
    if ($_ -match '^\s*([^#=]+)=(.*)$') {
        [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
    }
}
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
if (-not $env:INTERNAL_SERVICE_TOKEN -or $env:INTERNAL_SERVICE_TOKEN.Length -lt 24) {
    throw "INTERNAL_SERVICE_TOKEN is missing or too short in $EnvFile. Add a 256-bit Base64 token before starting services."
}

function Test-PortOpen([int]$Port) {
    foreach ($addr in @('127.0.0.1', '::1')) {
        $family = if ($addr -eq '::1') { [System.Net.Sockets.AddressFamily]::InterNetworkV6 } else { [System.Net.Sockets.AddressFamily]::InterNetwork }
        $client = New-Object System.Net.Sockets.TcpClient($family)
        try {
            $ar = $client.BeginConnect($addr, $Port, $null, $null)
            $ok = $ar.AsyncWaitHandle.WaitOne(350)
            if ($ok -and $client.Connected) { $client.EndConnect($ar); return $true }
        } catch {} finally { $client.Close() }
    }
    return $false
}

function Wait-Http200([string]$Url, [string]$Label, [int]$MaxSeconds = 75) {
    for ($i = 0; $i -lt $MaxSeconds; $i++) {
        $code = curl.exe -s -m 2 -o NUL -w "%{http_code}" $Url
        if ($code -eq '200') {
            Write-Host "[UP] $Label ($Url)"
            return
        }
        Start-Sleep -Seconds 1
    }
    throw "$Label did not return HTTP 200 within ${MaxSeconds}s at $Url"
}

$pids = [ordered]@{}

if (-not $SkipInfra) {
    $mongo = Get-Service -Name 'MongoDB' -ErrorAction SilentlyContinue
    if (-not $mongo -or $mongo.Status -ne 'Running') {
        throw "MongoDB Windows service is not Running (port 27017). Start it first using Administrator privileges: net start MongoDB"
    }
    Write-Host "[UP] MongoDB (:27017)"

    if (-not (Test-PortOpen 5432)) {
        Write-Host "Starting PostgreSQL 16 (:5432)..."
        & (Join-Path $pgBin 'pg_ctl.exe') -D $pgData -l (Join-Path $pgData 'postgresql.log') -o "-p 5432" start
        if ($LASTEXITCODE -ne 0) { throw "Failed to start PostgreSQL" }
    }
    Write-Host "[UP] PostgreSQL (:5432)"

    if (-not (Test-PortOpen 9092)) {
        Write-Host "Starting Apache Kafka KRaft (:9092)..."
        $env:KAFKA_HEAP_OPTS = '-Xmx512m -Xms256m'
        $kProc = Start-Process -FilePath (Join-Path $kafkaHome 'bin\windows\kafka-server-start.bat') `
            -ArgumentList $kafkaCfg `
            -RedirectStandardOutput (Join-Path $logDir 'kafka.out.log') `
            -RedirectStandardError (Join-Path $logDir 'kafka.err.log') `
            -WindowStyle Hidden -PassThru
        $pids['kafka_wrapper'] = $kProc.Id
        for ($i = 0; $i -lt 45; $i++) {
            if (Test-PortOpen 9092) { break }
            Start-Sleep -Seconds 1
        }
        if (-not (Test-PortOpen 9092)) { throw "Kafka failed to start on port 9092" }
    }
    Write-Host "[UP] Kafka KRaft (:9092)"
}

if ($WithMailDev) {
    $mailpit = Get-Command mailpit -ErrorAction SilentlyContinue
    $maildev = Get-Command maildev -ErrorAction SilentlyContinue
    if ($mailpit) {
        if (-not (Test-PortOpen 1025)) {
            $mdProc = Start-Process -FilePath $mailpit.Source -WindowStyle Hidden -PassThru
            $pids['mailpit'] = $mdProc.Id
        }
        $env:MAIL_ENABLED = 'true'
        $env:MAIL_HOST = 'localhost'
        $env:MAIL_PORT = '1025'
        Write-Host "[UP] Mailpit enabled (SMTP :1025, UI http://localhost:8025)"
    } elseif ($maildev) {
        if (-not (Test-PortOpen 1025)) {
            $mdProc = Start-Process -FilePath $maildev.Source -WindowStyle Hidden -PassThru
            $pids['maildev'] = $mdProc.Id
        }
        $env:MAIL_ENABLED = 'true'
        $env:MAIL_HOST = 'localhost'
        $env:MAIL_PORT = '1025'
        Write-Host "[UP] MailDev enabled (SMTP :1025, UI http://localhost:1080)"
    } else {
        Write-Warning "Neither Mailpit nor MailDev CLI found; keeping MAIL_ENABLED=false."
        $env:MAIL_ENABLED = 'false'
    }
}

function Start-ServiceJar([string]$Name, [int]$Port, [string]$HeapMax, [string[]]$ExtraArgs = @()) {
    if (Test-PortOpen $Port) {
        Write-Host "[SKIP] $Name already listening on :$Port"
        return
    }
    $jarPath = Join-Path $jarDir "$Name.jar"
    if (-not (Test-Path $jarPath)) { throw "JAR not found: $jarPath. Run scripts\build-all.ps1 first." }
    $args = @('-Xms48m', "-Xmx$HeapMax", '-XX:+UseSerialGC', '-Djava.net.preferIPv4Stack=true', '-jar', $jarPath) + $ExtraArgs
    $proc = Start-Process -FilePath $javaExe -ArgumentList $args `
        -WorkingDirectory $jarDir `
        -RedirectStandardOutput (Join-Path $logDir "$Name.out.log") `
        -RedirectStandardError (Join-Path $logDir "$Name.err.log") `
        -WindowStyle Hidden -PassThru
    $pids[$Name] = $proc.Id
    Wait-Http200 "http://127.0.0.1:$Port/actuator/health" $Name 75
}

Start-ServiceJar 'config-server' 8888 '160m'
Start-ServiceJar 'discovery'     8761 '160m' @('--spring.profiles.active=local')
Start-ServiceJar 'customer'      8090 '160m' @('--spring.profiles.active=local')
Start-ServiceJar 'product'       8050 '192m' @('--spring.profiles.active=local')
Start-ServiceJar 'payment'       8060 '192m' @('--spring.profiles.active=local')
Start-ServiceJar 'order'         8070 '192m' @('--spring.profiles.active=local')
Start-ServiceJar 'notification'  8040 '192m' @('--spring.profiles.active=local')
Start-ServiceJar 'gateway'       8080 '160m' @('--spring.profiles.active=local')

if ($WithFrontend) {
    if (-not (Test-PortOpen 5174)) {
        $feProc = Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', 'npm run dev' `
            -WorkingDirectory $frontendRoot `
            -RedirectStandardOutput (Join-Path $logDir 'frontend.out.log') `
            -RedirectStandardError (Join-Path $logDir 'frontend.err.log') `
            -WindowStyle Hidden -PassThru
        $pids['frontend'] = $feProc.Id
        Wait-Http200 'http://localhost:5174/' 'frontend' 45
    } else {
        Write-Host "[SKIP] frontend already listening on :5174"
    }
}

$pids | ConvertTo-Json | Set-Content -Path $pidFile -Encoding UTF8
Write-Host "V DigitaL SpacE stack started. Logs: $logDir | PIDs: $pidFile"
