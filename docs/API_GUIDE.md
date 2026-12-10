# CAPSULE — API Guide & Integration Playbook

This document provides end-to-end integration documentation for client applications (mobile Flutter app, web frontends). All examples are captured directly from real HTTP interactions against the live demo stack via `scripts/smoke-test.ps1 -SaveExamples` and verified by automated integration tests.

---

## 1. Authentication & Session Management

### 1.1 User Registration (`POST /api/v1/auth/register`)
Registers a new user account. Role must be `PATIENT`, `DONOR`, or `DOCTOR`. Admin users cannot self-register.

**Request:**
```json
{
    "fullName":  "Smoke Patient 1795349193666",
    "district":  "Colombo",
    "latitude":  6.9271,
    "password": "<password>",
    "nicNumber":  "199063287016",
    "role":  "PATIENT",
    "longitude":  79.8612,
    "email":  "patient1@demo.capsule.test"
}
```

**Response (HTTP 200 OK):**
```json
{
    "id":  "6954f53c-5420-4482-a4c2-17aa73dddbb5",
    "email":  "patient1@demo.capsule.test",
    "fullName":  "Smoke Patient 1795349193666",
    "role":  "PATIENT",
    "district":  "Colombo",
    "latitude":  6.9271,
    "longitude":  79.8612,
    "verificationStatus":  "PENDING",
    "publicAlias":  "PT-UKCSBN",
    "createdAt":  "2026-11-22T12:06:33.944842686Z",
    "resubmissionCount":  0
}
```

### 1.2 User Login (`POST /api/v1/auth/login`)
Authenticates email and password. Returns JWT access token (15-min expiry) and refresh token (7-day rotating family).

**Request:**
```json
{
    "password": "<password>",
    "email":  "patient1@demo.capsule.test"
}
```

**Response (HTTP 200 OK):**
```json
{
    "accessToken": "<access-token>",
    "refreshToken": "<access-token>",
    "tokenType":  "Bearer",
    "expiresIn":  900,
    "user":  {
                 "id":  "6954f53c-5420-4482-a4c2-17aa73dddbb5",
                 "email":  "patient1@demo.capsule.test",
                 "fullName":  "Smoke Patient 1795349193666",
                 "role":  "PATIENT",
                 "district":  "Colombo",
                 "latitude":  6.9271000,
                 "longitude":  79.8612000,
                 "verificationStatus":  "PENDING",
                 "publicAlias":  "PT-UKCSBN",
                 "createdAt":  "2026-11-22T12:06:33.944843Z",
                 "resubmissionCount":  0
             }
}
```

### 1.3 Refresh Access Token (`POST /api/v1/auth/refresh`)
Exchanges a valid refresh token for a newly issued token pair. Reusing an old refresh token invalidates the entire token family.

**Request:**
```json
{
    "refreshToken": "<access-token>"
}
```

**Response (HTTP 200 OK):**
```json
{
    "accessToken": "<access-token>",
    "refreshToken": "<access-token>",
    "tokenType":  "Bearer",
    "expiresIn":  900,
    "user":  {
                 "id":  "6954f53c-5420-4482-a4c2-17aa73dddbb5",
                 "email":  "patient1@demo.capsule.test",
                 "fullName":  "Smoke Patient 1795349193666",
                 "role":  "PATIENT",
                 "district":  "Colombo",
                 "latitude":  6.9271000,
                 "longitude":  79.8612000,
                 "verificationStatus":  "APPROVED",
                 "publicAlias":  "PT-UKCSBN",
                 "createdAt":  "2026-11-22T12:06:33.944843Z",
                 "resubmissionCount":  0
             }
}
```

### 1.4 Logout / Revoke Token (`POST /api/v1/auth/logout`)
Revokes the specified refresh token and terminates the active session.

**Request:**
```json
{
    "refreshToken": "<access-token>"
}
```

**Response (HTTP 200 OK):**
```json
{
    "message":  "Successfully logged out"
}
```

