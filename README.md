<p align="center">
  <img src="docs/assets/logo.svg" alt="CAPSULE Logo" width="130" />
</p>

<h1 align="center">CAPSULE</h1>

<p align="center">
  <strong>Connecting Verified Patients to Rare & Essential Medicines Across Sri Lanka</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 3.5" />
  <img src="https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21" />
  <img src="https://img.shields.io/badge/Flutter-Mobile%20%26%20Web-02569B?style=for-the-badge&logo=flutter&logoColor=white" alt="Flutter" />
  <img src="https://img.shields.io/badge/PostgreSQL-16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white" alt="PostgreSQL 16" />
  <img src="https://img.shields.io/badge/Docker-Ready-2496ED?style=for-the-badge&logo=docker&logoColor=white" alt="Docker" />
  <img src="https://img.shields.io/badge/CO2307-Software%20Engineering-0F3631?style=for-the-badge" alt="CO2307 Software Engineering" />
</p>

---

## Overview

In Sri Lanka, patients facing serious or chronic illnesses often struggle to locate or afford rare and expensive medicines, while usable surplus stock expires unused in pharmacies and households. Informal appeals over phone calls and social media are slow, unverified, and expose patients to expired, unsuitable, or counterfeit products.

**CAPSULE** is a centralized, security-first medicine redistribution platform designed around Sri Lanka's **National Medicines Regulatory Authority (NMRA)** guidelines and aligned with the **Personal Data Protection Act, No. 9 of 2022 (PDPA)**. Every user, prescription, medicine listing, and claim passes through administrator verification—with optional clinician-in-the-loop confirmation—before handover takes place.

> **Disclaimer:** CAPSULE acts solely as a facilitation platform and does not provide medical advice. Final pharmaceutical and clinical responsibility rests with verified pharmacies and registered doctors.

---

## System Architecture

```mermaid
flowchart TB
    subgraph Clients["Clients (Flutter)"]
        Mobile["Mobile App (Android / iOS)<br/>Patient · Donor · Doctor"]
        AdminWeb["Admin Web Panel (Flutter Web)<br/>Verification · Oversight · Audit"]
    end

    subgraph API["Backend REST API (Spring Boot 3.5 · Java 21)"]
        Sec["Spring Security · JWT Rotation · Rate Limiter"]
        Auth["Auth & User Verification"]
        Rx["Prescriptions & Doctor Confirmations"]
        Catalog["NMRA Catalog & Listings"]
        Match["Smart Matching (Coverage · Distance · FEFO)"]
        Claims["Claims, Handover & Reports"]
        Audit["Immutable Audit Log & Notifications"]
        Jobs["Scheduled Jobs (Expiry · Stale · Cleanup)"]
    end

    subgraph Data["Data & Encrypted Storage"]
        PG[("PostgreSQL 16<br/>Flyway V1–V6 · pg_trgm")]
        Enc[("AES-256-GCM<br/>Encrypted File Storage")]
    end

    subgraph External["External / Companion Services"]
        OCR["OCR Service (Python FastAPI + RapidOCR/Tesseract)<br/><i>Strictly in-memory · Advisory only</i>"]
        FCM["Push & Email Notifiers<br/><i>In-app live · FCM/Email stubs</i>"]
    end

    Mobile -->|HTTPS / JSON + Bearer JWT| Sec
    AdminWeb -->|HTTPS / JSON + Bearer JWT| Sec
    Sec --> Auth & Rx & Catalog & Match & Claims & Audit
    Auth & Rx & Catalog & Match & Claims & Audit --> PG
    Auth & Rx & Catalog --> Enc
    Jobs --> PG
    Jobs --> Enc
    Rx -->|Internal X-API-Key| OCR
    Audit -.->|After Commit| FCM
```

---

## Key Features by Role

| Role                              | Capabilities                                                                                                                                                                                                                                                                                                                                                           |
| :-------------------------------- | :--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Patient**                       | Register with Sri Lankan NIC/phone validation · Upload NIC & 1–5 prescription scans · Search approved listings · View ranked **Smart Matches** (full coverage → Haversine distance → FEFO expiry) · Claim medicines · Track status, cancel before approval, or confirm handover · Switch to **Donor mode** from the same verified account · Report suspicious listings |
| **Donor (Individual & Pharmacy)** | Verify identity (NIC + pharmacy licence for pharmacies) · List medicines from the **NMRA catalog** with batch number, expiry (≥ 6 months shelf life), packaging state & 1–5 photos · Offer as free donation or fair price · View masked-patient claim requests · Withdraw unreserved listings · Confirm two-party handover                                             |
| **Doctor**                        | Review assigned confirmation requests (prescriptions & Class D claims) · Inspect encrypted prescription scans with pinch-to-zoom & multi-page navigation (zero patient contact PII) · Confirm or reject with mandatory clinical comment                                                                                                                                |
| **Admin (Web Console)**           | Dashboard KPIs & stuck-claim alerts · Paginated queues for Users, Prescriptions, Listings, Claims & Misuse Reports · Authenticated image zoom/rotate & **PDF open/download** viewer · Class D special-risk verification · Request doctor confirmation · Full **NMRA catalog CRUD** (including viewing & reactivating inactive entries) · Read-only audit log explorer  |

