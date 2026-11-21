# CAPSULE — Sri Lanka Medicine Redistribution Platform

> Connecting Patients to the Medicines They Need.

CAPSULE is a secure, compliant medicine redistribution backend built to bridge the gap between donors with surplus pharmaceuticals and verified patients who urgently require them across Sri Lanka. Built with Spring Boot 3.5, Java 21, PostgreSQL, and Testcontainers, the platform enforces strict Sri Lanka NMRA pharmaceutical scheduling, clinician-in-the-loop oversight, two-party physical handover verification, and zero-knowledge PII protection.

---

## 1. System Architecture

```mermaid
graph TD
    Client[Flutter Mobile & Web Clients] -->|HTTPS / REST| Gateway[Spring Boot 3 API Gateway & Security]
    
    subgraph Security Layer
        Gateway --> Auth[JWT Token Family Rotation]
        Gateway --> RateLimit[Caffeine Token Bucket Rate Limiter]
        Gateway --> Sanitizer[Zero-PII Response Filters]
    end
    
    subgraph Domain Services
        Gateway --> RxService[Prescription Service & OCR Verification]
        Gateway --> MatchService[Smart Matching Algorithm & Haversine Distance]
        Gateway --> ListingService[Medicine Inventory & FEFO Expiry Management]
        Gateway --> ClaimService[Two-Party Handover & Escrow Workflow]
        Gateway --> AdminService[Verification Queues & Audit Trail Engine]
        Gateway --> ReportService[Misconduct & Safety Flagging]
    end
    
    subgraph Storage & Persistence
        DomainServices --> Postgres[(PostgreSQL 16 Relational DB)]
        DomainServices --> EncryptedStorage[(AES-256 GCM File Storage)]
    end
    
    subgraph Background Workers
        Jobs[Spring Scheduled Workers] -->|Nightly 00:00| ExpiryJob[Listing Expiry Sweeper]
        Jobs -->|Every 6 Hours| StaleClaimJob[Stale Claim Release Sweeper]
    end
```

---

## 2. Prerequisites

- **Java Development Kit**: JDK 21 (Eclipse Temurin 21 recommended)
- **Container Runtime**: Docker Desktop (with Linux containers enabled)
- **PowerShell**: PowerShell 7+ or Windows PowerShell 5.1
- **Git**: Git 2.40+

---

## 3. Quick Start (One PowerShell Command)

To bootstrap the entire platform from a fresh clone into a fully seeded, healthy demo environment:

```powershell
.\scripts\demo-reset.ps1
```