---

## 2. Error Response Reference

The API returns consistent error envelopes across all endpoints:

### 2.1 HTTP 400 Bad Request
```json
{"timestamp":"2026-11-22T12:06:35.929981518Z","status":400,"error":"Bad Request","message":"Validation failed for input data","path":"/api/v1/auth/register","validationErrors":{"password": "<password>","role":"Role is required (PATIENT, DONOR, or DOCTOR)","fullName":"Full name is required","email":"Email is required"}}
```

### 2.2 HTTP 403 Forbidden
```json
{"timestamp":"2026-11-22T12:06:35.974108617Z","status":403,"error":"Forbidden","message":"Access denied: insufficient permissions to access this resource","path":"/api/v1/doctor/confirmations"}
```

### 2.3 HTTP 409 Conflict
```json
{"timestamp":"2026-11-22T12:06:36.014333404Z","status":409,"error":"Conflict","message":"Email is already registered: patient1@demo.capsule.test","path":"/api/v1/auth/register"}
```

### 2.4 HTTP 429 Too Many Requests (Rate Limiting)
```json
{"timestamp":"2026-11-22T12:07:22.100322306Z","status":429,"error":"Too Many Requests","message":"Rate limit exceeded for IP. Please retry after 14 seconds.","path":"/api/v1/auth/refresh"}
```

---

## 3. File Uploads (Encrypted Storage)

### 3.1 Upload Verification Document (`POST /api/v1/files`)
Accepts multipart/form-data. Allowed purposes: `NIC`, `PHARMACY_LICENSE`, `PRESCRIPTION`, `MEDICINE_PHOTO`. All files encrypted at rest.

**Request Metadata:**
```json
{
    "purpose":  "PRESCRIPTION"
}
```

**Response (HTTP 200 OK):**
```json
{
    "id":  "71ccfec6-f802-4fd1-8c27-c037009e5d76",
    "purpose":  "PRESCRIPTION",
    "originalName":  "prescription_doc.png",
    "contentType":  "image/png",
    "sizeBytes":  67,
    "createdAt":  "2026-11-22T12:06:34.844750848Z"
}
```

---

## 4. Medicine Donations, Prescriptions, Matching, and Handover Lifecycle

### 4.1 Patient Prescription Creation (`POST /api/v1/patient/prescriptions`)
Uploads patient prescription with item details.

**Request:**
```json
{
    "fileIds":  [
                    "71ccfec6-f802-4fd1-8c27-c037009e5d76"
                ],
    "items":  [
                  {
                      "strengthValue":  100,
                      "strengthUnit":  "mg",
                      "quantityUnit":  "TABLET",
                      "quantity":  30,
                      "dosageForm":  "TABLET",
                      "catalogId":  "4469851a-b463-4fe0-826a-33bcf105c14f"
                  }
              ],
    "issuedDate":  "2026-11-22"
}
```

**Response (HTTP 200 OK):**
```json
{
    "id":  "3fff77a9-55fd-4d7a-ba06-b3bfee9bead9",
    "patientId":  "6954f53c-5420-4482-a4c2-17aa73dddbb5",
    "status":  "PENDING",
    "rejectionReason":  null,
    "issuedDate":  "2026-11-22",
    "validUntil":  "2027-05-21",
    "urgent":  false,
    "verifiedBy":  null,
    "verifiedAt":  null,
    "fileIds":  [
                    "71ccfec6-f802-4fd1-8c27-c037009e5d76"
                ],
    "items":  [
                  {
                      "id":  "e2254d45-ef87-4b67-99d0-8d4217f8a6e5",
                      "catalogId":  "4469851a-b463-4fe0-826a-33bcf105c14f",
                      "genericName":  "palbociclib",
                      "strengthValue":  100.000000,
                      "strengthUnit":  "MG",
                      "strengthLabel":  null,
                      "dosageForm":  "TABLET",
                      "quantity":  30,
                      "quantityUnit":  "TABLET"
                  }
              ],
    "createdAt":  "2026-11-22T12:06:35.048949795Z"
}
```

