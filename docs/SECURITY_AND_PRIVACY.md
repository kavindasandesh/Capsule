# CAPSULE — Security and Privacy Architecture

This document outlines the security controls, data protection policies, and compliance architecture implemented in the Capsule backend platform.

---

## 1. Data Inventory and Classification

Capsule classifies data across four distinct sensitivity tiers according to the impact of unauthorized disclosure or modification:

| Tier | Sensitivity | Description | Examples | Protection Controls |
| :--- | :--- | :--- | :--- | :--- |
| **Tier 1** | **Sensitive PII / Clinical** | Personally identifiable medical and identity documents. | Patient NIC, Doctor MMC registration, Prescription files, Clinical diagnosis notes. | Masked from counterparties, AES-256-GCM encrypted at rest, strict 404 IDOR authorization, access audited. |
| **Tier 2** | **PII (Personal Information)** | Identifiers enabling direct contact or location of individuals. | Full Name, Email, Phone number, Physical address, GPS coordinates. | Role-based visibility, phone/email strictly masked from counterparties (only public alias exposed), sanitized logs. |
| **Tier 3** | **Confidential Operational** | Cryptographic secrets, access tokens, and administrative rationale. | Password hashes, JWT secrets, refresh tokens, rejection/issue reasons. | BCrypt hashing (cost 12), token family rotation, env-var injection, sanitized application logs. |
| **Tier 4** | **Public / Internal Catalog** | Approved medicine registry, public catalog codes, and system metrics. | Medicine INN, dosage forms, strength units, handling classes, health metrics. | Read access permitted to authenticated users; public allowlist strictly audited. |

### Detailed Entity Inventory

1. **User Identity (`users` table)**:
   - `email`: Normalized to lowercase; strictly masked in application logs (user UUID used in logs).
   - `password_hash`: Salted BCrypt hash; never serialized in DTOs or response payloads.
   - `nic_number`: Plain text in database (Tier 1); never exposed to donors or doctors; omitted from log statements.
   - `public_alias`: Cryptographically random identifier (`PT-XXXXXX`) using non-ambiguous uppercase alphanumerics (`PT-` + 6 chars). The sole identifier presented to counterparties and reviewing practitioners.
   - `phone`, `address_line1`, `address_line2`, `city`, `district`: Concealed from matching endpoints.

2. **Prescription Data (`prescriptions`, `prescription_items`)**:
   - `valid_until`: Automatic expiration calculated from issuance date.
   - `urgent`: Clinical priority flag for queue prioritization; does not leak medical condition.
   - Associated document IDs: Only accessible to the owning patient, assigned reviewing doctor, and platform admins.

3. **Medicine Listings (`listings`)**:
   - `batch_number`, `expiry_date`, `quantity_total`, `quantity_reserved`, `quantity_handed_over`: Transparent to matching queries.
   - Coordinates (`latitude`, `longitude`): Used strictly for server-side Haversine distance ranking; raw coordinates are omitted from search results (distance in km provided).

4. **Encrypted File Store (`stored_files`)**:
   - Encrypted with AES-256-GCM using per-file initialization vectors (IVs) and file UUIDs as Additional Authenticated Data (AAD).
   - Storage directory isolated on volume mount (`capsule.storage.path`).

---

## 2. Sri Lanka Personal Data Protection Act (PDPA) No. 9 of 2022 Mapping

Capsule aligns with the statutory data protection principles mandated under Part I of the Sri Lanka PDPA:

