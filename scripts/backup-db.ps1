param(
    [string]$PgBin = 'E:\PostgreSQL\pgsql\bin',
    [string]$PgHost = '127.0.0.1',
    [int]$PgPort = 5432,
    [string]$PgUser = '',
    [string]$BackupRoot = 'E:\postgres-backups',
    [string[]]$Databases = @('product', 'order', 'payment'),
    [switch]$IncludeMongo
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$envLocal = Join-Path $repoRoot 'springboot-microservices\.env.local'
if ((-not $env:PGPASSWORD -and -not $env:DB_PASSWORD) -and (Test-Path $envLocal)) {
    Get-Content $envLocal | ForEach-Object {
        if ($_ -match '^\s*([^#=]+)=(.*)$') {
            $k = $matches[1].Trim()
            $v = $matches[2].Trim()
            if (-not [Environment]::GetEnvironmentVariable($k, 'Process')) {
                [Environment]::SetEnvironmentVariable($k, $v, 'Process')
            }
        }
    }
}

if (-not $PgUser) {
    $PgUser = if ($env:DB_USERNAME) { $env:DB_USERNAME } else { 'admin' }
}

if (-not $env:PGPASSWORD) {
    if ($env:DB_PASSWORD) {
        $env:PGPASSWORD = $env:DB_PASSWORD
    } else {
        throw "Set DB_PASSWORD or PGPASSWORD environment variable (or configure .env.local) before running backup-db.ps1."
    }
}

$pgDump = Join-Path $PgBin 'pg_dump.exe'
$psql = Join-Path $PgBin 'psql.exe'
if (-not (Test-Path $pgDump)) { throw "pg_dump not found at $pgDump" }
if (-not (Test-Path $psql)) { throw "psql not found at $psql" }

$timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$destDir = Join-Path $BackupRoot $timestamp
New-Item -ItemType Directory -Force -Path $destDir | Out-Null

Write-Host "=== V DigitaL SpacE: Backing up PostgreSQL databases to $destDir ==="
$summary = @()
$checksumLines = @()

foreach ($db in $Databases) {
    $dumpFile = Join-Path $destDir "$db.sql"
    $schemaFile = Join-Path $destDir "$db.schema.sql"

    & $pgDump -h $PgHost -p $PgPort -U $PgUser -d $db --format=plain --no-owner --no-acl -f $dumpFile
    if ($LASTEXITCODE -ne 0) { throw "pg_dump failed for database '$db'" }

    & $pgDump -h $PgHost -p $PgPort -U $PgUser -d $db --schema-only --no-owner --no-acl -f $schemaFile
    if ($LASTEXITCODE -ne 0) { throw "pg_dump --schema-only failed for database '$db'" }

    $size = (Get-Item $dumpFile).Length
    if ($size -le 0) { throw "Backup file is empty for database '$db': $dumpFile" }

    $dumpHash = (Get-FileHash -Path $dumpFile -Algorithm SHA256).Hash.ToLower()
    $schemaHash = (Get-FileHash -Path $schemaFile -Algorithm SHA256).Hash.ToLower()
    $checksumLines += "$dumpHash  $db.sql"
    $checksumLines += "$schemaHash  $db.schema.sql"

    $tableRows = (& $psql -h $PgHost -p $PgPort -U $PgUser -d $db -tA -c "SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY tablename;")
    $counts = @()
    foreach ($t in ($tableRows | Where-Object { $_ -and $_.Trim() -ne '' })) {
        $tbl = $t.Trim()
        $cnt = (& $psql -h $PgHost -p $PgPort -U $PgUser -d $db -tA -c "SELECT count(*) FROM public.`"$tbl`";").Trim()
        $counts += "$tbl=$cnt"
    }

    $summary += [pscustomobject]@{
        Database = $db
        DumpBytes = $size
        Sha256 = $dumpHash
        BackupFile = $dumpFile
        RowCounts = ($counts -join ', ')
    }
}

if ($IncludeMongo) {
    $mongoDump = Get-Command 'mongodump.exe' -ErrorAction SilentlyContinue
    if ($mongoDump) {
        $mongoOut = Join-Path $destDir 'mongodb'
        New-Item -ItemType Directory -Force -Path $mongoOut | Out-Null
        foreach ($mdb in @('customer', 'notification')) {
            $uriKey = if ($mdb -eq 'customer') { 'CUSTOMER_MONGODB_URI' } else { 'NOTIFICATION_MONGODB_URI' }
            $uri = [Environment]::GetEnvironmentVariable($uriKey, 'Process')
            if (-not $uri) { $uri = "mongodb://127.0.0.1:27017/$mdb" }
            & $mongoDump.Source "--uri=$uri" "--out=$mongoOut" | Out-Null
            if ($LASTEXITCODE -ne 0) {
                Write-Warning "mongodump exited with code $LASTEXITCODE for database '$mdb'."
            } else {
                Write-Host "[OK] MongoDB database '$mdb' dumped to $mongoOut\$mdb"
            }
        }
    } else {
        Write-Warning "mongodump.exe is not installed on PATH; skipping MongoDB dump. Install MongoDB Database Tools to enable automated mongodump backups."
    }
}

$checksumPath = Join-Path $destDir 'checksums.sha256'
$checksumLines | Set-Content -Path $checksumPath -Encoding UTF8

$summary | Format-Table Database, DumpBytes, RowCounts -AutoSize
$metaPath = Join-Path $destDir 'backup-summary.json'
$summary | ConvertTo-Json -Depth 3 | Set-Content -Path $metaPath -Encoding UTF8
Write-Host "Backup complete. Summary: $metaPath | Checksums: $checksumPath"
Write-Host "Restore example: psql -h $PgHost -p $PgPort -U $PgUser -d <db> -f <backup.sql>"