### 4.2 Donor Listing Creation (`POST /api/v1/donor/listings`)
Creates donation listing with verified medicine catalog reference.

**Request:**
```json
{
    "packagingSealed":  true,
    "photoFileIds":  [
                         "dd9a8208-667a-4e33-8faa-f50f22275767"
                     ],
    "quantityUnit":  "TABLET",
    "strengthUnit":  "mg",
    "expiryDate":  "2027-05-22",
    "dosageForm":  "TABLET",
    "listingType":  "DONATE",
    "catalogId":  "4469851a-b463-4fe0-826a-33bcf105c14f",
    "strengthValue":  100,
    "quantityTotal":  50
}
```

**Response (HTTP 200 OK):**
```json
{
    "id":  "3a4d0b68-c592-4a9e-9e10-4802cbdc6f66",
    "donorId":  "8ec44459-242e-49ef-ae1b-225bda460011",
    "donorType":  "PHARMACY",
    "catalogId":  "4469851a-b463-4fe0-826a-33bcf105c14f",
    "catalogCode":  "ONC-05",
    "medicineName":  "Palbociclib",
    "handlingClass":  "A",
    "nmraStatus":  "UNKNOWN",
    "nmraWarning":  true,
    "strengthValue":  100.000000,
    "strengthUnit":  "MG",
    "strengthLabel":  null,
    "dosageForm":  "TABLET",
    "quantityTotal":  50,
    "quantityReserved":  0,
    "quantityHandedOver":  0,
    "quantityAvailable":  50,
    "quantityUnit":  "TABLET",
    "batchNumber":  null,
    "expiryDate":  "2027-05-22",
    "listingType":  "DONATE",
    "priceNote":  null,
    "packagingSealed":  true,
    "storageNote":  null,
    "status":  "PENDING",
    "rejectionReason":  null,
    "specialRiskVerified":  false,
    "specialRiskVerifiedBy":  null,
    "specialRiskVerifiedAt":  null,
    "verifiedBy":  null,
    "verifiedAt":  null,
    "version":  0,
    "photoFileIds":  [
                         "dd9a8208-667a-4e33-8faa-f50f22275767"
                     ],
    "createdAt":  "2026-11-22T12:06:35.210472037Z",
    "updatedAt":  "2026-11-22T12:06:35.210472037Z"
}
```

### 4.3 Smart Matching Query (`GET /api/v1/patient/prescriptions/{rxId}/items/{itemId}/matches`)
Queries candidate listings scored by geographic distance, expiry date (FEFO), and quantity coverage.

**Request Parameters:**
```json
{

}
```