### NMRA Handling Classes

- **Class A** — Standard medicines (open to verified individual & pharmacy donors)
- **Class B** — Pharmacy-only medicines (restricted to verified pharmacy donors)
- **Class C** — Restricted / cold-chain medicines (blocked from redistribution)
- **Class D** — Special-risk medicines (requires admin special-risk verification + doctor confirmation before claim approval)

---

## Monorepo Structure

```text
Capsule/
├── backend/                  # Spring Boot 3.5 REST API (Java 21, Maven, Flyway, Testcontainers)
│   ├── src/main/java/        # Controllers, domain entities, services, security, jobs, storage, OCR client
│   ├── src/main/resources/   # application*.yml profiles & Flyway migrations (V1–V6)
│   ├── src/test/java/        # 48 integration & unit test suites (Testcontainers PostgreSQL)
│   ├── docs/                 # OpenAPI spec, API Guide, ER Diagram, Security Matrix, RTM
│   ├── postman/              # Postman collection & local environment
│   ├── scripts/              # Demo reset, OpenAPI export, smoke test & catalog prep scripts
│   ├── Dockerfile            # Multi-stage Temurin 21 production container
│   └── docker-compose.yml    # PostgreSQL 16, pgAdmin & backend container stack
├── mobile/                   # Flutter Mobile App (Patient, Donor & Doctor workflows)
│   ├── lib/core/             # Env config, DioClient, JWT refresh interceptor, GoRouter, theme
│   ├── lib/data/             # DTO models + API & mock repositories
│   ├── lib/features/         # Auth, Patient, Donor, Doctor, Notifications, Profile
│   ├── lib/shared/widgets/   # Catalog picker, upload tiles, authenticated image viewer
│   └── test/                 # 9 unit, widget & backend contract test files
├── admin-web/                # Flutter Web Admin Console
│   ├── lib/core/             # Env, DioClient, single-flight refresh, router, theme
│   ├── lib/data/             # Admin models (incl. OCR results) & 9 Spring Boot API repositories
│   ├── lib/features/         # Dashboard, Users, Prescriptions, Listings, Claims, Catalog, Reports, Audit
│   ├── lib/shared/widgets/   # Authenticated image/PDF viewer, OCR advisory panel, pagination & dialogs
│   └── test/                 # Model & API error contract tests
├── ocr-service/              # Self-hosted Python FastAPI OCR Microservice (RapidOCR / Tesseract)
│   ├── app/                  # FastAPI routes, API-key guard, preprocessing, fuzzy extractors & verdict engine
│   ├── data/                 # Rare medicines reference catalog JSON
│   ├── sample_images/        # 24 synthetic prescription & label evaluation images
│   ├── tests/                # pytest unit & API test suites
│   └── ACCURACY_REPORT.md    # 99.3% key-field accuracy benchmark report
├── docs/
│   └── assets/               # Shared branding assets (icon.png, logo.svg)
├── .github/                  # GitHub Actions CI & Dependabot (configured for backend/)
└── .vscode/launch.json       # Preconfigured VS Code debug targets (incl. web-port 5000)
```

---

## Quick Start

### Prerequisites

- **JDK 21** (Eclipse Temurin recommended)
- **Docker Desktop** (for PostgreSQL 16 & Testcontainers)
- **Flutter SDK** (Dart `^3.13.5`)
- **Chrome** (for Admin Web) and an **Android emulator or physical device** (for Mobile)

### 1. Start PostgreSQL & Backend (`backend/`)

```powershell
cd backend
docker compose up -d postgres
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"
```

> Or run the full demo bootstrap script: `.\scripts\demo-reset.ps1` (requires `.env` — copy from `.env.example`).

- **API Base URL:** `http://localhost:8080/api/v1`
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **Health Check:** `http://localhost:8080/api/v1/health`

### 2. Start Admin Web Panel (`admin-web/`)

Pin port **`5000`** to match the backend's configured CORS origin:

```powershell
cd admin-web
flutter pub get
flutter run -d chrome --web-port 5000 --dart-define=BASE_URL=http://localhost:8080/api/v1
```

### 3. Start Mobile App (`mobile/`)

Disable the mock/demo defaults explicitly when connecting to the live backend:

