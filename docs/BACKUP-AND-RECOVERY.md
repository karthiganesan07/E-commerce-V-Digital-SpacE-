# V DigitaL SpacE — Database Backup & Recovery Guide (Windows Local)

This document covers the safe, non-destructive backup, restore, and restore-verification strategy for **V DigitaL SpacE** on local Windows development (`E:\` disk discipline).

> **Safety Rule:** Never run `DROP DATABASE`, `TRUNCATE`, or overwrite restores directly against the live `product`, `order`, or `payment` databases without first taking a fresh backup and verifying the dump inside temporary `*_restore_check` databases.

---

## 1. Current Storage Topology

| Engine | Databases | Storage Location | Live Backup Tool |
|---|---|---|---|
| **PostgreSQL 16** (`127.0.0.1:5432`) | `product`, `order`, `payment` | `E:\PostgreSQL\data` | `E:\PostgreSQL\pgsql\bin\pg_dump.exe` + `psql.exe` |
| **MongoDB 8.2** (`127.0.0.1:27017`) | `customer`, `notification` | `C:\Program Files\MongoDB\Server\8.2\data` | Cold filesystem snapshot (or `mongodump.exe` once MongoDB Database Tools is installed) |
| **Backups Root** | Timestamped snapshots | `E:\postgres-backups\<yyyyMMdd-HHmmss>\` | Plain SQL + schema-only SQL + `checksums.sha256` + `backup-summary.json` |

---

## 2. Automated PostgreSQL Backup (and Optional MongoDB)

From the workspace root in PowerShell:

```powershell
# PostgreSQL only (default)
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\backup-db.ps1

# PostgreSQL + attempt mongodump if installed on PATH
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\backup-db.ps1 -IncludeMongo
```

Each run writes to `E:\postgres-backups\<yyyyMMdd-HHmmss>\`:
- `product.sql`, `order.sql`, `payment.sql` — plain SQL full dumps (`--no-owner --no-acl`)
- `product.schema.sql`, `order.schema.sql`, `payment.schema.sql` — schema-only dumps
- `checksums.sha256` — SHA-256 hashes for tamper/corruption verification
- `backup-summary.json` — byte sizes, SHA-256 digests, and public table row counts captured at backup time

Credentials are loaded safely from environment variables or `springboot-microservices\.env.local` without printing passwords.

---

## 3. Verifying Backup Integrity (Non-Destructive Cloned-DB Restore Test)

1. Verify SHA-256 checksums:
   ```powershell
   $dir = 'E:\postgres-backups\<TIMESTAMP>'
   Get-Content "$dir\checksums.sha256" | ForEach-Object {
       $parts = $_ -split '\s+', 2
       $actual = (Get-FileHash "$dir\$($parts[1])" -Algorithm SHA256).Hash.ToLower()
       if ($actual -ne $parts[0]) { throw "CHECKSUM MISMATCH: $($parts[1])" }
       Write-Host "[OK] $($parts[1])"
   }
   ```

2. Restore into **temporary cloned databases** (never touching live DBs) and compare row counts:
   ```powershell
   $psql = 'E:\PostgreSQL\pgsql\bin\psql.exe'
   $env:PGPASSWORD = '<DB_PASSWORD>'
   foreach ($db in @('product','order','payment')) {
       $tmp = "${db}_restore_check"
       & $psql -h 127.0.0.1 -p 5432 -U admin -d postgres -v ON_ERROR_STOP=1 -c "CREATE DATABASE `"$tmp`";"
       & $psql -h 127.0.0.1 -p 5432 -U admin -d $tmp -v ON_ERROR_STOP=1 -f "$dir\$db.sql"
       # Compare table row counts between $db and $tmp, then clean up:
       & $psql -h 127.0.0.1 -p 5432 -U admin -d postgres -v ON_ERROR_STOP=1 -c "DROP DATABASE `"$tmp`";"
   }
   ```

---

## 4. Emergency Live Restore (PostgreSQL)

1. Stop all application services (keep PostgreSQL running):
   ```powershell
   .\scripts\stop-all.ps1 -KeepDatabases
   ```
2. Take a safety snapshot of the current state **before** restoring:
   ```powershell
   .\scripts\backup-db.ps1
   ```
3. Restore the chosen verified dump into a clean target database:
   ```powershell
   $psql = 'E:\PostgreSQL\pgsql\bin\psql.exe'
   $dir = 'E:\postgres-backups\<TIMESTAMP>'
   # Create a new DB or rename the damaged DB aside (prefer rename over DROP!)
   & $psql -h 127.0.0.1 -p 5432 -U admin -d postgres -c "ALTER DATABASE `"order`" RENAME TO `"order_before_restore`";"
   & $psql -h 127.0.0.1 -p 5432 -U admin -d postgres -c "CREATE DATABASE `"order`";"
   & $psql -h 127.0.0.1 -p 5432 -U admin -d order -v ON_ERROR_STOP=1 -f "$dir\order.sql"
   ```
4. Restart services with `.\scripts\start-all.ps1 -WithFrontend` and confirm Flyway `validate` succeeds and `.\scripts\status.ps1` reports `UP`.

---

## 5. MongoDB Backup & Restore (Windows)

Because `mongodump.exe` and `mongorestore.exe` are **not currently installed** on this host, two options are available:

### Option A — Cold Filesystem Snapshot (Available Now, No Extra Software)
> **WARNING:** Never copy `C:\Program Files\MongoDB\Server\8.2\data` while the `MongoDB` service is running; doing so can produce a corrupted WiredTiger snapshot.

Run in **Administrator PowerShell**:
```powershell
net stop MongoDB
$dest = "E:\postgres-backups\mongodb-cold-$(Get-Date -Format 'yyyyMMdd-HHmmss')"
robocopy "C:\Program Files\MongoDB\Server\8.2\data" $dest /E /COPY:DAT /R:2 /W:2
net start MongoDB
```

To restore a cold snapshot (Administrator PowerShell):
```powershell
net stop MongoDB
Rename-Item "C:\Program Files\MongoDB\Server\8.2\data" "data.before_restore"
robocopy "E:\postgres-backups\mongodb-cold-<TIMESTAMP>" "C:\Program Files\MongoDB\Server\8.2\data" /E /COPY:DAT
net start MongoDB
```

### Option B — Online Logical Backup (Install MongoDB Database Tools)
1. Install **MongoDB Database Tools** (adds `mongodump.exe` and `mongorestore.exe` to `PATH`).
2. Run `.\scripts\backup-db.ps1 -IncludeMongo` for automated logical dumps of `customer` and `notification` into `E:\postgres-backups\<TIMESTAMP>\mongodb\`.
3. Restore with:
   ```powershell
   mongorestore --uri="mongodb://127.0.0.1:27017/customer" --drop "E:\postgres-backups\<TIMESTAMP>\mongodb\customer"
   mongorestore --uri="mongodb://127.0.0.1:27017/notification" --drop "E:\postgres-backups\<TIMESTAMP>\mongodb\notification"
   ```

---

## 6. Retention & Off-Machine Copy

- Keep at least the latest 7 verified timestamped backups under `E:\postgres-backups\`.
- Before applying any schema migration or major release, capture a backup immediately before and verify checksums.
- For cloud/production phases (Phases 3–5), enable scheduled encrypted off-machine backups and point-in-time recovery (PITR).
