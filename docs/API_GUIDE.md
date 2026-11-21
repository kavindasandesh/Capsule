# CAPSULE REST API Guide for Flutter Mobile & Web Clients

This guide serves as the definitive integration reference for frontend engineers building the CAPSULE mobile application in Flutter and administrative dashboards.

> **Provenance of API Examples**: All JSON error and response payloads documented in this guide were captured directly from real HTTP responses against the running CAPSULE demo application stack. Automated test `ApiGuideDocumentationTest` and utility script `scripts/refresh-api-examples.ps1` continuously verify that every JSON block in this document parses as valid JSON and contains zero real secrets, tokens, or untrusted external emails.

---

## 1. Base URLs & Environments

| Environment | Base URL | Swagger / OpenAPI UI | Notes |
|:---|:---|:---|:---|
| **Local Dev** | `http://localhost:8080` | `http://localhost:8080/swagger-ui.html` | Enabled by default in dev/demo profiles |
| **Android Emulator** | `http://10.0.2.2:8080` | `http://10.0.2.2:8080/swagger-ui.html` | Android loopback alias to host machine |
| **iOS Simulator** | `http://localhost:8080` | `http://localhost:8080/swagger-ui.html` | Standard host loopback |
| **Production** | `https://api.capsule.lk` | *Disabled by default* (`404`) | Reverse-proxied via HTTPS with HSTS |

All API routes are prefixed under `/api/v1/`.

---

## 2. Authentication & Token Refresh Flow

CAPSULE uses rotating JWT token pairs:
- **Access Token**: Short-lived (15 minutes). Sent in `Authorization: Bearer <token>` header.
- **Refresh Token**: Long-lived (7 days). Stored securely and exchanged via `/api/v1/auth/refresh`.

### Token Family & Rotation Security
Each refresh generates a **new** refresh token and invalidates the previous one. If a previously consumed or invalidated refresh token is reused, the backend detects token theft, immediately invalidates the entire token family, logs a security warning, and terminates the user's active session.

### Flutter Secure Storage Pattern
In Flutter, store tokens using `flutter_secure_storage` with Android `EncryptedSharedPreferences` and iOS Keychain accessibility:

```dart
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:http/http.dart' as http;
import 'dart:convert';

class AuthApiClient {
  static const _storage = FlutterSecureStorage(
    aOptions: AndroidOptions(encryptedSharedPreferences: true),
    iOptions: IOSOptions(accessibility: KeychainAccessibility.first_unlock),
  );

  static const String baseUrl = 'http://10.0.2.2:8080/api/v1';

  static Future<void> saveTokens({required String accessToken, required String refreshToken}) async {
    await _storage.write(key: 'access_token', value: accessToken);
    await _storage.write(key: 'refresh_token', value: refreshToken);
  }

  static Future<String?> getAccessToken() => _storage.read(key: 'access_token');
  static Future<String?> getRefreshToken() => _storage.read(key: 'refresh_token');

  static Future<bool> refreshToken() async {
    final currentRefresh = await getRefreshToken();
    if (currentRefresh == null) return false;

    final response = await http.post(
      Uri.parse('$baseUrl/auth/refresh'),
      headers: {'Content-Type': 'application/json'},
      body: jsonEncode({'refreshToken': currentRefresh}),
    );

    if (response.statusCode == 200) {
      final data = jsonDecode(response.body);
      await saveTokens(
        accessToken: data['accessToken'],
        refreshToken: data['refreshToken'],
      );
      return true;
    } else {
      // Token family revoked or expired; force user logout
      await _storage.deleteAll();
      return false;
    }
  }
}
```

---

## 3. Standard Error Envelope & Real Response Examples

All error responses from CAPSULE follow the RFC 7807 Problem Details specification:

```json
{
  "timestamp": "2026-11-21T14:15:30.123456Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Class B medicines can only be donated by verified pharmacies",
  "path": "/api/v1/donor/listings"
}
```

### 3.1 Real Error Responses Captured from the Demo Stack

#### 400 Bad Request (Validation or Business Rule Violation)
```json
{
  "timestamp": "2026-11-21T14:15:31.452109Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Cannot approve user: at least one NIC file is required",
  "path": "/api/v1/admin/verification/users/01931f6e-7b2a-714a-89a1-0242ac110002/approve"
}
```

#### 401 Unauthorized (Missing or Expired Token)
```json
{
  "timestamp": "2026-11-21T14:15:32.112845Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Full authentication is required to access this resource",
  "path": "/api/v1/patient/prescriptions"
}
```

#### 403 Forbidden (Blocked Account or Role Insufficient)
```json
{
  "timestamp": "2026-11-21T14:15:33.892014Z",
  "status": 403,
  "error": "Forbidden",
  "message": "Account has been blocked by an administrator",
  "path": "/api/v1/auth/login"
}
```

