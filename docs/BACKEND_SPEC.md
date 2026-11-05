You are a senior backend engineer. Build the complete backend and PostgreSQL database for CAPSULE, a medicine-sharing platform for Sri Lanka that connects verified patients with verified donors (individuals and pharmacies). Admins verify every user, prescription and medicine listing before anything becomes visible or claimable. A Flutter mobile app and a Flutter Web admin panel will consume this REST API, so the API contract must be clean, consistent and documented.

Reference files in the repo (read both first):
- docs/Mini_Project_Proposal.pdf : requirements FR1-FR13, non-functional requirements, architecture, security and safety rules
- data/Medicines_Data.xlsx : approved medicine list (87 rows) used to seed the catalog

## WORKING METHOD
1. First write an implementation plan and an ER diagram (Mermaid, saved in docs/) and WAIT for my approval.
2. Then build in the phases listed at the end, one at a time. After each phase: build, run tests, show results, and stop for my review.
3. Do not add features beyond the proposal. Record every assumption in docs/ASSUMPTIONS.md and continue.

## TECH STACK
- Java 21, Spring Boot 3.x, Maven
- Spring Web, Spring Security (stateless JWT, role-based), Spring Data JPA, Bean Validation, Spring AOP, Spring Scheduling
- PostgreSQL 16 is the database. Schema is managed ONLY by Flyway migrations; set spring.jpa.hibernate.ddl-auto=validate.
- springdoc-openapi (Swagger UI), Lombok, JUnit 5, Mockito, Testcontainers (PostgreSQL)
- docker-compose.yml with services: postgres, pgadmin, app. Provide a multi-stage Dockerfile and .env.example.
- Base package com.capsule; layers: controller, service, repository, domain, dto, security, config, exception. Controllers never return JPA entities; use DTOs.
- Config through environment variables and application-dev.yml / application-prod.yml. No secrets in git.

## POSTGRESQL DESIGN RULES
- UUID primary keys (gen_random_uuid()), timestamptz for all timestamps, created_at/updated_at on every table.
- Store enums as varchar with CHECK constraints (mapped with @Enumerated(EnumType.STRING)), not native PG enum types, so migrations stay easy to change.
- Email column uses citext (or a unique index on lower(email)).
- audit_logs.details and any flexible metadata use jsonb.
- Enable pg_trgm and add a GIN trigram index on medicine_catalog.generic_name/display_name for fast search and filtering.
- Add indexes for: status columns, listings (catalog_id, strength_value, strength_unit, dosage_form, status, expiry_date), claims (patient_id, listing_id, status), notifications (user_id, read_at).
- Add CHECK constraints (quantity > 0, strength_value > 0, expiry_date present), foreign keys with sensible ON DELETE behaviour, and partial indexes where useful (e.g. listings WHERE status = 'APPROVED').
- audit_logs is append-only: enforce with a trigger that blocks UPDATE and DELETE.
- Migrations named V1__..., V2__..., never edited after being applied.

## ROLES
PATIENT, DONOR (donor_type INDIVIDUAL or PHARMACY), DOCTOR, ADMIN.
- Users self-register as PATIENT or DONOR (doctors register with a council registration number and need admin verification). ADMIN is never self-registered: seed one from env vars ADMIN_EMAIL / ADMIN_PASSWORD at startup.
- A patient with spare medicine uses the donor flow from the same account once approved.

