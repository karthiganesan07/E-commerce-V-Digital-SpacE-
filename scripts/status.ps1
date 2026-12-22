$ErrorActionPreference = 'Continue'

function Test-PortFast([int]$Port) {
    foreach ($addr in @('127.0.0.1', '::1')) {
        $family = if ($addr -eq '::1') { [System.Net.Sockets.AddressFamily]::InterNetworkV6 } else { [System.Net.Sockets.AddressFamily]::InterNetwork }
        $c = New-Object System.Net.Sockets.TcpClient($family)
        try {
            $ar = $c.BeginConnect($addr, $Port, $null, $null)
            $ok = $ar.AsyncWaitHandle.WaitOne(350)
            if ($ok -and $c.Connected) { $c.EndConnect($ar); return $true }
        } catch {} finally { $c.Close() }
    }
    return $false
}

Write-Host "=== V DigitaL SpacE Infrastructure & Microservices Status ==="
$mongo = Get-Service -Name 'MongoDB' -ErrorAction SilentlyContinue
Write-Host ("MongoDB Windows Service : {0}" -f $(if ($mongo) { $mongo.Status } else { 'Not Found' }))

$targets = @(
    @{ Name='PostgreSQL';   Port=5432;  Health=$null },
    @{ Name='MongoDB';      Port=27017; Health=$null },
    @{ Name='Kafka KRaft';  Port=9092;  Health=$null },
    @{ Name='Config';       Port=8888;  Health='http://127.0.0.1:8888/actuator/health' },
    @{ Name='Discovery';    Port=8761;  Health='http://127.0.0.1:8761/actuator/health' },
    @{ Name='Gateway';      Port=8080;  Health='http://127.0.0.1:8080/actuator/health' },
    @{ Name='Customer';     Port=8090;  Health='http://127.0.0.1:8090/actuator/health' },
    @{ Name='Product (+AI)';Port=8050;  Health='http://127.0.0.1:8050/actuator/health' },
    @{ Name='Order';        Port=8070;  Health='http://127.0.0.1:8070/actuator/health' },
    @{ Name='Payment';      Port=8060;  Health='http://127.0.0.1:8060/actuator/health' },
    @{ Name='Notification'; Port=8040;  Health='http://127.0.0.1:8040/actuator/health' },
    @{ Name='Vite UI';      Port=5174;  Health='http://localhost:5174/' }
)

foreach ($t in $targets) {
    $portUp = Test-PortFast $t.Port
    $httpCode = '-'
    $state = if ($portUp) { 'LISTENING' } else { 'DOWN' }
    if ($portUp -and $t.Health) {
        $out = curl.exe -s -m 2 -w "`n%{http_code}" $t.Health
        $lines = $out -split "`n"
        $httpCode = $lines[-1].Trim()
        $body = ($lines[0..([Math]::Max(0, $lines.Count - 2))] -join "`n")
        if ($t.Name -eq 'Vite UI') {
            $state = if ($httpCode -eq '200') { 'SERVING' } else { "HTTP $httpCode" }
        } elseif ($body -match '"status":"([^"]+)"') {
            $state = $matches[1]
        } else {
            $state = "HTTP $httpCode"
        }
    }
    Write-Host ("{0,-15} :{1,-5} PortUp={2,-5} HTTP={3,-4} {4}" -f $t.Name, $t.Port, $portUp, $httpCode, $state)
}

Write-Host "`n=== System Resources ==="
$os = Get-CimInstance Win32_OperatingSystem
Write-Host ("RAM Free: {0} MB / {1} MB" -f [math]::Round($os.FreePhysicalMemory/1KB,0), [math]::Round($os.TotalVisibleMemorySize/1KB,0))
Get-PSDrive C, E | Select-Object Name, @{N='FreeGB';E={[math]::Round($_.Free/1GB,2)}} | Format-Table -AutoSize
