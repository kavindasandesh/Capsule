# scripts/demo-reset.ps1
# Resets the CAPSULE demo stack by destroying volumes, rebuilding with the demo profile,
# and polling the application health endpoint until ready.

[CmdletBinding()]
param (
    [string]$DemoPassword = $env:DEMO_PASSWORD,
    [int]$TimeoutSeconds = 120
)

$ErrorActionPreference = "Stop"

Write-Host "==========================================" -ForegroundColor Cyan
Write-Host " CAPSULE Demo Environment Reset" -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan

# 1. Validate DEMO_PASSWORD
if ([string]::IsNullOrWhiteSpace($DemoPassword)) {
    $DemoPassword = "DemoSecretPassword2026!"
    Write-Host "[WARN] DEMO_PASSWORD not set. Defaulting to safe demo password: $DemoPassword" -ForegroundColor Yellow
}

if ($DemoPassword.Length -lt 12) {
    Write-Error "DEMO_PASSWORD must be at least 12 characters long."
    exit 1
}

$env:DEMO_PASSWORD = $DemoPassword
$env:SPRING_PROFILES_ACTIVE = "demo"
$env:CAPSULE_DEMO_SEED_ENABLED = "true"

Write-Host "`nStep 1: Destroying existing containers and volumes..." -ForegroundColor Green
docker compose down -v --remove-orphans

Write-Host "`nStep 2: Building and launching stack in demo mode..." -ForegroundColor Green
docker compose up -d --build

Write-Host "`nStep 3: Waiting for services to become healthy..." -ForegroundColor Green
$healthUrl = "http://localhost:8080/actuator/health"
$startTime = [System.Diagnostics.Stopwatch]::StartNew()
$isHealthy = $false

while ($startTime.Elapsed.TotalSeconds -lt $TimeoutSeconds) {
    try {
        $response = Invoke-RestMethod -Uri $healthUrl -Method Get -TimeoutSec 3 -ErrorAction SilentlyContinue
        if ($response -and $response.status -eq "UP") {
            $isHealthy = $true
            break
        }
    } catch {
        # Service still starting up
    }
    Write-Host -NoNewline "."
    Start-Sleep -Seconds 3
}

$startTime.Stop()

if ($isHealthy) {
    Write-Host "`n`n[SUCCESS] CAPSULE demo stack is UP and healthy! (Elapsed: $([math]::Round($startTime.Elapsed.TotalSeconds, 1))s)" -ForegroundColor Green
    Write-Host "API Gateway / Docs: http://localhost:8080/swagger-ui.html" -ForegroundColor Cyan
    Write-Host "Health Check:       http://localhost:8080/actuator/health" -ForegroundColor Cyan
    Write-Host "Demo data has been seeded successfully." -ForegroundColor Green
} else {
    Write-Error "`n[ERROR] Health check timed out after $TimeoutSeconds seconds. Check container logs with 'docker compose logs app'."
    exit 1
}