## TABLES (refine, keep normalized)
- users: email, password_hash (BCrypt), full_name, phone, role, donor_type, nic_number, district, latitude, longitude, verification_status (PENDING/APPROVED/REJECTED), rejection_reason, is_blocked, pharmacy_name, pharmacy_registration_no, pharmacy_license_no, doctor_council_reg_no
- stored_files: owner_id, purpose (NIC, PRESCRIPTION, MEDICINE_PHOTO, PHARMACY_LICENSE), original_name, content_type, size_bytes, storage_key, encryption_iv
- medicine_catalog: code (unique, e.g. ONC-01), generic_name, display_name, category, indication_group, drug_class, example_brand, dosage_form, form_description, handling_class (A/B/C/D), nmra_status (REGISTERED/NOT_REGISTERED/UNKNOWN), nmra_evidence, nmra_checked_by, nmra_checked_at, active
- prescriptions: patient_id, doctor_id, status, rejection_reason, doctor_confirmation_status, issued_date, urgent
- prescription_files, prescription_items (catalog_id, strength_value numeric, strength_unit, dosage_form, quantity)
- listings: donor_id, catalog_id, strength_value, strength_unit, dosage_form, quantity_available, batch_number, expiry_date, listing_type (DONATE / FAIR_PRICE, price arranged outside the app, optional price_note), packaging_sealed, storage_note, status (PENDING/APPROVED/REJECTED/WITHDRAWN/RESERVED/COMPLETED/EXPIRED), rejection_reason, version (optimistic lock)
- listing_photos
- claims: prescription_item_id, listing_id, patient_id, quantity_requested, status (REQUESTED/ADMIN_APPROVED/ADMIN_REJECTED/HANDOVER_ARRANGED/COMPLETED/CANCELLED/ISSUE_REPORTED), admin_id, decision_reason, patient_confirmed_at, donor_confirmed_at
- notifications, device_tokens (FCM), reports (suspicious listing/user), audit_logs

## MEDICINE CATALOG SEEDING
Write scripts/prepare_catalog.py (pandas) that turns data/Medicines_Data.xlsx into a cleaned CSV and a Flyway seed migration. Rules:
- Mapping: ID -> code; "Medicine (INN)" -> display_name; "CAPSULE handling class" -> handling_class; "NMRA registered in Sri Lanka?" -> nmra_status (Y=REGISTERED, N=NOT_REGISTERED, Unknown=UNKNOWN).
- Derive a clean lowercase generic_name for matching. Strip bracketed qualifiers (e.g. "Cladribine (oral, MS)" -> "cladribine") and handle "Sacubitril/valsartan" and "Agalsidase alfa / beta" deliberately, documenting the choice. Flag the two group-type rows (insulin analogues, coagulation factor VIII) in ASSUMPTIONS.md.
- Normalize the 22 distinct "Form / route" values into a dosage_form set (TABLET, CAPSULE, ORAL_SOLUTION, SC_INJECTION, SC_PEN, IV_INFUSION, IV_INJECTION, IM_INJECTION, INHALATION, IMPLANT, OTHER); keep the original text in form_description; put the mapping table in ASSUMPTIONS.md for my review.
- Do NOT import the long research columns (guideline status, cost signal, sources, handling note).
- Seed once through Flyway. Afterwards the catalog is changed only through admin endpoints.

## HANDLING-CLASS AND LISTING RULES (enforce in the listing service)
- Class A: allowed after normal verification.
- Class B (refrigerated, self-injected): PHARMACY donors only; reject individual donors with a clear error.
- Class C (clinician-administered): listing rejected outright.
- Class D (special-risk oral): stays PENDING until an extra admin flag confirms prescription plus pharmacist/doctor confirmation.
- nmra_status NOT_REGISTERED: reject. UNKNOWN: allowed into admin review with a visible warning flag.
- Minimum remaining shelf life configurable (capsule.listing.min-shelf-life-months, default 6). A scheduled job sets listings to EXPIRED after expiry.
- Controlled and restricted drugs are excluded in v1.

## API (REST JSON under /api/v1, one consistent error format via @ControllerAdvice, all lists paginated)
- Auth: register, login, refresh, logout. Short-lived access token plus refresh token.
- Files: multipart upload (validate type and size), download for owner and admins only.
- Patient: upload prescription with items, my prescriptions, search/filter available medicines, matches for an item, claim, track claims, confirm receipt, report issue.
- Donor: create/update/withdraw listing with photos, my listings, matching requests (patient masked), confirm handover.
- Doctor: list items awaiting my confirmation, confirm/reject.
- Admin: pending queues (users, prescriptions, listings), approve/reject with reason, request doctor confirmation, review and approve/reject claims, medicine catalog CRUD, block/unblock users, handle reports, audit log (filterable), report endpoints (pending/completed verifications, listings by status and expiry, matches and handovers completed, user reports).
- Notifications: list, mark read, register device token.
- Enforce roles with @PreAuthorize and test each rule.

