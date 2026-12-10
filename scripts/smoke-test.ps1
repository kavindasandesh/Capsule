# scripts/smoke-test.ps1
# End-to-end smoke test exercising the complete happy path against the running CAPSULE demo stack.
# Generates unique timestamp-suffixed users on each run, uploads binary files, processes approvals,
# executes matching, claiming, handover, confirmations, and privacy assertions.

[CmdletBinding()]
param (
    [string]$BaseUrl = "http://localhost:8080",
    [switch]$SaveExamples
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Net.Http

# 0. Load credentials from environment or .env without printing secrets
$AdminEmail = $env:ADMIN_EMAIL
$AdminPassword = $env:ADMIN_PASSWORD
$DemoPassword = $env:DEMO_PASSWORD

if (-not $AdminEmail) { $AdminEmail = "admin@capsule.lk" }

if ((-not $AdminPassword -or -not $DemoPassword) -and (Test-Path ".env")) {
    Get-Content ".env" | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#")) {
            $parts = $line.Split("=", 2)
            if ($parts.Length -eq 2) {
                $k = $parts[0].Trim()
                $v = $parts[1].Trim()
                if ($k -eq "ADMIN_PASSWORD" -and -not $AdminPassword) { $AdminPassword = $v }
                if ($k -eq "DEMO_PASSWORD" -and -not $DemoPassword) { $DemoPassword = $v }
                if ($k -eq "ADMIN_EMAIL" -and -not $env:ADMIN_EMAIL) { $AdminEmail = $v }
            }
        }
    }
}

if ([string]::IsNullOrWhiteSpace($AdminPassword)) {
    Write-Error "ADMIN_PASSWORD environment variable or .env entry is required."
    exit 1
}
if ([string]::IsNullOrWhiteSpace($DemoPassword)) {
    Write-Error "DEMO_PASSWORD environment variable or .env entry is required."
    exit 1
}

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host " CAPSULE End-to-End Dynamic Happy Path Smoke Test" -ForegroundColor Cyan
Write-Host " Target Base URL: $BaseUrl" -ForegroundColor Cyan
Write-Host " Admin Identity: $AdminEmail (password loaded securely)" -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

function Invoke-CapsuleApi {
    param(
        [string]$Method,
        [string]$Path,
        [object]$Body = $null,
        [string]$Token = $null,
        [string]$StepDescription
    )

    $url = "$BaseUrl$Path"
    $headers = @{}
    if ($Token) {
        $headers["Authorization"] = "Bearer $Token"
    }

    try {
        if ($Body -ne $null) {
            $json = $Body | ConvertTo-Json -Depth 10
            $headers["Content-Type"] = "application/json"
            $res = Invoke-RestMethod -Uri $url -Method $Method -Headers $headers -Body $json
        } elseif ($Method -eq "POST") {
            $headers["Content-Type"] = "application/json"
            $res = Invoke-RestMethod -Uri $url -Method $Method -Headers $headers -Body "{}"
        } else {
            $res = Invoke-RestMethod -Uri $url -Method $Method -Headers $headers
        }
        Write-Host "  [OK] $StepDescription" -ForegroundColor Green
        return $res
    } catch {
        Write-Host "  [FAIL] $StepDescription" -ForegroundColor Red
        if ($_.Exception.Response) {
            $stream = $_.Exception.Response.GetResponseStream()
            $reader = New-Object System.IO.StreamReader($stream)
            $errBody = $reader.ReadToEnd()
            Write-Host "    HTTP Status: $([int]$_.Exception.Response.StatusCode)" -ForegroundColor Red
            Write-Host "    Response: $errBody" -ForegroundColor Red
        } else {
            Write-Host "    Error: $($_.Exception.Message)" -ForegroundColor Red
        }
        exit 1
    }
}