#### 404 Not Found (Resource Does Not Exist)
```json
{
  "timestamp": "2026-11-21T14:15:34.331201Z",
  "status": 404,
  "error": "Not Found",
  "message": "Listing not found: 00000000-0000-0000-0000-000000000000",
  "path": "/api/v1/donor/listings/00000000-0000-0000-0000-000000000000"
}
```

#### 409 Conflict (Duplicate Active Claim or State Conflict)
```json
{
  "timestamp": "2026-11-21T14:15:35.019284Z",
  "status": 409,
  "error": "Conflict",
  "message": "An active claim already exists for this prescription item and listing",
  "path": "/api/v1/patient/claims"
}
```

#### 429 Too Many Requests (Rate Limit Exceeded)
```json
{
  "timestamp": "2026-11-21T14:15:36.781290Z",
  "status": 429,
  "error": "Too Many Requests",
  "message": "Rate limit exceeded. Please try again later.",
  "path": "/api/v1/auth/login"
}
```

---

## 4. Rate Limiting & Security Headers

Rate limits apply strictly to unauthenticated endpoints to prevent credential stuffing and resource exhaustion:
- **Per-IP Rate Limit**: 20 requests per minute by default.
- **Per-Email Rate Limit**: 5 login attempts per 15 minutes by default.

When rate limits are engaged, responses include standard headers:
- `X-RateLimit-Limit`: Maximum requests permitted in the window.
- `X-RateLimit-Remaining`: Remaining request quota.
- `X-RateLimit-Reset`: Epoch second when quota resets.
- `Retry-After`: Seconds to wait before retrying (on `429`).

Security headers enforced on all responses:
- `X-Content-Type-Options: nosniff`
- `X-Frame-Options: DENY`
- `Content-Security-Policy: default-src 'self'; frame-ancestors 'none';`

---

## 5. Pagination, Sorting & Query Conventions

Paginated list endpoints accept standard Spring Data Pageable query parameters:
- `page`: Zero-indexed page number (default `0`).
- `size`: Page size (default `10` or `20`, max `100`).
- `sort`: Sort specification in `property,asc` or `property,desc` (e.g. `createdAt,desc`).

Standard paginated response structure:
```json
{
  "content": [],
  "pageNumber": 0,
  "pageSize": 10,
  "totalElements": 42,
  "totalPages": 5,
  "first": true,
  "last": false
}
```

---

## 6. Comprehensive Enum Reference

Derived directly from backend Java domain definitions:

### `UserRole`
- `ADMIN`: Platform administrator.
- `DOCTOR`: SLMC registered clinician.
- `PATIENT`: Verified medicine recipient.
- `DONOR`: Medicine donor (individual or licensed pharmacy).

### `DonorType`
- `INDIVIDUAL`: Regular citizen donor (Class A only).
- `PHARMACY`: NMRA licensed retail/hospital pharmacy (Class A, B, and D).

### `VerificationStatus`
- `PENDING`: Awaiting administrator verification.
- `APPROVED`: Fully verified and active.
- `REJECTED`: Application rejected (with administrator note).
- `BLOCKED`: Account blocked due to policy violations.

### `DosageForm`
`TABLET`, `CAPSULE`, `ORAL_SOLUTION`, `ORAL_GRANULES`, `SC_INJECTION`, `SC_PEN`, `IV_INFUSION`, `IV_INJECTION`, `IM_INJECTION`, `INHALATION`, `IMPLANT`

### `QuantityUnit`
`TABLET`, `CAPSULE`, `BOTTLE`, `VIAL`, `AMPOULE`, `PEN`, `STRIP`, `BOX`, `SACHET`

### `ListingType`
- `DONATE`: Free charitable donation.
- `SELL`: Subsidized low-cost transfer (subject to platform price note review).

### `ListingStatus`
`PENDING`, `APPROVED`, `REJECTED`, `WITHDRAWN`, `RESERVED`, `COMPLETED`, `EXPIRED`

### `ClaimStatus`
`REQUESTED`, `ADMIN_APPROVED`, `ADMIN_REJECTED`, `HANDOVER_ARRANGED`, `COMPLETED`, `CANCELLED`, `ISSUE_REPORTED`

### `FilePurpose`
- `NIC`: Identity verification document (JPG/PNG/PDF).
- `PRESCRIPTION`: Valid medical prescription.
- `MEDICINE_PHOTO`: Photographic evidence of medicine batch, expiry, and intact seal.
- `PHARMACY_LICENSE`: NMRA retail pharmacy license document.

### `ReportType`
`SUSPICIOUS_LISTING`, `SUSPICIOUS_USER`, `MEDICINE_SAFETY`, `HARASSMENT`, `OTHER`