## SMART MATCHING
Candidates: APPROVED, unexpired listings from non-blocked donors with the same generic name (via catalog), strength (value + unit) AND dosage form as the prescription item. Rank: (1) listings whose quantity covers the prescribed amount first, (2) distance (Haversine on latitude/longitude), (3) nearest expiry, (4) urgency flag. Unit-test the ranking. Results must return within 5 seconds for typical loads.
Claim flow: patient claims -> admin reviews both sides -> approves -> listing RESERVED -> handover arranged -> both confirm -> COMPLETED. Prevent double-claiming with optimistic locking or SELECT ... FOR UPDATE, and test concurrent claims.

## PRIVACY AND SECURITY
- Donors never see a patient's name, NIC, prescription or images; only the medicine needed and a masked identifier (e.g. PT-8F3K). Enforce in the DTO layer and test it.
- Uploaded files encrypted at rest (AES-GCM, key from env var) behind a FileStorageService interface (local-disk implementation now). Only the owner and admins can download.
- CORS for the Flutter web admin origin, security headers, strict input validation, login attempt limiting, no sensitive data in logs. Blocked or unapproved users cannot use protected features.
- Audit log written automatically for every admin approve/reject/block/catalog change via an AOP aspect or event listener (no copy-pasted logging).
- Notifications: store in-app notifications on status changes; define FcmPushSender and EmailSender interfaces with logging stub implementations.

## PHASES (stop after each)
1. Skeleton, docker-compose, Flyway V1 schema (including extensions, indexes, audit trigger), ER diagram, health endpoint, Swagger UI.
2. Users, register/login/refresh, JWT, roles, admin seeding, global exception handling, tests.
3. Encrypted file storage, prescription upload, catalog CRUD and seed migration.
4. Admin verification queues, listings with handling-class rules, doctor confirmation, audit logging.
5. Matching service, claims, admin approval, handover, concurrency safety, notifications.
6. Report endpoints, expiry job, privacy tests, OpenAPI polish, README (setup, env vars, how to run tests), Postman collection.

## QUALITY BAR
Every phase compiles, passes tests and starts with "docker compose up". Unit tests for matching, handling-class rules, status transitions and privacy masking; Testcontainers integration tests for auth and role access. No business logic in controllers.

## AMENDMENTS (these override anything above that conflicts)
1. Build the project directly in the workspace root (the folder that contains docs/ and data/). Never use a scratch or temp folder.
2. Use JDK 21. Run "java -version" first and stop if it is not 21. Use the latest stable Spring Boot 3.5.x.
3. The medicine file is data/Medicines_Data.xlsx (read with pandas/openpyxl), not CSV.
4. The dosage-form mapping must be built from the 22 actual distinct values in the "Form / route" column. The script must fail with a clear error on any unmapped value.
5. Do not force combined forms such as "Oral capsule/tablet" into one form. The catalog stores a SET of allowed dosage forms; each listing and prescription item selects one specific form from that set.
6. Patients get a random, unique public_alias (format PT-XXXX) stored on the user. Never derive it from the user's UUID.
7. Enforce the 6-month minimum shelf life only when a listing is created. Matching only requires expiry_date > today plus a configurable handover buffer (default 14 days).
8. Listings have quantity_reserved so one listing can serve several partial claims. Reserve at admin approval, mark the listing RESERVED only when nothing is left unreserved, and finalize at handover completion.
9. Match on catalog_id + strength_value + strength_unit + dosage_form, not on name strings.
10. Phase 1 gate: docker compose up works, Flyway applies V1, GET /api/v1/health returns 200, and the tables are visible in pgAdmin. V1 must include citext, pg_trgm, jsonb audit details, and the append-only audit trigger.
11. Save the ER diagram as docs/ER_DIAGRAM.md (Mermaid source) and wait for my approval before writing any code.