| PDPA Statutory Principle | Capsule Technical Implementation |
| :--- | :--- |
| **Lawful Basis & Consent (Section 5)** | Data processing is strictly tied to explicit user registration and prescription submission for charitable medicine donation. |
| **Purpose Limitation (Section 6)** | Identity and health documents are processed solely for clinical eligibility verification, prescription-to-listing matching, and physical handover coordination. |
| **Data Minimization (Section 7)** | Donors interact exclusively with the patient's anonymous `public_alias`. No contact details, prescription images, or personal identifying attributes are revealed across counterparty roles. |
| **Accuracy (Section 8)** | Identity verification documents (`purpose = NIC`, `PHARMACY_LICENSE`) undergo mandatory administrative verification before accounts reach `APPROVED` status. Critical medical listing edits reset approval to `PENDING`. |
| **Storage Limitation (Section 9)** | Scheduled background maintenance jobs (`RefreshTokenCleanupJob`, `OrphanFileCleanupJob`, `ListingExpiryJob`) automatically purge expired credentials, unlinked file uploads, and expired medicine records. |
| **Integrity & Confidentiality (Section 10)** | Enforced through AES-256-GCM disk encryption, TLS 1.3 transit security with HSTS, strict HTTP security headers, mass-assignment rejection, and rate-limiting throttling. |
| **Data Subject Access & Rectification (Part II)** | Authenticated users inspect their own profile via `GET /api/v1/users/me` and can resubmit rejected verification documents via `POST /api/v1/users/me/resubmit` with updated proof. |

---

## 3. Threat Model (STRIDE Analysis)

A comprehensive STRIDE assessment of Capsule backend boundaries:

```
+-----------------------------------------------------------------------------------+
|                                  THREAT MODEL                                     |
|                                                                                   |
|  [Client App] ---> (Rate Limiter / Security Filter) ---> [Spring MVC Controllers]  |
|                                                                 |                 |
|                                                      (RBAC & IDOR Check)          |
|                                                                 v                 |
|  [PostgreSQL DB] <--- (Pessimistic Lock) <--- [Transactional Service Layer]        |
|                                                                 |                 |
|                                                    (AES-256-GCM Encryption)       |
|                                                                 v                 |
|                                                      [Encrypted File Storage]     |
+-----------------------------------------------------------------------------------+
```

### 1. Spoofing Identity
- **Threat**: Attackers forging JWT authentication tokens or masquerading as administrators/doctors.
- **Controls**: Stateless JWT validation using HMAC-SHA256 with >= 256-bit secrets. Token family revocation with cryptographic random UUID refresh tokens. Production startup validator rejects default or short secrets.

### 2. Tampering with Data
- **Threat**: Modifying medicine quantities during concurrent claims, or modifying file payloads in transit/at rest.
- **Controls**: Pessimistic write locking (`PESSIMISTIC_WRITE`) on claims and listings prevents race conditions and inventory double-allocation. AES-256-GCM authenticated encryption guarantees ciphertext integrity; tampering triggers `AEADBadTagException`. Strict Jackson deserialization (`fail-on-unknown-properties: true`) prevents mass-assignment tampering.

### 3. Repudiation
- **Threat**: Administrators or users denying actions taken on listings, approvals, or handovers.
- **Controls**: Atomic transactional audit logging (`audit_logs`) records admin actor UUID, timestamp, target entity, and decision rationale in the same database transaction. Two-party digital handover confirmations require independent timestamps from both donor and patient before claims reach `COMPLETED`.

### 4. Information Disclosure
- **Threat**: Attackers scraping patient records via IDOR enumeration or intercepting unencrypted traffic.
- **Controls**: Strict cross-user ownership verification returns HTTP 404 (not 403) on cross-tenant resource requests, preventing ID enumeration. `Cache-Control: no-store` prevents client browser caching of authenticated responses. Content Security Policy (`default-src 'none'`), `X-Content-Type-Options: nosniff`, and `X-Frame-Options: DENY` prevent framing and injection. All application logs sanitize PII (email, NIC, phone, credentials, and filenames are replaced with entity IDs).

### 5. Denial of Service (DoS)
- **Threat**: Credential-stuffing attacks exhausting authentication resources, or malicious users exhausting disk space.
- **Controls**: In-memory fixed-window rate limiting on login, registration, and refresh endpoints (enforcing per-IP and per-account limits within a configurable time window). File upload quotas enforce a maximum of 10 uploads per hour and a 50 MB total storage ceiling per user. Request bodies restricted to 10 MB.