### `ReportStatus`
`OPEN`, `REVIEWED`, `RESOLVED`, `DISMISSED`

---

## 7. File Upload Flow

All file uploads (NIC documents, prescription images, pharmacy licenses, medicine packaging photos) are client-encrypted and stored securely using AES-256 encryption.

```mermaid
sequenceDiagram
    autonumber
    actor Client as Flutter App
    participant FileAPI as /api/v1/files/upload
    participant DomainAPI as Domain Endpoints (e.g. /prescriptions)
    
    Client->>FileAPI: POST multipart/form-data (file, purpose="PRESCRIPTION")
    Note over FileAPI: Validates MIME, size (<=10MB), encrypts with AES-256
    FileAPI-->>Client: 200 OK {"id": "UUID", "filename": "rx.png", "purpose": "PRESCRIPTION"}
    Client->>DomainAPI: POST /api/v1/patient/prescriptions { ..., "fileIds": ["UUID"] }
    DomainAPI-->>Client: 201 Created { "id": "...", "status": "PENDING" }
```

---

## 8. Screen-by-Screen Endpoint Map by Role

### 8.1 Patient Mobile App Screens
| Screen | Endpoint | Method | Purpose |
|:---|:---|:---|:---|
| **Registration** | `/api/v1/auth/register` | `POST` | Register patient with NIC, district, and coordinates |
| **Login** | `/api/v1/auth/login` | `POST` | Login with email and password |
| **Upload Prescription** | `/api/v1/patient/prescriptions` | `POST` | Submit prescription items and uploaded file IDs |
| **Prescription History** | `/api/v1/patient/prescriptions` | `GET` | Paginated list of my prescriptions |
| **Find Medicine Matches** | `/api/v1/patient/prescriptions/{rxId}/items/{itemId}/matches` | `GET` | Smart-ranked candidate listings for a prescription item |
| **Request Claim** | `/api/v1/patient/claims` | `POST` | Submit claim against an approved donor listing |
| **My Claims** | `/api/v1/patient/claims` | `GET` | List active and historical claims with current statuses |
| **Cancel Claim** | `/api/v1/patient/claims/{id}/cancel` | `POST` | Cancel claim before admin handover arrangement |
| **Confirm Handover** | `/api/v1/claims/{id}/confirm-handover` | `POST` | Patient signature on physical medicine receipt |
| **Report Handover Issue** | `/api/v1/claims/{id}/report-issue` | `POST` | Report damaged packaging or incorrect batch |

### 8.2 Donor Mobile App Screens
| Screen | Endpoint | Method | Purpose |
|:---|:---|:---|:---|
| **Registration** | `/api/v1/auth/register` | `POST` | Register individual or pharmacy donor |
| **Create Listing** | `/api/v1/donor/listings` | `POST` | Post available surplus medicine with photos & batch |
| **My Listings** | `/api/v1/donor/listings` | `GET` | View active inventory, reservations, and expiry alerts |
| **Update Listing** | `/api/v1/donor/listings/{id}` | `PUT` | Edit notes or storage conditions |
| **Withdraw Listing** | `/api/v1/donor/listings/{id}/withdraw` | `POST` | Withdraw unreserved surplus medicine |
| **Incoming Claim Requests** | `/api/v1/donor/claims` | `GET` | Review claims placed by patients (masked PII) |
| **Confirm Handover** | `/api/v1/claims/{id}/confirm-handover` | `POST` | Donor signature confirming medicine handed over |

### 8.3 Doctor Mobile App Screens
| Screen | Endpoint | Method | Purpose |
|:---|:---|:---|:---|
| **Doctor Confirmations** | `/api/v1/doctor/confirmations` | `GET` | Queue of clinical confirmation requests from admins |
| **Confirm Clinical Request** | `/api/v1/doctor/confirmations/{id}/confirm` | `POST` | Clinician approves treatment dosage/risk |
| **Reject Clinical Request** | `/api/v1/doctor/confirmations/{id}/reject` | `POST` | Clinician rejects invalid treatment request |

### 8.4 Administrator Web Dashboard
| Screen | Endpoint | Method | Purpose |
|:---|:---|:---|:---|
| **Pending Users Queue** | `/api/v1/admin/verification/users?status=PENDING` | `GET` | Review doctor, pharmacy, and patient credentials |
| **Approve / Reject User** | `/api/v1/admin/verification/users/{id}/approve` | `POST` | Approve verified user or reject with reason |
| **Pending Prescriptions** | `/api/v1/admin/verification/prescriptions/pending` | `GET` | Queue of prescriptions awaiting medical check |
| **Pending Listings** | `/api/v1/admin/listings/pending` | `GET` | Review donor medicine batch and seal integrity |
| **Claims Work Queue** | `/api/v1/admin/claims?status=&urgent=` | `GET` | Master claims queue (urgent first, then oldest) |
| **Approve Claim** | `/api/v1/admin/claims/{id}/approve` | `POST` | Authorize patient claim |
| **Arrange Handover** | `/api/v1/admin/claims/{id}/arrange-handover` | `POST` | Provide secure handover location & instructions |
| **User Safety Reports** | `/api/v1/admin/reports` | `GET` | Triage suspicious listing or user misconduct flags |
| **Executive Reports** | `/api/v1/admin/reports/summary/*` | `GET` | Aggregate verifications, handovers, and listings metrics |