**Response (HTTP 200 OK):**
```json
[{"listingId":"af3805d4-58d1-4b05-8706-827edc8407f5","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":50,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-21","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795281575632","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["4171700f-d802-4ac8-8ef8-c0393d35a017"],"unreservedQuantity":50},{"listingId":"b3d6f85e-740e-4f27-9a16-d37095e6a8a5","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-21","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795281648618","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["53ad5ae3-1701-409c-ba8e-b20c5303c034"],"unreservedQuantity":30},{"listingId":"b625457c-e9d2-4501-b9a1-2edb24595c61","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-21","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795281717133","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["7d1b4627-a63a-4822-a312-c972e6726ff1"],"unreservedQuantity":30},{"listingId":"d5318e39-f9ec-4582-b06b-ecf52fb925e6","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-21","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795282753701","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["271fe0e5-aef8-45a7-ae4b-1355723eaf24"],"unreservedQuantity":30},{"listingId":"f3210d08-7536-4886-a427-e93fa073a8ed","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":50,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-21","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795281531479","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["bc45a575-259b-4f60-98f2-529403dcd3f1"],"unreservedQuantity":50},{"listingId":"1b86a46d-7a7b-428e-91ef-c19384ec671e","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-21","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795282783908","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["b6ba0c47-181c-4a32-ad1f-e0b2d54d71fc"],"unreservedQuantity":30},{"listingId":"6088bcda-f768-46b5-9d08-097effaf9d44","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-21","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795281688938","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["501b8945-2f67-47a5-8fcb-9e29c4eb052e"],"unreservedQuantity":30},{"listingId":"a22c6a3e-d7b3-4f9f-bd7f-18ecf42c5323","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-22","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795339483328","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["761c9596-ec61-4a8e-8f39-9b069adc3c4f"],"unreservedQuantity":30},{"listingId":"ce0c45fa-fc67-49d6-b9d0-e660cb14b555","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-22","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795339663758","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["5578ad89-2b5e-49f3-a6cf-facabcc59747"],"unreservedQuantity":30},{"listingId":"0ac86200-aab5-4ac4-bf39-c524db5d9f58","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-22","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795339551368","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["15a3d8e7-bb9f-4dc6-8d1e-f87bc5d5da23"],"unreservedQuantity":30},{"listingId":"2f58dbec-883a-4ae1-acb2-f95a54ecfab9","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-22","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795332812205","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["a24bd768-5e78-4a83-87ff-a4c1df936ce4"],"unreservedQuantity":30},{"listingId":"3a4d0b68-c592-4a9e-9e10-4802cbdc6f66","catalogId":"4469851a-b463-4fe0-826a-33bcf105c14f","catalogCode":"ONC-05","medicineName":"Palbociclib","handlingClass":"A","dosageForm":"TABLET","strengthValue":100.000000,"strengthUnit":"MG","strengthLabel":null,"quantityAvailable":30,"quantityTotal":50,"quantityUnit":"TABLET","batchNumber":null,"expiryDate":"2027-05-22","listingType":"DONATE","priceNote":null,"packagingSealed":true,"storageNote":null,"donorType":"PHARMACY","donorDistrict":"Colombo","pharmacyName":"Smoke Pharmacy 1795349193666","distanceKm":0.5,"coversPrescribedQuantity":true,"photoFileIds":["dd9a8208-667a-4e33-8faa-f50f22275767"],"unreservedQuantity":30}]
```

### 4.4 Patient Initiates Claim (`POST /api/v1/patient/claims`)
Reserves listing quantity atomically with pessimistic locking.

**Request:**
```json
{
    "prescriptionItemId":  "e2254d45-ef87-4b67-99d0-8d4217f8a6e5",
    "quantityRequested":  20,
    "listingId":  "3a4d0b68-c592-4a9e-9e10-4802cbdc6f66"
}
```

**Response (HTTP 200 OK):**
```json
{
    "id":  "2a61995b-b56c-4e90-aee1-906591e08df6",
    "prescriptionItemId":  "e2254d45-ef87-4b67-99d0-8d4217f8a6e5",
    "prescriptionId":  "3fff77a9-55fd-4d7a-ba06-b3bfee9bead9",
    "listingId":  "3a4d0b68-c592-4a9e-9e10-4802cbdc6f66",
    "patientId":  "6954f53c-5420-4482-a4c2-17aa73dddbb5",
    "patientPublicAlias":  "PT-UKCSBN",
    "donorId":  "8ec44459-242e-49ef-ae1b-225bda460011",
    "donorType":  "PHARMACY",
    "donorDistrict":  "Colombo",
    "pharmacyName":  "Smoke Pharmacy 1795349193666",
    "medicineName":  "Palbociclib",
    "catalogCode":  "ONC-05",
    "handlingClass":  "A",
    "dosageForm":  "TABLET",
    "strengthValue":  100.000000,
    "strengthUnit":  "MG",
    "strengthLabel":  null,
    "quantityRequested":  20,
    "quantityUnit":  "TABLET",
    "status":  "REQUESTED",
    "adminId":  null,
    "decisionReason":  null,
    "handoverArrangedAt":  null,
    "handoverNote":  null,
    "patientConfirmedAt":  null,
    "donorConfirmedAt":  null,
    "doctorConfirmationStatus":  null,
    "issueReason":  null,
    "issueReportedBy":  null,
    "issueReportedAt":  null,
    "cancelReason":  null,
    "cancelledBy":  null,
    "cancelledAt":  null,
    "prescriptionStatus":  "APPROVED",
    "prescriptionValidUntil":  "2027-05-21",
    "prescriptionUrgent":  false,
    "donorVerificationStatus":  "APPROVED",
    "donorBlocked":  false,
    "warnings":  [
                     "NMRA registration status is UNKNOWN"
                 ],
    "createdAt":  "2026-11-22T12:06:35.385667815Z",
    "updatedAt":  "2026-11-22T12:06:35.385667815Z"
}
```