Once complete:
- **API Base URL**: `http://localhost:8080`
- **Interactive Swagger UI**: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- **Health Check**: [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health)
- **pgAdmin**: [http://localhost:5050](http://localhost:5050) (`admin@capsule.lk` / `admin123`)

---

## 4. Spring Profiles Guide

| Profile | Purpose | OpenAPI / Docs | Scheduled Jobs | Seeded Data | Security Strictness |
|:---|:---|:---|:---|:---|:---|
| `dev` | Local container development | Enabled (`/swagger-ui.html`) | Enabled | Minimal admin only | Standard dev defaults |
| `demo` | Evaluator demonstrations | Enabled (`/swagger-ui.html`) | Enabled | Complete 16-user deterministic dataset | Requires `DEMO_PASSWORD` (>=12 chars) |
| `test` | Automated integration testing | Disabled | Disabled | Managed per-test with Testcontainers | Test-specific mocks |
| `prod` | Production live deployment | Disabled (`404` by default) | Enabled | Zero seeding; fails on default secrets | Enforces HTTPS, strict CORS, rate limiting, AES keys |

---

## 5. Environment Variables Reference

Generated from `.env.example`:

| Variable | Default Value | Description | Required in Production |
|:---|:---|:---|:---|
| `DB_NAME` | `capsule` | PostgreSQL database name | No |
| `DB_USER` | `capsule_user` | Database master username | No |
| `DB_PASSWORD` | `capsule_pass` | Database master password | **Yes** (fails if default) |
| `DB_HOST` | `localhost` (in Docker: `postgres`) | Database host | No |
| `DB_PORT` | `5432` | Database port inside Docker | No |
| `POSTGRES_HOST_PORT` | `5432` | Host port mapped to PostgreSQL | No |
| `PORT` | `8080` | Spring application listening port | No |
| `SPRING_PROFILES_ACTIVE` | `dev` | Active Spring profile (`dev`, `demo`, `prod`, `test`) | **Yes** |
| `JWT_SECRET` | *(Example key in dev)* | HMAC-SHA256 signing secret (min 32 bytes) | **Yes** (fails if short/example) |
| `CAPSULE_FILE_ENCRYPTION_KEY` | *(Example key in dev)* | Base64-encoded 32-byte AES file encryption key | **Yes** (fails if invalid) |
| `CAPSULE_STORAGE_PATH` | `/var/capsule/storage` | Directory path for encrypted file blobs | **Yes** |
| `ADMIN_EMAIL` | `admin@capsule.lk` | Initial administrative user email | No |
| `ADMIN_PASSWORD` | `Admin@Capsule2026` | Initial administrative user password | **Yes** (fails if default) |
| `DEMO_PASSWORD` | `DemoSecretPassword2026!` | Password for demo accounts (`demo` profile) | Required in demo profile only |
| `CAPSULE_DEMO_SEED_ENABLED` | `true` | Toggle demo dataset execution | No |

---

## 6. Running Tests

### 6.1 Individual Test Class
```powershell
.\mvnw.cmd test -Dtest=DemoDataSeederIntegrationTest
```

### 6.2 Full Test Suite Verification
```powershell
.\mvnw.cmd test
```

### 6.3 Verifying Zero Test Deletions
```powershell
git diff HEAD -U0 -- src/test | Select-String '^-.*@Test'
```

---

## 7. Database Migration & Schema Rules

CAPSULE uses Flyway database migrations (`src/main/resources/db/migration`):
- **V1 through V5 are immutable**: They represent completed Phase 1 through Phase 6A schema releases and must never be altered or renamed.
- **Future schema modifications**: Must be added incrementally in `V6__...` or later.
- **Idempotency**: All migrations use `IF NOT EXISTS` constructs to safely run against existing database instances.

---

## 8. Troubleshooting

- **Port 5432 Conflict**: If a local PostgreSQL instance is already running on port 5432, update `POSTGRES_HOST_PORT=5433` in `.env`.
- **Docker Desktop Not Running**: Ensure Docker Desktop is launched and healthy before executing Testcontainers integration tests.
- **Demo Seeder Startup Failure**: Ensure `DEMO_PASSWORD` is at least 12 characters and not equal to common placeholders (`CHANGE_ME`, `password`).

---

## 9. Platform Documentation Links

- **API Integration Guide**: [docs/API_GUIDE.md](file:///c:/Users/MSI/Desktop/Sem4/Software%20Engineering/Project/backend/docs/API_GUIDE.md)
- **Demo Accounts & 10-Minute Script**: [docs/DEMO_DATA.md](file:///c:/Users/MSI/Desktop/Sem4/Software%20Engineering/Project/backend/docs/DEMO_DATA.md)
- **Deployment & Production Readiness**: [docs/DEPLOYMENT.md](file:///c:/Users/MSI/Desktop/Sem4/Software%20Engineering/Project/backend/docs/DEPLOYMENT.md)
- **Security & Authorization Matrix**: [docs/SECURITY_MATRIX.md](file:///c:/Users/MSI/Desktop/Sem4/Software%20Engineering/Project/backend/docs/SECURITY_MATRIX.md)
- **Entity Relationship Model**: [docs/ER_DIAGRAM.md](file:///c:/Users/MSI/Desktop/Sem4/Software%20Engineering/Project/backend/docs/ER_DIAGRAM.md)
- **Engineering Assumptions**: [docs/ASSUMPTIONS.md](file:///c:/Users/MSI/Desktop/Sem4/Software%20Engineering/Project/backend/docs/ASSUMPTIONS.md)
- **Requirements Traceability**: [docs/TRACEABILITY.md](file:///c:/Users/MSI/Desktop/Sem4/Software%20Engineering/Project/backend/docs/TRACEABILITY.md)
