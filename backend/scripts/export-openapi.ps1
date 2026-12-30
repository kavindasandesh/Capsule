# scripts/export-openapi.ps1
# Exports OpenAPI JSON specification to docs/openapi.json

[CmdletBinding()]
param (
    [string]$Url = "http://localhost:8080/v3/api-docs",
    [string]$OutputPath = "docs/openapi.json"
)

$ErrorActionPreference = "Stop"

Write-Host "==========================================" -ForegroundColor Cyan
Write-Host " CAPSULE OpenAPI Spec Exporter" -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan

$exported = $false

# 1. Try fetching from running instance
try {
    Write-Host "Attempting to export from live endpoint: $Url..." -ForegroundColor Yellow
    $response = Invoke-RestMethod -Uri $Url -Method Get -TimeoutSec 3 -ErrorAction Stop
    $json = $response | ConvertTo-Json -Depth 100
    $outputDir = Split-Path -Parent $OutputPath
    if (-not (Test-Path $outputDir)) {
        New-Item -ItemType Directory -Path $outputDir -Force | Out-Null
    }
    $utf8NoBom = [System.Text.UTF8Encoding]::new($false)
    [System.IO.File]::WriteAllText($OutputPath, $json, $utf8NoBom)
    Write-Host "[SUCCESS] OpenAPI specification exported from live endpoint to $OutputPath" -ForegroundColor Green
    $exported = $true
} catch {
    Write-Host "Live endpoint unreachable ($($_.Exception.Message)). Falling back to Maven export via OpenApiDocsSyncTest..." -ForegroundColor Yellow
}

# 2. Offline fallback via Maven test runner with export flag
if (-not $exported) {
    Write-Host "Running OpenApiDocsSyncTest with -DexportOpenApi=true..." -ForegroundColor Cyan
    & .\mvnw.cmd test -Dtest=OpenApiDocsSyncTest -DexportOpenApi=true
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Failed to generate OpenAPI spec via Maven."
        exit 1
    }
    Write-Host "[SUCCESS] OpenAPI specification generated and saved to $OutputPath" -ForegroundColor Green
}
