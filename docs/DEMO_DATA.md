# CAPSULE Demo Environment & Test Dataset

This document details the deterministic demo dataset packaged with CAPSULE (`--spring.profiles.active=demo`) and provides a structured 10-minute demonstration walkthrough for project evaluators and Flutter client engineers.

> [!IMPORTANT]
> In accordance with zero-trust security guidelines, **no passwords or plaintext secrets are stored in this document or in source code**.
> When running the demo environment, set the password via the `DEMO_PASSWORD` environment variable (minimum 12 characters). All demo accounts share this password in demo profile for straightforward evaluation.

---

## 1. Demo User Accounts Table

| Email | Role | Verification Status | District | Key Attributes / Demonstration Target |
|:---|:---|:---|:---|:---|
| `admin@capsule.lk` | `ADMIN` | `APPROVED` | Colombo | System administrator account; verification approvals, audit logs, and claim administration. |
| `doctor1@demo.capsule.test` | `DOCTOR` | `APPROVED` | Colombo | Verified clinician (`SLMC-12345`); target for doctor confirmation workflows. |
| `doctor2@demo.capsule.test` | `DOCTOR` | `APPROVED` | Kandy | Verified clinician (`SLMC-67890`); regional clinician verification. |
| `doctor.pending@demo.capsule.test` | `DOCTOR` | `PENDING` | Galle | Pending clinician verification demonstration (`SLMC-99999`). |
| `patient1@demo.capsule.test` | `PATIENT` | `APPROVED` | Colombo | Primary demo patient; holds approved prescription with combination CVD medicine, matches listings, initiates claims. |
| `patient2@demo.capsule.test` | `PATIENT` | `APPROVED` | Kandy | Regional patient (Kandy) with pending prescription upload. |
| `patient3@demo.capsule.test` | `PATIENT` | `APPROVED` | Galle | Southern province patient; holds rejected prescription demonstrating rejection feedback. |
| `patient4@demo.capsule.test` | `PATIENT` | `APPROVED` | Jaffna | Northern province patient; demonstrates geographic matching radius. |
| `patient.pending@demo.capsule.test` | `PATIENT` | `PENDING` | Colombo | Unverified patient demonstrating verification gate on prescription upload. |
| `patient.rejected@demo.capsule.test` | `PATIENT` | `REJECTED` | Colombo | Rejected verification demonstration ("NIC document image blurred and unreadable"). |
| `donor1.ind@demo.capsule.test` | `DONOR` (INDIVIDUAL) | `APPROVED` | Colombo | Individual donor with approved Class A (Rivaroxaban) listing and near-expiry listing. |
| `donor2.ind@demo.capsule.test` | `DONOR` (INDIVIDUAL) | `APPROVED` | Kandy | Individual donor with combination Sacubitril/valsartan and reserved listing. |
| `donor3.ind@demo.capsule.test` | `DONOR` (INDIVIDUAL) | `APPROVED` | Galle | Individual donor with pending listing and fully completed handover listing. |
| `pharmacy1@demo.capsule.test` | `DONOR` (PHARMACY) | `APPROVED` | Colombo | Lanka Care Pharmacy (`NMRA/LIC/2026/01`); approved Class B (Semaglutide SC pen). |
| `pharmacy2@demo.capsule.test` | `DONOR` (PHARMACY) | `APPROVED` | Kandy | Hill Country Pharmacy (`NMRA/LIC/2026/02`); approved Class D (Bosentan) with special-risk verification. |
| `donor.blocked@demo.capsule.test` | `DONOR` (INDIVIDUAL) | `BLOCKED` | Colombo | Blocked account demonstration ("Repeated non-delivery of promised donation"); login attempts rejected with 403. |

---

## 2. Seeded Domain Resources

### Prescriptions (4 total)
1. **Patient 1 Approved (`APPROVED`)**: Urgent prescription with 2 items:
   - Item 1: Rivaroxaban 10mg Tablets (30 tablets, CVD-04).
   - Item 2: Sacubitril/valsartan 24mg/26mg Tablets (60 tablets, CVD-01 combination).