### 4.5 Admin Approves Claim (`POST /api/v1/admin/claims/{id}/approve`)
Admin verifies pairing and approves claim.

**Request:**
```json
{

}
```

**Response (HTTP 200 OK):**
```json
{
    "id":  "2a61995b-b56c-4e90-aee1-906591e08df6",
    "prescriptionItemId":  "e2254d45-ef87-4b67-99d0-8d4217f8a6e5",
    "prescriptionId":  "3fff77a9-55fd-4d7a-ba06-b3bfee9bead9",
    "listingId":  "3a4d0b68-c592-4a9e-9e10-4802cbdc6f66",
    "patientId":  "6954f53c-5420-4482-a4c2-17aa73dddbb5",
    "patientPublicAlias":  "PT-UKCSBN",
    "donorId":  "8ec44459-242e-49ef-ae1b-225bda460011",
    "donorType":  "PHARMACY",
    "donorDistrict":  "Colombo",
    "pharmacyName":  "Smoke Pharmacy 1795349193666",
    "medicineName":  "Palbociclib",
    "catalogCode":  "ONC-05",
    "handlingClass":  "A",
    "dosageForm":  "TABLET",
    "strengthValue":  100.000000,
    "strengthUnit":  "MG",
    "strengthLabel":  null,
    "quantityRequested":  20,
    "quantityUnit":  "TABLET",
    "status":  "ADMIN_APPROVED",
    "adminId":  "e2157021-9708-47d9-989a-187dcc9911e4",
    "decisionReason":  null,
    "handoverArrangedAt":  null,
    "handoverNote":  null,
    "patientConfirmedAt":  null,
    "donorConfirmedAt":  null,
    "doctorConfirmationStatus":  null,
    "issueReason":  null,
    "issueReportedBy":  null,
    "issueReportedAt":  null,
    "cancelReason":  null,
    "cancelledBy":  null,
    "cancelledAt":  null,
    "prescriptionStatus":  "APPROVED",
    "prescriptionValidUntil":  "2027-05-21",
    "prescriptionUrgent":  false,
    "donorVerificationStatus":  "APPROVED",
    "donorBlocked":  false,
    "warnings":  [
                     "NMRA registration status is UNKNOWN"
                 ],
    "createdAt":  "2026-11-22T12:06:35.385668Z",
    "updatedAt":  "2026-11-22T12:06:35.436697197Z"
}
```

### 4.6 Admin Arranges Handover (`POST /api/v1/admin/claims/{id}/arrange-handover`)
Sets logistics instructions and designated handover window.

**Request:**
```json
{
    "handoverNote":  "Collect at Colombo Pharmacy Counter 1 with Reference ID"
}
```