### 6. Elevation of Privilege
- **Threat**: Regular users calling administrative verification, catalog mutation, or doctor confirmation APIs.
- **Controls**: Dual-tier access control: URL-level security matchers in `SecurityFilterChain` combined with method-level `@PreAuthorize("hasRole(...)")` annotations. Automated authorization sweep tests (`AuthorizationSweepIntegrationTest`) exhaustively verify that every non-public endpoint rejects unauthorized roles with HTTP 403 or 401.

---

## 4. Known Limitations & Roadmap

1. **In-Memory Rate Limiting**:
   - *Current State*: The sliding-window rate limiter stores request timestamps in heap memory deques (`RateLimiterService`). Limits reset upon application restart and are isolated per instance.
   - *Production Roadmap*: Migrate state storage to an external Redis cluster with distributed sliding-window scripts to support horizontally scaled backend replicas.

2. **Local Encrypted File Storage**:
   - *Current State*: Encrypted files are stored on local persistent disk mounts behind `FileStorageService`.
   - *Production Roadmap*: Implement an Amazon S3 / Google Cloud Storage provider with AWS KMS / GCP Cloud KMS envelope encryption and signed download URLs.

3. **External Notification Gateways**:
   - *Current State*: Firebase Cloud Messaging (FCM) and SMTP email dispatchers execute as stub implementations logging notification metadata.
   - *Production Roadmap*: Bind production API credentials for FCM and cloud email services (e.g. AWS SES or SendGrid).

4. **Database-Level Sensitive Column Encryption**:
   - *Current State*: National Identity Card numbers (`nic_number`) are stored as plain text in the PostgreSQL database, protected by application-level authorization and masked from counterparties.
   - *Production Roadmap*: Introduce AES-256 column-level encryption or deterministic HMAC blind indexing for NIC lookups.

5. **Bounded In-Memory Rate Limiter Key Cardinality**:
   - *Current State*: The fixed-window rate limiter uses a size-bounded Caffeine cache configured for a default maximum of 10,000 keys (`capsule.rate-limit.max-cache-size: 10000`). When flooded with a large number of distinct source IPs or email addresses exceeding 10,000 concurrent entries within the window, least-recently-used keys are evicted, resetting their counters and allowing those keys to exceed their intended limit until a new window begins.
   - *Production Roadmap*: Replace with a Redis-backed distributed counter that retains all keys for the full window duration regardless of cardinality.

6. **Dev-Profile Admin Password Must Be Changed Before Any Shared Deployment**:
   - *Current State*: The dev profile (`application-dev.yml`) uses a default admin password via `${ADMIN_PASSWORD:AdminDemoPass123!}`. Any shared or internet-accessible deployment that does not override `ADMIN_PASSWORD` via an environment variable will use this default.
   - *Mitigation*: The production profile validator (`ProductionProfileValidator`) rejects any admin password that is blank, shorter than 12 characters, or matches a known placeholder. The dev profile must never be used in a shared environment without overriding `ADMIN_PASSWORD`.

---

## 5. Operations and Security Checklist

- [ ] **Secret Injection**: Ensure `JWT_SECRET` and `FILE_ENCRYPTION_KEY` are provided exclusively via production environment variables; never commit defaults to source control.
- [ ] **Production Profile Validation**: Ensure `ProductionProfileValidator` activates in `prod` profile, verifying that secrets meet length requirements and CORS origins exclude wildcards.
- [ ] **Key Rotation Procedures**:
  - *JWT Secret Rotation*: Generate a new 32+ byte secret; deploy with grace period supporting previous verification key if multi-key rotation is configured.
  - *File Encryption Key Rotation*: Re-encrypt files using a key-versioning migration script before deprecating old master keys.
- [ ] **Audit Trail Backups**: Periodically archive `audit_logs` records to immutable, write-once-read-many (WORM) storage.
- [ ] **Vulnerability Scanning**: Automated Dependabot checks active weekly (`.github/dependabot.yml`) across Maven dependencies, Docker base images, and GitHub Actions.