2. **Patient 2 Pending (`PENDING`)**: Rivaroxaban 10mg Tablets (30 tablets).
3. **Patient 3 Rejected (`REJECTED`)**: Rivaroxaban 10mg Tablets (20 tablets, Reason: "Prescription expired or signature illegible").
4. **Patient 1 Doctor Confirmation (`AWAITING_DOCTOR_CONFIRMATION`)**: Bosentan 62.5mg Tablets (30 tablets), targeting `doctor1@demo.capsule.test`.

### Listings (9 total)
1. **Listing 1 (`APPROVED`)**: Rivaroxaban 10mg (Batch `BAT-RIV-01`, 100 units total, sealed, Colombo) by `donor1.ind`.
2. **Listing 2 (`APPROVED`)**: Semaglutide 1mg SC Pen (Batch `BAT-SEM-01`, Class B Pharmacy-only, 10 pens, Colombo) by `pharmacy1`.
3. **Listing 3 (`APPROVED`)**: Bosentan 62.5mg (Batch `BAT-BOS-01`, Class D Special-Risk Verified, 50 units, Kandy) by `pharmacy2`.
4. **Listing 4 (`APPROVED`)**: Sacubitril/valsartan 24mg/26mg (Batch `BAT-SAC-01`, 120 units total, sealed, Kandy) by `donor2.ind`.
5. **Listing 5 (`PENDING`)**: Rivaroxaban 10mg (30 units, Galle) by `donor3.ind` awaiting admin review.
6. **Listing 6 (`REJECTED`)**: Rivaroxaban 10mg (20 units, Reason: "Packaging seal compromised") by `donor1.ind`.
7. **Listing 7 (`APPROVED`)**: Rivaroxaban 10mg (Batch `BAT-RIV-EXP`, 40 units, expiring in 30 days) demonstrating FEFO priority.
8. **Listing 8 (`RESERVED`)**: Rivaroxaban 10mg (10 units, all 10 reserved by active claims) by `donor2.ind`.
9. **Listing 9 (`COMPLETED`)**: Rivaroxaban 10mg (15 units, all claimed and successfully handed over) by `donor3.ind`.

### Claims (8 total, covering all 7 lifecycle statuses)
1. `REQUESTED`: Patient 1 requested 5 units from Listing 1.
2. `ADMIN_APPROVED`: Patient 1 claimed 5 units from Listing 1, approved by Admin.
3. `HANDOVER_ARRANGED`: Patient 1 claimed 5 units from Listing 1; Admin scheduled collection at Community Center Counter A.
4. `COMPLETED`: Patient 1 claimed 15 units from Listing 9; two-party handover confirmed by Patient 1 and Donor 3.
5. `CANCELLED`: Patient 1 claimed 2 units from Listing 1, then cancelled prior to admin approval.
6. `ISSUE_REPORTED`: Patient 1 claimed 5 units from Listing 1, arranged handover, then flagged compromised packaging.
7. `ADMIN_REJECTED`: Patient 1 claimed 5 units from Listing 1, rejected by Admin for routing constraints.
8. Additional Admin Reservation claim: 10 units on Listing 8 transitioning it to `RESERVED`.

### User Reports (1 total)
- **Report 1 (`OPEN`)**: Submitted by `patient1@demo.capsule.test` flagging `SUSPICIOUS_LISTING` on Listing 1 regarding packaging batch text misalignment.

---

## 3. 10-Minute End-to-End Demo Script

### Phase 1: Environment Initialization (Minute 0 - 1)
1. Reset the demo environment using PowerShell:
   ```powershell
   $env:DEMO_PASSWORD = "<your-demo-password-min-12-chars>"
   .\scripts\demo-reset.ps1
   ```
2. Verify system health at `http://localhost:8080/actuator/health` -> returns `{"status":"UP"}`.