function Upload-CapsuleFile {
    param(
        [string]$Purpose,
        [string]$FileName,
        [string]$Token,
        [string]$StepDescription
    )

    try {
        $client = [System.Net.Http.HttpClient]::new()
        $client.DefaultRequestHeaders.Authorization = [System.Net.Http.Headers.AuthenticationHeaderValue]::new("Bearer", $Token)

        $form = [System.Net.Http.MultipartFormDataContent]::new()
        $form.Add([System.Net.Http.StringContent]::new($Purpose), "purpose")

        # Minimal valid 67-byte PNG with magic bytes 89 50 4E 47
        [byte[]]$pngBytes = @(
            0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D,
            0x49, 0x48, 0x44, 0x52, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4, 0x89, 0x00, 0x00, 0x00,
            0x0A, 0x49, 0x44, 0x41, 0x54, 0x78, 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00,
            0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, 0xB4, 0x00, 0x00, 0x00, 0x00, 0x49,
            0x45, 0x4E, 0x44, 0xAE, 0x42, 0x60, 0x82
        )
        $fileContent = [System.Net.Http.ByteArrayContent]::new($pngBytes)
        $fileContent.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::Parse("image/png")
        $form.Add($fileContent, "file", $FileName)

        $response = $client.PostAsync("$BaseUrl/api/v1/files", $form).Result
        $body = $response.Content.ReadAsStringAsync().Result

        if (-not $response.IsSuccessStatusCode) {
            Write-Host "  [FAIL] $StepDescription (HTTP $([int]$response.StatusCode)): $body" -ForegroundColor Red
            exit 1
        }

        $parsed = $body | ConvertFrom-Json
        Write-Host "  [OK] $StepDescription (File ID: $($parsed.id))" -ForegroundColor Green
        return $parsed
    } catch {
        Write-Host "  [FAIL] $StepDescription - Exception: $($_.Exception.Message)" -ForegroundColor Red
        exit 1
    }
}

function Save-SanitizedExample {
    param(
        [string]$FileName,
        [object]$Data
    )
    if (-not $SaveExamples) { return }
    $dir = "docs/examples"
    if (-not (Test-Path $dir)) {
        New-Item -ItemType Directory -Path $dir -Force | Out-Null
    }
    $rawJson = $Data
    if ($Data -isnot [string]) {
        $rawJson = $Data | ConvertTo-Json -Depth 10
    }
    # Sanitise tokens, credentials and dynamic timestamp emails
    $sanitised = $rawJson -replace '"accessToken"\s*:\s*".*?"', '"accessToken": "<access-token>"'
    $sanitised = $sanitised -replace '"refreshToken"\s*:\s*".*?"', '"refreshToken": "<access-token>"'
    $sanitised = $sanitised -replace '"token"\s*:\s*".*?"', '"token": "<access-token>"'
    $sanitised = $sanitised -replace '"password"\s*:\s*".*?"', '"password": "<password>"'
    $sanitised = $sanitised -replace 'smoke_pt_\d+@demo\.capsule\.test', 'patient1@demo.capsule.test'
    $sanitised = $sanitised -replace 'smoke_dn_\d+@demo\.capsule\.test', 'donor1@demo.capsule.test'
    $sanitised = $sanitised -replace 'smoke_dr_\d+@demo\.capsule\.test', 'doctor1@demo.capsule.test'
    $sanitised = $sanitised -replace [regex]::Escape($DemoPassword), '<password>'
    $sanitised = $sanitised -replace [regex]::Escape($AdminPassword), '<password>'
    $filePath = Join-Path $dir $FileName
    [System.IO.File]::WriteAllText($filePath, $sanitised, [System.Text.UTF8Encoding]::new($false))
    Write-Host "  [SAVED EXAMPLE] $filePath" -ForegroundColor DarkCyan
}

# 1. System Health Check
Write-Host "`n[1/13] Checking Actuator Health..." -ForegroundColor Yellow
$health = Invoke-CapsuleApi -Method "GET" -Path "/actuator/health" -StepDescription "Health probe returns UP"
if ($health.status -ne "UP") {
    Write-Error "Actuator health is not UP: $($health.status)"
    exit 1
}