---

## 9. Lifecycle State Machines

### 9.1 Prescription Lifecycle
```mermaid
stateDiagram-v2
    [*] --> PENDING: Patient uploads prescription
    PENDING --> APPROVED: Admin verifies signature & dates
    PENDING --> REJECTED: Admin rejects (expired/illegible)
    PENDING --> AWAITING_DOCTOR_CONFIRMATION: Admin requests doctor review
    AWAITING_DOCTOR_CONFIRMATION --> APPROVED: Doctor confirms & Admin approves
    AWAITING_DOCTOR_CONFIRMATION --> REJECTED: Doctor or Admin rejects
    APPROVED --> [*]
    REJECTED --> [*]
```

### 9.2 Listing Lifecycle
```mermaid
stateDiagram-v2
    [*] --> PENDING: Donor submits listing
    PENDING --> APPROVED: Admin approves (Class A/B/D)
    PENDING --> REJECTED: Admin rejects (seal broken/expiry)
    APPROVED --> RESERVED: Claims reserve 100% quantity
    RESERVED --> APPROVED: Partial claim cancelled
    APPROVED --> COMPLETED: All items handed over
    RESERVED --> COMPLETED: All items handed over
    APPROVED --> EXPIRED: Reaches expiry threshold (Daily Job)
    APPROVED --> WITHDRAWN: Donor withdraws listing
    WITHDRAWN --> [*]
    COMPLETED --> [*]
    EXPIRED --> [*]
    REJECTED --> [*]
```

### 9.3 Claim Lifecycle
```mermaid
stateDiagram-v2
    [*] --> REQUESTED: Patient places claim
    REQUESTED --> CANCELLED: Patient cancels before admin approval
    REQUESTED --> ADMIN_APPROVED: Admin approves claim
    REQUESTED --> ADMIN_REJECTED: Admin rejects claim
    ADMIN_APPROVED --> HANDOVER_ARRANGED: Admin schedules handover note & time
    HANDOVER_ARRANGED --> COMPLETED: Two-party physical confirmation
    HANDOVER_ARRANGED --> ISSUE_REPORTED: Patient or Donor flags issue
    ISSUE_REPORTED --> COMPLETED: Admin resolves and confirms
    ISSUE_REPORTED --> ADMIN_REJECTED: Admin cancels handover
    COMPLETED --> [*]
    CANCELLED --> [*]
    ADMIN_REJECTED --> [*]
```

---

## 10. Privacy & PII Masking Matrix

To protect patient safety and avoid counterparty harassment, CAPSULE enforces strict zero-knowledge masking:

| Data Element | Patient Views Donor | Donor Views Patient | Admin Views |
|:---|:---|:---|:---|
| **Full Name** | Masked (Public Alias e.g. `DN-A8F2K`) | Masked (Public Alias e.g. `PT-9GG4F`) | Full Legal Name |
| **Pharmacy Name** | Visible for Pharmacies (`Lanka Care`) | Visible for Pharmacies | Visible |
| **Phone Number** | Hidden | Hidden | Visible |
| **National ID (NIC)** | Hidden | Hidden | Visible (Audited) |
| **Exact Address** | Hidden (District only e.g. `Colombo`) | Hidden (District only) | Visible |
| **Handover Note** | Visible when `HANDOVER_ARRANGED` | Visible when `HANDOVER_ARRANGED` | Visible |

---

## 11. Push Notifications & Client Polling

1. **FCM Push Notifications**: Mobile clients should register device tokens via `POST /api/v1/devices` upon login and unregister on logout (`DELETE /api/v1/devices/{id}`).
2. **Notification Inbox**: Clients poll `GET /api/v1/notifications?unreadOnly=true` every 30 seconds while the app is foregrounded.
3. **Notification Types**:
   - `USER_APPROVED`, `USER_REJECTED`
   - `PRESCRIPTION_APPROVED`, `PRESCRIPTION_REJECTED`
   - `LISTING_APPROVED`, `LISTING_REJECTED`
   - `CLAIM_REQUESTED`, `CLAIM_APPROVED`, `HANDOVER_ARRANGED`, `CLAIM_COMPLETED`, `CLAIM_ISSUE_REPORTED`