---

### Phase 2: Patient Experience & Smart Matching (Minute 1 - 4)
1. **Login as Patient**:
   - `POST /api/v1/auth/login` with `{"email":"patient1@demo.capsule.test", "password":"$env:DEMO_PASSWORD"}`.
   - Inspect token response: contains `accessToken` (15m expiry) and `refreshToken` (7d expiry).
2. **Review Verified Prescriptions**:
   - `GET /api/v1/patient/prescriptions` -> Observe approved prescription with Rivaroxaban and Sacubitril/valsartan.
3. **Execute Smart Matching**:
   - `GET /api/v1/patient/prescriptions/{rxId}/items/{itemId}/matches`
   - Observe algorithm output:
     - Exact dosage and form compatibility verified.
     - Listings sorted by coverage, geographic proximity (Haversine formula), and FEFO expiry date.
     - **Strict Zero-PII Guarantee**: Donor names, exact addresses, and contact numbers are stripped; only masked alias or pharmacy name and district are visible.
4. **Initiate Claim**:
   - `POST /api/v1/patient/claims` with `{"prescriptionItemId":"...", "listingId":"...", "quantity":5}`.
   - Status: `REQUESTED`. Quantity is reserved in `quantity_reserved`.

---

### Phase 3: Administrator Workflow & Oversight (Minute 4 - 7)
1. **Login as Administrator**:
   - `POST /api/v1/auth/login` with `{"email":"admin@capsule.lk", "password":"$env:ADMIN_PASSWORD"}`.
2. **Inspect Pending Queues**:
   - `GET /api/v1/admin/verification/users?status=PENDING` -> observe `doctor.pending` and `patient.pending`.
   - `GET /api/v1/admin/claims?status=REQUESTED` -> observe Patient 1's newly submitted claim and existing seeded queue.
3. **Approve Claim and Arrange Handover**:
   - `POST /api/v1/admin/claims/{claimId}/approve` with `{"note":"Approved for patient handover"}`.
   - `POST /api/v1/admin/claims/{claimId}/arrange-handover` with `{"handoverNote":"Collect at Colombo General Dispensary Counter 4"}`.
   - Status transitions to `HANDOVER_ARRANGED`. Handover details become visible to Patient 1 and Donor 1 only.
4. **Review Flagged Safety Reports**:
   - `GET /api/v1/admin/reports` -> review open report on Listing 1.

---

### Phase 4: Donor Experience & Handover Confirmation (Minute 7 - 9)
1. **Login as Donor**:
   - `POST /api/v1/auth/login` with `{"email":"donor1.ind@demo.capsule.test", "password":"$env:DEMO_PASSWORD"}`.
2. **View Active Listings & Handover Instructions**:
   - `GET /api/v1/donor/listings` -> observe inventory and active reservations.
   - `GET /api/v1/donor/claims` -> observe arranged handover claim with admin instructions.
3. **Two-Party Handover Confirmation**:
   - Donor confirms: `POST /api/v1/donor/claims/{claimId}/confirm-handover`.
   - Patient confirms: `POST /api/v1/patient/claims/{claimId}/confirm-handover`.
   - System validates both signatures, transitions claim to `COMPLETED`, deducts stock permanently, and records audit trail.

---

### Phase 5: Security Gates & Boundary Enforcement (Minute 9 - 10)
1. **Blocked User Enforcement**:
   - `POST /api/v1/auth/login` with `{"email":"donor.blocked@demo.capsule.test", "password":"$env:DEMO_PASSWORD"}` -> Returns `403 Forbidden` (`AccountBlockedException`).
2. **Role-Based Access Enforcement**:
   - Attempting to access `/api/v1/admin/*` using Patient token -> Returns `403 Forbidden`.
3. **Class B Pharmacy Constraint**:
   - Individual donor attempting to list Semaglutide (Class B) -> Returns `400 Bad Request` ("Class B medicines can only be donated by verified pharmacies").