# Generate unique timestamps and identifiers
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$rand = Get-Random -Minimum 10000000 -Maximum 99999999
$patientEmail = "smoke_pt_$ts@demo.capsule.test"
$donorEmail   = "smoke_dn_$ts@demo.capsule.test"
$doctorEmail  = "smoke_dr_$ts@demo.capsule.test"
$patientNic   = "1990$rand"
$donorNic     = "1991$rand"
$doctorNic    = "1992$rand"

Write-Host "`n[2/13] Registering unique accounts for this run (suffix: $ts)..." -ForegroundColor Yellow

# Register Patient
$patientRegBody = @{
    email     = $patientEmail
    password  = $DemoPassword
    fullName  = "Smoke Patient $ts"
    role      = "PATIENT"
    nicNumber = $patientNic
    district  = "Colombo"
    latitude  = 6.9271
    longitude = 79.8612
}
$patientReg = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/auth/register" -Body $patientRegBody -StepDescription "Registered Patient ($patientEmail)"
$patientId = $patientReg.id

# Register Pharmacy Donor
$donorRegBody = @{
    email                  = $donorEmail
    password               = $DemoPassword
    fullName               = "Smoke Pharmacy Owner $ts"
    role                   = "DONOR"
    donorType              = "PHARMACY"
    pharmacyName           = "Smoke Pharmacy $ts"
    pharmacyRegistrationNo = "PH-$ts"
    pharmacyLicenseNo      = "NMRA/LIC/$ts"
    nicNumber              = $donorNic
    district               = "Colombo"
    latitude               = 6.9300
    longitude              = 79.8650
}
$donorReg = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/auth/register" -Body $donorRegBody -StepDescription "Registered Pharmacy Donor ($donorEmail)"
$donorId = $donorReg.id

# Register Doctor
$doctorRegBody = @{
    email              = $doctorEmail
    password           = $DemoPassword
    fullName           = "Smoke Doctor $ts"
    role               = "DOCTOR"
    doctorCouncilRegNo = "SLMC-$ts"
    nicNumber          = $doctorNic
    district           = "Colombo"
    latitude           = 6.9250
    longitude          = 79.8600
}
$doctorReg = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/auth/register" -Body $doctorRegBody -StepDescription "Registered Doctor ($doctorEmail)"
$doctorId = $doctorReg.id

Write-Host "`n[3/13] Authenticating new users to obtain bearer tokens..." -ForegroundColor Yellow
$patientAuthBody = @{
    email    = $patientEmail
    password = $DemoPassword
}
$patientAuth = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/auth/login" -Body $patientAuthBody -StepDescription "Patient login successful"
$patientToken = $patientAuth.accessToken

$donorAuthBody = @{
    email    = $donorEmail
    password = $DemoPassword
}
$donorAuth = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/auth/login" -Body $donorAuthBody -StepDescription "Donor login successful"
$donorToken = $donorAuth.accessToken

$doctorAuthBody = @{
    email    = $doctorEmail
    password = $DemoPassword
}
$doctorAuth = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/auth/login" -Body $doctorAuthBody -StepDescription "Doctor login successful"
$doctorToken = $doctorAuth.accessToken

Write-Host "`n[4/13] Uploading required NIC and pharmacy licence files..." -ForegroundColor Yellow
$patientNicFile = Upload-CapsuleFile -Purpose "NIC" -FileName "patient_nic.png" -Token $patientToken -StepDescription "Uploaded patient NIC document"
$donorNicFile = Upload-CapsuleFile -Purpose "NIC" -FileName "donor_nic.png" -Token $donorToken -StepDescription "Uploaded donor NIC document"
$donorLicenseFile = Upload-CapsuleFile -Purpose "PHARMACY_LICENSE" -FileName "pharmacy_licence.png" -Token $donorToken -StepDescription "Uploaded pharmacy licence document"
$doctorNicFile = Upload-CapsuleFile -Purpose "NIC" -FileName "doctor_nic.png" -Token $doctorToken -StepDescription "Uploaded doctor NIC document"

