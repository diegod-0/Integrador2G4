# =============================================================================
# RESCUELINK - EJECUTOR AUTOMATIZADO DE APACHE JMETER 5.6.3 VIA DOCKER
# Genera reporte HTML interactivo + captura utilizacion de recursos (CPU / RAM)
# =============================================================================
param(
    [string]$TargetHost = "host.docker.internal",
    [int]$TargetPort = 8080
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
$JmeterDir = Join-Path $RepoRoot "jmeter"
$ResultsDir = Join-Path $JmeterDir "results"
$JtlFile = Join-Path $ResultsDir "resultados-carga.jtl"
$HtmlReportDir = Join-Path $RepoRoot "Laboratorios\Laboratorio 14-18\jmeter-report"

if (Test-Path $ResultsDir) { Remove-Item -Recurse -Force $ResultsDir }
if (Test-Path $HtmlReportDir) { Remove-Item -Recurse -Force $HtmlReportDir }
New-Item -ItemType Directory -Path $ResultsDir -Force | Out-Null
New-Item -ItemType Directory -Path (Split-Path $HtmlReportDir -Parent) -Force | Out-Null

Write-Host "`n[1/4] Construyendo/verificando imagen oficial Apache JMeter 5.6.3 (Temurin 21)..." -ForegroundColor Cyan
docker build -t rescuelink-jmeter:5.6.3 -f "$JmeterDir\Dockerfile.jmeter" "$JmeterDir"

Write-Host "[2/4] Ejecutando prueba de carga (60 usuarios concurrentes · 1,900 peticiones) contra ${TargetHost}:${TargetPort}..." -ForegroundColor Yellow
$PropHost = "-Jhost=$TargetHost"
$PropPort = "-Jport=$TargetPort"
docker run --rm `
    -v "${JmeterDir}:/jmeter" `
    -v "${HtmlReportDir}:/report" `
    rescuelink-jmeter:5.6.3 `
    -n -t /jmeter/rescuelink-load-test.jmx `
    $PropHost `
    $PropPort `
    -l /jmeter/results/resultados-carga.jtl `
    -e -o /report

Write-Host "[3/4] Capturando metricas de recursos de contenedores (docker stats)..." -ForegroundColor Cyan
$StatsOut = Join-Path $RepoRoot "Laboratorios\Laboratorio 14-18\docker-stats-evidencia.txt"
docker stats --no-stream --format "table {{.Name}}\t{{.CPUPerc}}\t{{.MemUsage}}\t{{.MemPerc}}\t{{.NetIO}}" | Tee-Object -FilePath $StatsOut

Write-Host "`n[4/4] Reporte HTML de Apache JMeter generado exitosamente en:" -ForegroundColor Green
Write-Host "      -> $HtmlReportDir\index.html`n" -ForegroundColor Green
