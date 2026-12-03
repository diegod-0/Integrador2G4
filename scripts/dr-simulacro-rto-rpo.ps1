# =============================================================================
# RESCUELINK - SIMULACRO AUTOMATIZADO DE RECUPERACION ANTE DESASTRES (DR)
# Norma ISO/IEC 25010:2023 - Confiabilidad -> Capacidad de Recuperacion (RTO / RPO)
# Incluye: Checksum SHA-256, marcadores before/after y restauracion atomica
# (--no-owner --no-privileges --exit-on-error --single-transaction).
# =============================================================================
$ErrorActionPreference = "Continue"

$ContainerPrimary  = "rescuelink-dr-source"
$ContainerRestored = "rescuelink-dr-restored"
$DbName            = "rescuelink_dr_db"
$DbUser            = "postgres"
$DbPass            = "postgres"
$BackupDir         = Join-Path $PSScriptRoot "..\backups"
$LocalDump         = Join-Path $BackupDir "rescuelink_latest.dump"
$LocalReport       = Join-Path $BackupDir "evidencia-rto-rpo.json"

function Wait-PostgresReady {
    param([string]$Container)
    for ($i = 0; $i -lt 45; $i++) {
        $logs = (docker logs $Container 2>&1) -join "`n"
        if ($logs -match "PostgreSQL init process complete") {
            docker exec $Container pg_isready -U $DbUser -d $DbName 2>$null | Out-Null
            if ($LASTEXITCODE -eq 0) {
                Start-Sleep -Seconds 1
                return $true
            }
        }
        Start-Sleep -Seconds 1
    }
    return $false
}

if (-not (Test-Path $BackupDir)) {
    New-Item -ItemType Directory -Path $BackupDir | Out-Null
}

Write-Host "`n=================================================================" -ForegroundColor Cyan
Write-Host " INICIANDO SIMULACRO DR AVANZADO (SHA-256 + BEFORE/AFTER + RTO)" -ForegroundColor Cyan
Write-Host "=================================================================`n" -ForegroundColor Cyan

docker rm -f $ContainerPrimary $ContainerRestored 2>$null | Out-Null

# 1. Levantar entorno origen aislado
Write-Host "[1/7] Desplegando entorno origen PostGIS ($ContainerPrimary)..." -ForegroundColor Yellow
docker run -d --name $ContainerPrimary `
    -e POSTGRES_DB=$DbName `
    -e POSTGRES_USER=$DbUser `
    -e POSTGRES_PASSWORD=$DbPass `
    postgis/postgis:17-3.5-alpine | Out-Null

if (-not (Wait-PostgresReady -Container $ContainerPrimary)) {
    throw "El contenedor origen DR no estuvo listo a tiempo."
}

# 2. Insertar datos y marcador BEFORE (previo al backup -> DEBE recuperarse)
Write-Host "[2/7] Insertando registros operacionales y marcador BEFORE..." -ForegroundColor Yellow
$BeforeId = [guid]::NewGuid().ToString()
$AfterId  = [guid]::NewGuid().ToString()