Write-Host "`n[5/13] Admin login and approving users..." -ForegroundColor Yellow
$adminAuth = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/auth/login" -Body @{
    email    = $AdminEmail
    password = $AdminPassword
} -StepDescription "Administrator login successful"
$adminToken = $adminAuth.accessToken

$appPatient = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/admin/users/$patientId/approve" -Token $adminToken -StepDescription "Admin approved Patient ID $patientId"
$appDonor = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/admin/users/$donorId/approve" -Token $adminToken -StepDescription "Admin approved Donor ID $donorId"
$appDoctor = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/admin/users/$doctorId/approve" -Token $adminToken -StepDescription "Admin approved Doctor ID $doctorId"

Write-Host "`n[6/13] Patient creating a prescription..." -ForegroundColor Yellow
$rxFile = Upload-CapsuleFile -Purpose "PRESCRIPTION" -FileName "prescription_doc.png" -Token $patientToken -StepDescription "Uploaded prescription document"

# Retrieve an active Class A medicine from the catalog
$catalog = Invoke-CapsuleApi -Method "GET" -Path "/api/v1/catalog?handlingClass=A" -Token $patientToken -StepDescription "Retrieved active Class A catalog items"
if ($catalog.content.Count -eq 0) {
    Write-Error "No Class A catalog items found in database."
    exit 1
}
$med = $catalog.content[0]
$catalogId = $med.id
$dosageForm = $med.allowedDosageForms[0]
Write-Host "  Using catalog item: $($med.displayName) ($catalogId), Form: $dosageForm" -ForegroundColor Cyan

$rxBody = @{
    issuedDate = (Get-Date).ToString("yyyy-MM-dd")
    fileIds    = @($rxFile.id)
    items      = @(
        @{
            catalogId     = $catalogId
            dosageForm    = $dosageForm
            strengthValue = 100.0
            strengthUnit  = "mg"
            quantity      = 30
            quantityUnit  = "TABLET"
        }
    )
}
$prescription = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/patient/prescriptions" -Token $patientToken -Body $rxBody -StepDescription "Submitted prescription for $($med.displayName)"
$rxId = $prescription.id
$itemId = $prescription.items[0].id

Write-Host "`n[7/13] Admin approving prescription..." -ForegroundColor Yellow
$appRx = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/admin/prescriptions/$rxId/approve" -Token $adminToken -StepDescription "Admin approved prescription ID $rxId"

Write-Host "`n[8/13] Donor creating listing with medicine photo..." -ForegroundColor Yellow
$photoFile = Upload-CapsuleFile -Purpose "MEDICINE_PHOTO" -FileName "med_pack.png" -Token $donorToken -StepDescription "Uploaded medicine package photo"

$listingBody = @{
    catalogId       = $catalogId
    dosageForm      = $dosageForm
    strengthValue   = 100.0
    strengthUnit    = "mg"
    quantityTotal   = 50
    quantityUnit    = "TABLET"
    expiryDate      = (Get-Date).AddMonths(6).ToString("yyyy-MM-dd")
    listingType     = "DONATE"
    packagingSealed = $true
    photoFileIds    = @($photoFile.id)
}
$listing = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/donor/listings" -Token $donorToken -Body $listingBody -StepDescription "Created listing for $($med.displayName) (total: 50)"
$listingId = $listing.id

Write-Host "`n[9/13] Admin approving listing..." -ForegroundColor Yellow
$appListing = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/admin/listings/$listingId/approve" -Token $adminToken -StepDescription "Admin approved listing ID $listingId"

