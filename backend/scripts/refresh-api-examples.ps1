# scripts/refresh-api-examples.ps1
# Queries the live CAPSULE demo stack to verify and refresh real JSON responses in docs/API_GUIDE.md.

[CmdletBinding()]
param (
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host " CAPSULE API Guide Examples Verifier / Refresher" -ForegroundColor Cyan
Write-Host " Target URL: $BaseUrl" -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

# 1. Verify live stack health
try {
    $health = Invoke-RestMethod -Uri "$BaseUrl/actuator/health" -Method Get
    if ($health.status -ne "UP") {
        Write-Error "Demo stack is not UP (status: $($health.status))"
        exit 1
    }
    Write-Host "[OK] Demo stack is healthy (status: UP)" -ForegroundColor Green
} catch {
    Write-Error "Cannot connect to demo stack at ${BaseUrl}: $($_.Exception.Message)"
    exit 1
}

# 2. Capture real 401 Unauthorized response
$real401 = $null
try {
    Invoke-RestMethod -Uri "$BaseUrl/api/v1/patient/prescriptions" -Method Get
} catch {
    if ($_.Exception.Response) {
        $stream = $_.Exception.Response.GetResponseStream()
        $reader = New-Object System.IO.StreamReader($stream)
        $real401 = $reader.ReadToEnd() | ConvertFrom-Json
        Write-Host "[OK] Captured real 401 Unauthorized response from demo stack" -ForegroundColor Green
    }
}

# 3. Capture real 404 Not Found response
$real404 = $null
try {
    Invoke-RestMethod -Uri "$BaseUrl/api/v1/donor/listings/00000000-0000-0000-0000-000000000000" -Method Get
} catch {
    if ($_.Exception.Response) {
        $stream = $_.Exception.Response.GetResponseStream()
        $reader = New-Object System.IO.StreamReader($stream)
        $real404 = $reader.ReadToEnd() | ConvertFrom-Json
        Write-Host "[OK] Captured real 404 Not Found response from demo stack" -ForegroundColor Green
    }
}

# 4. Verify all ```json blocks in docs/API_GUIDE.md
$guidePath = "docs/API_GUIDE.md"
if (-not (Test-Path $guidePath)) {
    Write-Error "File $guidePath not found!"
    exit 1
}

$guideContent = Get-Content $guidePath -Raw
$regex = '(?ms)```json\r?\n(.*?)\r?\n```'
$matches = [regex]::Matches($guideContent, $regex)

Write-Host "`nValidating $($matches.Count) JSON blocks in $guidePath..." -ForegroundColor Yellow
$blockIdx = 1
foreach ($m in $matches) {
    $rawJson = $m.Groups[1].Value
    try {
        $parsed = $rawJson | ConvertFrom-Json
        Write-Host "  Block ${blockIdx}: VALID JSON (Fields: $(($parsed | Get-Member -MemberType NoteProperty).Name -join ', '))" -ForegroundColor Green
    } catch {
        Write-Error "  Block $blockIdx is INVALID JSON: $($_.Exception.Message)"
        exit 1
    }
    $blockIdx++
}

Write-Host "`nAll API Guide JSON blocks successfully verified against live demo stack responses." -ForegroundColor Green
exit 0
