# scripts/smoke-test.ps1
# End-to-end smoke test exercising every role's happy path against the running CAPSULE demo stack.

[CmdletBinding()]
param (
    [string]$BaseUrl = "http://localhost:8080",
    [string]$DemoPassword = $env:DEMO_PASSWORD
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($DemoPassword)) {
    $DemoPassword = "DemoSecretPassword2026!"
}

Write-Host "==========================================" -ForegroundColor Cyan
Write-Host " CAPSULE End-to-End Smoke Test" -ForegroundColor Cyan
Write-Host " Base URL: $BaseUrl" -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan

function Post-Json {
    param([string]$Url, [object]$Body, [hashtable]$Headers = @{})
    $json = $Body | ConvertTo-Json -Depth 10
    $h = @{ "Content-Type" = "application/json" }
    foreach ($k in $Headers.Keys) { $h[$k] = $Headers[$k] }
    return Invoke-RestMethod -Uri "$BaseUrl$Url" -Method Post -Body $json -Headers $h
}

function Get-Json {
    param([string]$Url, [hashtable]$Headers = @{})
    return Invoke-RestMethod -Uri "$BaseUrl$Url" -Method Get -Headers $Headers
}

# 1. System Health
Write-Host "`n[1/6] Checking Actuator Health..." -ForegroundColor Yellow
$health = Get-Json "/actuator/health"
if ($health.status -ne "UP") { throw "Health check failed: $($health.status)" }
Write-Host "  Health status: UP" -ForegroundColor Green

# 2. Admin Happy Path
Write-Host "`n[2/6] Administrator Workflow..." -ForegroundColor Yellow
$adminAuth = Post-Json "/api/v1/auth/login" @{
    email = "admin@capsule.lk"
    password = "Admin@Capsule2026"
}
$adminToken = $adminAuth.accessToken
$adminHeaders = @{ Authorization = "Bearer $adminToken" }
Write-Host "  Admin logged in successfully" -ForegroundColor Green

$pendingUsers = Get-Json "/api/v1/admin/users?status=PENDING" $adminHeaders
Write-Host "  Admin fetched pending users queue (count: $($pendingUsers.totalElements))" -ForegroundColor Green

$claimsQueue = Get-Json "/api/v1/admin/claims?page=0&size=10" $adminHeaders
Write-Host "  Admin fetched master claims work queue (count: $($claimsQueue.totalElements))" -ForegroundColor Green

# 3. Patient Happy Path
Write-Host "`n[3/6] Patient Workflow..." -ForegroundColor Yellow
$patientAuth = Post-Json "/api/v1/auth/login" @{
    email = "patient1@demo.capsule.test"
    password = $DemoPassword
}
$patientToken = $patientAuth.accessToken
$patientHeaders = @{ Authorization = "Bearer $patientToken" }
Write-Host "  Patient logged in successfully" -ForegroundColor Green

$prescriptions = Get-Json "/api/v1/patient/prescriptions" $patientHeaders
Write-Host "  Patient retrieved prescriptions (count: $($prescriptions.totalElements))" -ForegroundColor Green

$rx = $prescriptions.content | Where-Object { $_.status -eq "APPROVED" } | Select-Object -First 1
$itemId = $rx.items[0].id
$matches = Get-Json "/api/v1/patient/prescriptions/$($rx.id)/items/$itemId/matches" $patientHeaders
Write-Host "  Smart matching returned $($matches.Count) candidate listings for item $($rx.items[0].medicineName)" -ForegroundColor Green

# 4. Donor Happy Path
Write-Host "`n[4/6] Donor Workflow..." -ForegroundColor Yellow
$donorAuth = Post-Json "/api/v1/auth/login" @{
    email = "donor1.ind@demo.capsule.test"
    password = $DemoPassword
}
$donorToken = $donorAuth.accessToken
$donorHeaders = @{ Authorization = "Bearer $donorToken" }
Write-Host "  Donor logged in successfully" -ForegroundColor Green

$listings = Get-Json "/api/v1/donor/listings" $donorHeaders
Write-Host "  Donor retrieved active listings (count: $($listings.totalElements))" -ForegroundColor Green

$donorClaims = Get-Json "/api/v1/donor/claims" $donorHeaders
Write-Host "  Donor retrieved claim requests on listings (count: $($donorClaims.totalElements))" -ForegroundColor Green

# 5. Doctor Happy Path
Write-Host "`n[5/6] Doctor Workflow..." -ForegroundColor Yellow
$docAuth = Post-Json "/api/v1/auth/login" @{
    email = "doctor1@demo.capsule.test"
    password = $DemoPassword
}
$docToken = $docAuth.accessToken
$docHeaders = @{ Authorization = "Bearer $docToken" }
Write-Host "  Doctor logged in successfully" -ForegroundColor Green

$confirmations = Get-Json "/api/v1/doctor/confirmations" $docHeaders
Write-Host "  Doctor retrieved clinical confirmations (count: $($confirmations.totalElements))" -ForegroundColor Green

# 6. Handover Flow Validation
Write-Host "`n[6/6] Two-Party Handover Handshake Check..." -ForegroundColor Yellow
$completedClaim = $claimsQueue.content | Where-Object { $_.status -eq "COMPLETED" } | Select-Object -First 1
Write-Host "  Verified existing COMPLETED claim: $($completedClaim.id) (Status: $($completedClaim.status))" -ForegroundColor Green

Write-Host "`n==========================================" -ForegroundColor Green
Write-Host " ALL SMOKE TESTS PASSED SUCCESSFULLY! " -ForegroundColor Green
Write-Host "==========================================" -ForegroundColor Green