Write-Host "`n[10/13] Patient requesting smart matches and creating claim..." -ForegroundColor Yellow
$matches = Invoke-CapsuleApi -Method "GET" -Path "/api/v1/patient/prescriptions/$rxId/items/$itemId/matches" -Token $patientToken -StepDescription "Smart matching executed for prescription item"
$matched = $matches | Where-Object { $_.listingId -eq $listingId -or $_.id -eq $listingId }
if (-not $matched) {
    Write-Error "Listing $listingId was not returned in smart matching candidates!"
    exit 1
}
Write-Host "  [OK] Listing verified in smart matches (candidate count: $($matches.Count))" -ForegroundColor Green

$claimBody = @{
    prescriptionItemId = $itemId
    listingId          = $listingId
    quantityRequested  = 20
}
$claim = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/patient/claims" -Token $patientToken -Body $claimBody -StepDescription "Created claim for quantity 20 on listing $listingId"
$claimId = $claim.id

Write-Host "`n[11/13] Admin approving claim and arranging handover..." -ForegroundColor Yellow
$appClaim = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/admin/claims/$claimId/approve" -Token $adminToken -StepDescription "Admin approved claim ID $claimId"

$arrangeBody = @{
    handoverNote = "Collect at Colombo Pharmacy Counter 1 with Reference ID"
}
$arrangedClaim = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/admin/claims/$claimId/arrange-handover" -Token $adminToken -Body $arrangeBody -StepDescription "Admin arranged handover for claim ID $claimId"

Write-Host "`n[12/13] Two-party physical handover confirmations..." -ForegroundColor Yellow
$patientConfirm = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/claims/$claimId/confirm-handover" -Token $patientToken -StepDescription "Patient confirmed physical receipt"
$donorConfirm   = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/claims/$claimId/confirm-handover" -Token $donorToken -StepDescription "Donor confirmed physical handover"

Write-Host "`n[13/13] Asserting final state, inventory adjustments, notifications & zero-PII masking..." -ForegroundColor Yellow

# 1. Claim status COMPLETED
if ($donorConfirm.status -ne "COMPLETED") {
    Write-Error "Expected claim status to be COMPLETED, found: $($donorConfirm.status)"
    exit 1
}
Write-Host "  [OK] Claim status transitioned to COMPLETED" -ForegroundColor Green

# 2. Listing quantities moved
$updatedListing = Invoke-CapsuleApi -Method "GET" -Path "/api/v1/donor/listings/$listingId" -Token $donorToken -StepDescription "Retrieved donor listing inventory"
if ($updatedListing.quantityAvailable -ne 30) {
    Write-Error "Expected quantityAvailable to be 30 (50 total - 20 handed over), found: $($updatedListing.quantityAvailable)"
    exit 1
}
if ($updatedListing.quantityHandedOver -ne 20) {
    Write-Error "Expected quantityHandedOver to be 20, found: $($updatedListing.quantityHandedOver)"
    exit 1
}
Write-Host "  [OK] Listing inventory correctly adjusted: available=30, handedOver=20" -ForegroundColor Green

# 3. Patient notifications exist
$patientNotifs = Invoke-CapsuleApi -Method "GET" -Path "/api/v1/notifications" -Token $patientToken -StepDescription "Retrieved patient notification feed"
if ($patientNotifs.content.Count -eq 0) {
    Write-Error "Patient has zero notifications!"
    exit 1
}
Write-Host "  [OK] Patient notification delivered (count: $($patientNotifs.content.Count))" -ForegroundColor Green

# 4. Donor notifications exist
$donorNotifs = Invoke-CapsuleApi -Method "GET" -Path "/api/v1/notifications" -Token $donorToken -StepDescription "Retrieved donor notification feed"
if ($donorNotifs.content.Count -eq 0) {
    Write-Error "Donor has zero notifications!"
    exit 1
}
Write-Host "  [OK] Donor notification delivered (count: $($donorNotifs.content.Count))" -ForegroundColor Green