```powershell
cd mobile
flutter pub get

# Android emulator (default BASE_URL=http://10.0.2.2:8080/api/v1)
flutter run --dart-define=USE_MOCK_API=false --dart-define=DEMO_MODE=false

# Physical device (replace <PC-IP> with your LAN IP)
flutter run --dart-define=USE_MOCK_API=false --dart-define=DEMO_MODE=false --dart-define=BASE_URL=http://<PC-IP>:8080/api/v1
```

> For offline UI preview without a backend, omit the flags (mock mode & demo shortcuts are enabled by default).

---

## Security, Privacy & Reliability

- **Authentication & Sessions:** BCrypt password hashing · 15-minute HMAC-SHA256 JWT access tokens · 7-day rotating refresh token family with reuse-detection revocation · Persistent account lockout (5 failed attempts → 15 min lock) with uniform `401` responses.
- **Production Hardening:** `ProductionProfileValidator` blocks startup in `prod` if default/weak JWT secrets, committed default AES keys, example admin/DB passwords, wildcard CORS, or disabled rate limiting are detected.
- **Encrypted File Storage:** All NIC, pharmacy licence, prescription, and medicine photos are validated by magic bytes (JPEG/PNG/PDF), sanitized, and encrypted on disk using **AES-256-GCM** with per-file random 12-byte IVs and file UUID as AAD. Unauthorized reads return `404`.
- **Privacy Masking & Zero-PII Audit Trail:** Donors and doctors see only a patient's masked `publicAlias` (never name, email, phone, or NIC). `audit_logs` is append-only at the PostgreSQL layer (triggers reject `UPDATE`, `DELETE`, and `TRUNCATE`) and excludes PII.
- **Concurrency Safety:** Pessimistic write locks (`PESSIMISTIC_WRITE`) prevent claim over-allocation, double-handover races, and withdrawal/rejection conflicts against active reservations.
- **Scheduled Maintenance (`Asia/Colombo`):**
  - `01:00` daily — `ListingExpiryJob`
  - `02:00` daily — `StaleClaimRequestJob`
  - `03:00` daily — `OrphanFileCleanupJob`
  - `04:00` daily — `RefreshTokenCleanupJob`

---

## Testing & CI

```powershell
# Backend (compile + full Testcontainers suite; requires Docker)
cd backend
.\mvnw.cmd test-compile
.\mvnw.cmd test

# Mobile App
cd mobile
flutter analyze
flutter test

# Admin Web Panel
cd admin-web
flutter analyze
flutter test
```

GitHub Actions (`.github/workflows/ci.yml`) automatically runs `./mvnw -B verify` on JDK 21 and verifies the backend Docker build on pushes and pull requests to `main` and `backend`.

---

## Integration Roadmap

- [x] Spring Boot REST API, Flyway schema, AES-256-GCM storage, Smart Matching & Audit Logs
- [x] Flutter Mobile App (Patient, Donor, Doctor, Dual-role switching, 2-step uploads)
- [x] Flutter Web Admin Console (Verification queues, Catalog CRUD, Reports, PDF open/download)
- [x] Unified monorepo structure & cross-app bug fixes
- [x] **OCR-Assisted Verification Service** (Python FastAPI + RapidOCR/Tesseract — _integrated into `ocr-service/`, backend Flyway `V6` + `OcrClient`, `docker-compose.yml`, CI, and Admin Web advisory panel_)
- [ ] Production FCM push & SMTP/SMS OTP gateway delivery (currently log-only stubs)
- [ ] Admin sub-roles (`reviewer` vs `super admin`) & CSV report exports

---

## Documentation

| Document                         | Link                                                               |
| :------------------------------- | :----------------------------------------------------------------- |
| API Integration Guide            | [backend/docs/API_GUIDE.md](backend/docs/API_GUIDE.md)             |
| OpenAPI 3 Specification          | [backend/docs/openapi.json](backend/docs/openapi.json)             |
| Demo Accounts & Script           | [backend/docs/DEMO_DATA.md](backend/docs/DEMO_DATA.md)             |
| Deployment & Production Guide    | [backend/docs/DEPLOYMENT.md](backend/docs/DEPLOYMENT.md)           |
| Security & Authorization Matrix  | [backend/docs/SECURITY_MATRIX.md](backend/docs/SECURITY_MATRIX.md) |
| Entity Relationship Diagram      | [backend/docs/ER_DIAGRAM.md](backend/docs/ER_DIAGRAM.md)           |
| Requirements Traceability Matrix | [backend/docs/TRACEABILITY.md](backend/docs/TRACEABILITY.md)       |
| Engineering Assumptions          | [backend/docs/ASSUMPTIONS.md](backend/docs/ASSUMPTIONS.md)         |

---

## Team — Group 04 (CO2307 Software Engineering)

| Member                 | Index Number |
| :--------------------- | :----------- |
| **Sandesh M.L.K**      | `24/ENG/136` |
| **Dilshan K.T**        | `24/ENG/028` |
| **Bambarenda B.B.S.M** | `24/ENG/018` |