**Response (HTTP 200 OK):**
```json
{
    "id":  "2a61995b-b56c-4e90-aee1-906591e08df6",
    "prescriptionItemId":  "e2254d45-ef87-4b67-99d0-8d4217f8a6e5",
    "prescriptionId":  "3fff77a9-55fd-4d7a-ba06-b3bfee9bead9",
    "listingId":  "3a4d0b68-c592-4a9e-9e10-4802cbdc6f66",
    "patientId":  "6954f53c-5420-4482-a4c2-17aa73dddbb5",
    "patientPublicAlias":  "PT-UKCSBN",
    "donorId":  "8ec44459-242e-49ef-ae1b-225bda460011",
    "donorType":  "PHARMACY",
    "donorDistrict":  "Colombo",
    "pharmacyName":  "Smoke Pharmacy 1795349193666",
    "medicineName":  "Palbociclib",
    "catalogCode":  "ONC-05",
    "handlingClass":  "A",
    "dosageForm":  "TABLET",
    "strengthValue":  100.000000,
    "strengthUnit":  "MG",
    "strengthLabel":  null,
    "quantityRequested":  20,
    "quantityUnit":  "TABLET",
    "status":  "HANDOVER_ARRANGED",
    "adminId":  "e2157021-9708-47d9-989a-187dcc9911e4",
    "decisionReason":  null,
    "handoverArrangedAt":  "2026-11-22T12:06:35.460195264Z",
    "handoverNote":  "Collect at Colombo Pharmacy Counter 1 with Reference ID",
    "patientConfirmedAt":  null,
    "donorConfirmedAt":  null,
    "doctorConfirmationStatus":  null,
    "issueReason":  null,
    "issueReportedBy":  null,
    "issueReportedAt":  null,
    "cancelReason":  null,
    "cancelledBy":  null,
    "cancelledAt":  null,
    "prescriptionStatus":  "APPROVED",
    "prescriptionValidUntil":  "2027-05-21",
    "prescriptionUrgent":  false,
    "donorVerificationStatus":  "APPROVED",
    "donorBlocked":  false,
    "warnings":  [
                     "NMRA registration status is UNKNOWN"
                 ],
    "createdAt":  "2026-11-22T12:06:35.385668Z",
    "updatedAt":  "2026-11-22T12:06:35.460846519Z"
}
```

### 4.7 Two-Party Handover Confirmation (`POST /api/v1/claims/{id}/confirm-handover`)
Both patient and donor confirm completion; transitions claim to `COMPLETED`.

**Request:**
```json
{

}
```

**Response (HTTP 200 OK):**
```json
{
    "id":  "2a61995b-b56c-4e90-aee1-906591e08df6",
    "prescriptionItemId":  "e2254d45-ef87-4b67-99d0-8d4217f8a6e5",
    "prescriptionId":  "3fff77a9-55fd-4d7a-ba06-b3bfee9bead9",
    "listingId":  "3a4d0b68-c592-4a9e-9e10-4802cbdc6f66",
    "patientId":  "6954f53c-5420-4482-a4c2-17aa73dddbb5",
    "patientPublicAlias":  "PT-UKCSBN",
    "donorId":  "8ec44459-242e-49ef-ae1b-225bda460011",
    "donorType":  "PHARMACY",
    "donorDistrict":  "Colombo",
    "pharmacyName":  "Smoke Pharmacy 1795349193666",
    "medicineName":  "Palbociclib",
    "catalogCode":  "ONC-05",
    "handlingClass":  "A",
    "dosageForm":  "TABLET",
    "strengthValue":  100.000000,
    "strengthUnit":  "MG",
    "strengthLabel":  null,
    "quantityRequested":  20,
    "quantityUnit":  "TABLET",
    "status":  "COMPLETED",
    "adminId":  "e2157021-9708-47d9-989a-187dcc9911e4",
    "decisionReason":  null,
    "handoverArrangedAt":  "2026-11-22T12:06:35.460195Z",
    "handoverNote":  "Collect at Colombo Pharmacy Counter 1 with Reference ID",
    "patientConfirmedAt":  "2026-11-22T12:06:35.483695Z",
    "donorConfirmedAt":  "2026-11-22T12:06:35.501762889Z",
    "doctorConfirmationStatus":  null,
    "issueReason":  null,
    "issueReportedBy":  null,
    "issueReportedAt":  null,
    "cancelReason":  null,
    "cancelledBy":  null,
    "cancelledAt":  null,
    "prescriptionStatus":  "APPROVED",
    "prescriptionValidUntil":  "2027-05-21",
    "prescriptionUrgent":  false,
    "donorVerificationStatus":  "APPROVED",
    "donorBlocked":  false,
    "warnings":  [
                     "NMRA registration status is UNKNOWN"
                 ],
    "createdAt":  "2026-11-22T12:06:35.385668Z",
    "updatedAt":  "2026-11-22T12:06:35.502675700Z"
}
```