$InitSql = @"
CREATE TABLE tickets_dr_audit (
    id UUID PRIMARY KEY,
    codigo_tracking VARCHAR(30) NOT NULL,
    marcador VARCHAR(20) NOT NULL,
    estado VARCHAR(25) NOT NULL,
    ubicacion GEOMETRY(Point, 4326) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
INSERT INTO tickets_dr_audit (id, codigo_tracking, marcador, estado, ubicacion) VALUES
('$BeforeId', 'TICK-DR-BEFORE', 'BEFORE_BACKUP', 'EN_CAMINO', ST_SetSRID(ST_MakePoint(-77.0315, -12.1221), 4326)),
(gen_random_uuid(), 'TICK-DR-1001', 'BASELINE', 'RESCATADO', ST_SetSRID(ST_MakePoint(-76.9950, -12.1460), 4326)),
(gen_random_uuid(), 'TICK-DR-1002', 'BASELINE', 'PENDIENTE', ST_SetSRID(ST_MakePoint(-77.0680, -11.9920), 4326));
"@
$InitSql | docker exec -i $ContainerPrimary psql -U $DbUser -d $DbName -v ON_ERROR_STOP=1 | Out-Null

# 3. Respaldo logico consistente (pg_dump -Fc) + verificacion SHA-256
Write-Host "[3/7] Ejecutando pg_dump -Fc y calculando huella criptografica SHA-256..." -ForegroundColor Yellow
$BackupTimestamp = [System.Diagnostics.Stopwatch]::StartNew()
docker exec $ContainerPrimary pg_dump -U $DbUser -Fc -t public.tickets_dr_audit -f /tmp/rescuelink.dump $DbName
docker cp "${ContainerPrimary}:/tmp/rescuelink.dump" $LocalDump

$DumpSha256Before = (Get-FileHash -Path $LocalDump -Algorithm SHA256).Hash
Write-Host "      -> SHA-256 Backup: $DumpSha256Before" -ForegroundColor Green

# 4. Insertar marcador AFTER (despues del backup y antes del fallo -> demuestra ventana RPO de backup logico)
Write-Host "[4/7] Insertando marcador AFTER posterior al snapshot (demostracion limite RPO sin WAL/PITR)..." -ForegroundColor Yellow
$AfterSql = "INSERT INTO tickets_dr_audit (id, codigo_tracking, marcador, estado, ubicacion) VALUES ('$AfterId', 'TICK-DR-AFTER', 'AFTER_BACKUP', 'PENDIENTE', ST_SetSRID(ST_MakePoint(-77.0400, -12.1100), 4326));"
$AfterSql | docker exec -i $ContainerPrimary psql -U $DbUser -d $DbName -v ON_ERROR_STOP=1 | Out-Null

# 5. SIMULACION DE DESASTRE TOTAL + INICIO CRONOMETRO RTO
Write-Host "[5/7] SIMULANDO DESASTRE CRITICO: Destruccion total del servidor origen ($ContainerPrimary)..." -ForegroundColor Red
$RtoStopwatch = [System.Diagnostics.Stopwatch]::StartNew()
docker rm -f $ContainerPrimary | Out-Null

# Verificar integridad SHA-256 antes de restaurar
$DumpSha256Restore = (Get-FileHash -Path $LocalDump -Algorithm SHA256).Hash
if ($DumpSha256Before -ne $DumpSha256Restore) {
    throw "Falla de integridad SHA-256 en el archivo de respaldo."
}

# 6. RESTAURACION ATOMICA EN ENTORNO VACIO (cv-restored)
Write-Host "[6/7] Levantando entorno vacio ($ContainerRestored) y ejecutando pg_restore atomico..." -ForegroundColor Cyan
docker run -d --name $ContainerRestored `
    -e POSTGRES_DB=$DbName `
    -e POSTGRES_USER=$DbUser `
    -e POSTGRES_PASSWORD=$DbPass `
    postgis/postgis:17-3.5-alpine | Out-Null

if (-not (Wait-PostgresReady -Container $ContainerRestored)) {
    throw "El entorno de restauracion no estuvo listo a tiempo."
}

docker cp $LocalDump "${ContainerRestored}:/tmp/rescuelink.dump"
docker exec $ContainerRestored pg_restore -U $DbUser -d $DbName `
    --no-owner --no-privileges --exit-on-error --single-transaction /tmp/rescuelink.dump
if ($LASTEXITCODE -ne 0) {
    throw "pg_restore fallo durante la restauracion atomica."
}

$CountAfter    = [int]((docker exec $ContainerRestored psql -U $DbUser -d $DbName -t -A -c "SELECT COUNT(*) FROM tickets_dr_audit;").Trim())
$BeforePresent = ((docker exec $ContainerRestored psql -U $DbUser -d $DbName -t -A -c "SELECT COUNT(*) FROM tickets_dr_audit WHERE id = '$BeforeId';").Trim() -eq "1")
$AfterPresent  = ((docker exec $ContainerRestored psql -U $DbUser -d $DbName -t -A -c "SELECT COUNT(*) FROM tickets_dr_audit WHERE id = '$AfterId';").Trim() -eq "1")

$RtoStopwatch.Stop()
$BackupTimestamp.Stop()
$RtoSeconds = [Math]::Round($RtoStopwatch.Elapsed.TotalSeconds, 2)
$BackupAgeSeconds = [Math]::Round($BackupTimestamp.Elapsed.TotalSeconds, 2)

# 7. Limpieza y emision de reporte JSON auditable
Write-Host "[7/7] Contrastando marcadores BEFORE/AFTER y limpiando contenedor efimero..." -ForegroundColor Yellow
docker rm -f $ContainerRestored | Out-Null

$Passed = ($BeforePresent -and (-not $AfterPresent) -and ($CountAfter -eq 3))

$Evidence = [ordered]@{
    timestamp             = (Get-Date).ToString("o")
    standard              = "ISO/IEC 25010:2023 - Confiabilidad (Capacidad de Recuperacion)"
    engine                = "PostgreSQL 17 + PostGIS 3.5"
    restoreFlags          = "--no-owner --no-privileges --exit-on-error --single-transaction"
    dumpSha256            = $DumpSha256Restore
    sha256Verified        = ($DumpSha256Before -eq $DumpSha256Restore)
    recordsRestored       = $CountAfter
    beforeMarkerRecovered = $BeforePresent
    afterMarkerExpectedLost = (-not $AfterPresent)
    rtoSeconds            = $RtoSeconds
    rtoTargetSeconds      = 300
    backupAgeSeconds      = $BackupAgeSeconds
    rpoTargetSeconds      = 300
    pitrLimitationNote    = "Respaldo logico pg_dump recupera 100% hasta el snapshot (BEFORE); transacciones posteriores (AFTER) requieren WAL continuo / pgBackRest para PITR."
    status                = if ($Passed) { "PASSED" } else { "FAILED" }
}

$Evidence | ConvertTo-Json -Depth 4 | Set-Content -Path $LocalReport -Encoding UTF8

Write-Host "`n=================================================================" -ForegroundColor Green
Write-Host " RESULTADO SIMULACRO DR AVANZADO: $($Evidence.status)" -ForegroundColor Green
Write-Host " -> SHA-256 Verificado: $DumpSha256Restore" -ForegroundColor Green
Write-Host " -> Marcador BEFORE recuperado: $BeforePresent (3/3 registros del snapshot)" -ForegroundColor Green
Write-Host " -> Marcador AFTER perdido (ventana RPO esperada): $(-not $AfterPresent)" -ForegroundColor Green
Write-Host " -> RTO Medido: $RtoSeconds s (Meta <= 300 s) | Antiguedad copia: $BackupAgeSeconds s" -ForegroundColor Green
Write-Host " -> Evidencia guardada en: $LocalReport" -ForegroundColor Green
Write-Host "=================================================================`n" -ForegroundColor Green