# 5. Donor claim view exposes ONLY patient.public_alias with zero patient PII
$donorClaimDetail = Invoke-CapsuleApi -Method "GET" -Path "/api/v1/donor/claims/$claimId" -Token $donorToken -StepDescription "Retrieved donor masked claim detail"
if ([string]::IsNullOrWhiteSpace($donorClaimDetail.patientPublicAlias)) {
    Write-Error "Donor claim view missing patientPublicAlias!"
    exit 1
}
if ($donorClaimDetail.patientPublicAlias -notmatch "^PT-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{6}$") {
    Write-Error "patientPublicAlias does not match expected format PT-XXXXXX: $($donorClaimDetail.patientPublicAlias)"
    exit 1
}
if ($donorClaimDetail.patientEmail -ne $null -or $donorClaimDetail.patientPhone -ne $null -or $donorClaimDetail.patientName -ne $null -or $donorClaimDetail.patientFullName -ne $null) {
    Write-Error "Data leak: Donor claim view exposed real patient PII!"
    exit 1
}
Write-Host "  [OK] Donor response strictly privacy-masked: patientPublicAlias=$($donorClaimDetail.patientPublicAlias), zero PII leaked" -ForegroundColor Green

if ($SaveExamples) {
    Write-Host "`n[EXTRA] -SaveExamples switch active: Saving sanitized request/response pairs to docs/examples/..." -ForegroundColor Magenta

    # 1. register
    Save-SanitizedExample -FileName "register-request.json" -Data $patientRegBody
    Save-SanitizedExample -FileName "register-response.json" -Data $patientReg

    # 2. login
    Save-SanitizedExample -FileName "login-request.json" -Data $patientAuthBody
    Save-SanitizedExample -FileName "login-response.json" -Data $patientAuth

    # 3. refresh
    $refreshReqBody = @{ refreshToken = $patientAuth.refreshToken }
    $refreshRes = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/auth/refresh" -Body $refreshReqBody -StepDescription "Executed token refresh"
    Save-SanitizedExample -FileName "refresh-request.json" -Data $refreshReqBody
    Save-SanitizedExample -FileName "refresh-response.json" -Data $refreshRes

    # 4. logout
    $logoutReqBody = @{ refreshToken = $refreshRes.refreshToken }
    $logoutRes = Invoke-CapsuleApi -Method "POST" -Path "/api/v1/auth/logout" -Body $logoutReqBody -StepDescription "Executed token logout"
    Save-SanitizedExample -FileName "logout-request.json" -Data $logoutReqBody
    Save-SanitizedExample -FileName "logout-response.json" -Data $logoutRes

    # 5. file upload
    Save-SanitizedExample -FileName "file-upload-request.json" -Data @{ purpose = "PRESCRIPTION" }
    Save-SanitizedExample -FileName "file-upload-response.json" -Data $rxFile

    # 6. create prescription
    Save-SanitizedExample -FileName "create-prescription-request.json" -Data $rxBody
    Save-SanitizedExample -FileName "create-prescription-response.json" -Data $prescription

    # 7. matches
    Save-SanitizedExample -FileName "matches-request.json" -Data @{}
    $rawMatches = curl.exe -s -H "Authorization: Bearer $patientToken" "$BaseUrl/api/v1/patient/prescriptions/$rxId/items/$itemId/matches"
    Save-SanitizedExample -FileName "matches-response.json" -Data $rawMatches

    # 8. create listing
    Save-SanitizedExample -FileName "create-listing-request.json" -Data $listingBody
    Save-SanitizedExample -FileName "create-listing-response.json" -Data $listing

    # 9. create claim
    Save-SanitizedExample -FileName "create-claim-request.json" -Data $claimBody
    Save-SanitizedExample -FileName "create-claim-response.json" -Data $claim

    # 10. admin approve claim
    Save-SanitizedExample -FileName "admin-approve-claim-request.json" -Data @{}
    Save-SanitizedExample -FileName "admin-approve-claim-response.json" -Data $appClaim

    # 11. arrange handover
    Save-SanitizedExample -FileName "arrange-handover-request.json" -Data $arrangeBody
    Save-SanitizedExample -FileName "arrange-handover-response.json" -Data $arrangedClaim

    # 12. confirm handover
    Save-SanitizedExample -FileName "confirm-handover-request.json" -Data @{}
    Save-SanitizedExample -FileName "confirm-handover-response.json" -Data $donorConfirm

    # 13. notifications list
    $rawNotifs = curl.exe -s -H "Authorization: Bearer $patientToken" "$BaseUrl/api/v1/notifications"
    Save-SanitizedExample -FileName "notifications-list-response.json" -Data $rawNotifs

    # 14. Error responses (400, 403, 409, 429) triggered against the live running stack
    # 400 Bad Request
    $raw400 = (curl.exe -s -i -H "Content-Type: application/json" -d "{}" "$BaseUrl/api/v1/auth/register" | Out-String)
    $json400 = ($raw400 -split "\r?\n\r?\n", 2)[1]
    Save-SanitizedExample -FileName "error-400.json" -Data $json400

    # 403 Forbidden
    $raw403 = (curl.exe -s -i -H "Authorization: Bearer $patientToken" "$BaseUrl/api/v1/doctor/confirmations" | Out-String)
    $json403 = ($raw403 -split "\r?\n\r?\n", 2)[1]
    Save-SanitizedExample -FileName "error-403.json" -Data $json403

    # 409 Conflict
    $dupBody = @{
        email = $patientEmail
        password = $DemoPassword
        fullName = "Duplicate Patient"
        role = "PATIENT"
        nicNumber = "199099999999"
        district = "Colombo"
        latitude = 6.9
        longitude = 79.8
    } | ConvertTo-Json -Compress
    $raw409 = ($dupBody | curl.exe -s -i -H "Content-Type: application/json" -d "@-" "$BaseUrl/api/v1/auth/register" | Out-String)
    $json409 = ($raw409 -split "\r?\n\r?\n", 2)[1]
    Save-SanitizedExample -FileName "error-409.json" -Data $json409

    # 429 Too Many Requests
    Write-Host "  Triggering 429 Too Many Requests against stack..." -ForegroundColor Cyan
    # Uses a dedicated throwaway non-existent email address, NEVER a demo or admin account.
    # Because this email does not exist in the database, failed login attempts are not tracked
    # against any real user record, guaranteeing that running this probe never locks out later logins.
    $throwawayEmail = "probe_429_${ts}@demo.capsule.test"
    $probeBody = @{
        email = $throwawayEmail
        password = "ThrowawayProbePassword123!"
    } | ConvertTo-Json -Compress
    $hit429Json = $null
    $httpCli = [System.Net.Http.HttpClient]::new()
    for ($i = 0; $i -lt 1015; $i++) {
        $c = [System.Net.Http.StringContent]::new($probeBody, [System.Text.Encoding]::UTF8, "application/json")
        $r = $httpCli.PostAsync("$BaseUrl/api/v1/auth/login", $c).Result
        if ([int]$r.StatusCode -eq 429) {
            $hit429Json = $r.Content.ReadAsStringAsync().Result
            break
        }
    }
    if ($hit429Json) {
        Save-SanitizedExample -FileName "error-429.json" -Data $hit429Json
    } else {
        Write-Error "Failed to trigger 429 Too Many Requests!"
    }

    Write-Host "`nAll 14 sanitized request/response pairs saved to docs/examples/." -ForegroundColor Green
}

Write-Host "`n==========================================================" -ForegroundColor Green
Write-Host " CAPSULE End-to-End Smoke Test Completed Successfully! " -ForegroundColor Green
Write-Host " All 13 workflow stages and security invariants passed." -ForegroundColor Green
Write-Host "==========================================================" -ForegroundColor Green
exit 0