### 4.8 Notification Inbox Feed (`GET /api/v1/notifications`)
Delivers in-app status updates for approvals, claims, and handovers.

**Response (HTTP 200 OK):**
```json
{"content":[{"id":"8e8b9f61-062a-4598-ada1-b69c9ef25765","title":"Medicine Handover Completed","message":"Handover of Palbociclib has completed successfully.","type":"CLAIM_COMPLETED","referenceId":"2a61995b-b56c-4e90-aee1-906591e08df6","readAt":null,"createdAt":"2026-11-22T12:06:35.505290Z"},{"id":"47dcdbc9-e043-4db6-83aa-2271bb2cf8a4","title":"Donor Confirmed Handover","message":"The donor has confirmed the handover of your medicine.","type":"HANDOVER_CONFIRMED_BY_OTHER","referenceId":"2a61995b-b56c-4e90-aee1-906591e08df6","readAt":null,"createdAt":"2026-11-22T12:06:35.502038Z"},{"id":"d8af101d-f0fb-4ec3-9a74-9de4bcfca8dd","title":"Handover Arranged","message":"Handover instructions for your claim: Collect at Colombo Pharmacy Counter 1 with Reference ID","type":"HANDOVER_ARRANGED","referenceId":"2a61995b-b56c-4e90-aee1-906591e08df6","readAt":null,"createdAt":"2026-11-22T12:06:35.463046Z"},{"id":"42c660e8-6dff-417f-ba41-27ed7dc5ebc5","title":"Claim Approved","message":"Your request for Palbociclib has been approved by an administrator.","type":"CLAIM_APPROVED","referenceId":"2a61995b-b56c-4e90-aee1-906591e08df6","readAt":null,"createdAt":"2026-11-22T12:06:35.440223Z"},{"id":"dfe28d1e-9ab8-4851-a1e8-4089379df353","title":"Prescription Approved","message":"Your prescription has been approved by an administrator.","type":"PRESCRIPTION_APPROVED","referenceId":"3fff77a9-55fd-4d7a-ba06-b3bfee9bead9","readAt":null,"createdAt":"2026-11-22T12:06:35.105611Z"},{"id":"93fd6b18-200a-4775-b64f-ef0ddb289f9d","title":"Account Approved","message":"Your account verification has been approved.","type":"USER_APPROVED","referenceId":"6954f53c-5420-4482-a4c2-17aa73dddbb5","readAt":null,"createdAt":"2026-11-22T12:06:34.771491Z"}],"pageNumber":0,"pageSize":20,"totalElements":6,"totalPages":1,"first":true,"last":true}
```

---

## 5. Enum Reference

- **UserRole**: `PATIENT`, `DONOR`, `DOCTOR`, `ADMIN`
- **DonorType**: `INDIVIDUAL`, `PHARMACY`
- **UserStatus**: `PENDING_VERIFICATION`, `ACTIVE`, `REJECTED`, `BLOCKED`
- **HandlingClass**: `A` (General), `B` (Pharmacy Only), `C` (Clinician Administered), `D` (Special Risk)
- **ClaimStatus**: `REQUESTED`, `ADMIN_APPROVED`, `HANDOVER_ARRANGED`, `COMPLETED`, `REJECTED`, `CANCELLED`, `ISSUE_REPORTED`
- **ReportType**: `SUSPICIOUS_LISTING`, `SUSPICIOUS_USER`, `COUNTERFEIT_CONCERN`, `HARASSMENT`, `OTHER`
