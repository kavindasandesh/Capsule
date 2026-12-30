# CAPSULE — Assumptions

This file records every assumption made during implementation. Review and update as needed.

---

## Medicine Catalog

1. **Group-type rows**: END-05 ("Insulin - rapid-acting analogues") and HAE-03 ("Coagulation factor VIII (recombinant)") are seeded as single catalog entries representing categories rather than specific INNs. Listings against them will select a specific product at listing time.

2. **Agalsidase alfa / beta (RAR-04)**: Treated as a single combined catalog entry. Both variants share handling class C and IV infusion route.

3. **Sacubitril/valsartan (CVD-01)**: Single combination entry with `is_combination = true`. Always prescribed as a fixed-dose combination. Strength expressed via `strength_label` (e.g. "24mg/26mg").

4. **Elexacaftor + tezacaftor + ivacaftor (RAR-01)**: Marked `is_combination = true`. Triple combination product. Strength expressed via `strength_label`.

5. **ORAL_GRANULES**: Added to the dosage-form enum for RAR-01 ("Oral tablet / granules"). Replaces the generic OTHER form.

6. **No NMRA = Y in data**: The dataset contains only "N" and "Unknown" NMRA values. The REGISTERED status is supported for future admin-managed entries.

7. **Coagulation factor IX (HAE-04)**: Treated as a regular catalog entry (not flagged as group-type). Its INN is specific enough.

## Dosage Form Mapping

8. **SC injection variants**: "SC injection", "SC injection (pre-filled)", "SC injection (every 2 weeks)", and "SC injection given by a clinician" all map to SC_INJECTION. Scheduling/administration detail is clinical context, not a dosage form distinction.

9. **SC pen variants**: "SC pre-filled pen / syringe", "SC pre-filled syringe / pen", and "SC pen" all map to SC_PEN. "SC pen / cartridge / vial" maps to both SC_PEN and SC_INJECTION.

10. **CVD-10 "SC injection given by a clinician" (Inclisiran)**: This is Class C (clinician-administered), so it will be rejected for listing regardless. SC_INJECTION mapping is for schema completeness.

11. **SC/IV injection**: Maps to SC_INJECTION + IV_INJECTION (all applicable forms).

12. **SC or IV infusion**: Maps to SC_INJECTION + IV_INFUSION (all applicable forms).

## Strength & Matching

13. **Strength normalization**: All mass units normalized to mg before persistence. g → ×1000, mcg → ÷1000. Concentration mcg/ml → mg/ml (÷1000). The DB stores only canonical units: MG, ML, MG_PER_ML, IU, IU_PER_ML, UNITS, UNITS_PER_ML. Values are NUMERIC(15,6) / BigDecimal, never floating point.

14. **Strength mutual exclusivity**: Exactly one representation is used per row. Either (`strength_value` IS NOT NULL AND `strength_unit` IS NOT NULL AND `strength_label` IS NULL) or (`strength_label` IS NOT NULL AND both value/unit are NULL). Enforced by a DB CHECK constraint.

15. **Combination product matching**: When `medicine_catalog.is_combination = true`, matching compares `strength_label` strings. Labels are normalized to lowercase, no spaces, fixed ingredient order (e.g. "24mg/26mg"). Non-combination matching uses catalog_id + strength_value + strength_unit + dosage_form.

16. **strength_label normalization**: Normalized to lowercase, no whitespace, slashes between ingredients, ingredients in alphabetical order of their component name. E.g. "Sacubitril 24 mg / Valsartan 26 mg" → "sacubitril24mg/valsartan26mg". This canonical form ensures matching reliability.

## Quantity & Dosage

17. **quantity_unit**: Quantities on listings and prescription_items are counts of a dispensing unit (TABLET, CAPSULE, VIAL, PEN, BOTTLE, SACHET, AMPOULE, OTHER). A service rule validates compatibility between `quantity_unit` and `dosage_form`.

18. **Dosage form validation**: The `dosage_form` on a listing or prescription_item must be one of the catalog entry's allowed dosage forms (stored in `medicine_catalog_dosage_forms`). Enforced in service and tested.

## Claims & Quantities

19. **Claim status sets**: Two defined sets:
    - **Counting toward prescribed quantity**: REQUESTED, ADMIN_APPROVED, HANDOVER_ARRANGED, COMPLETED
    - **Blocking duplicate (prescription_item_id, listing_id)**: REQUESTED, ADMIN_APPROVED, HANDOVER_ARRANGED, ISSUE_REPORTED

20. **quantity_reserved release**: Released only if the cancelled/rejected claim had reached ADMIN_APPROVED or HANDOVER_ARRANGED. Claims cancelled while still REQUESTED never had quantity reserved.

21. **Class D claim approval**: Requires a CONFIRMED doctor_confirmation targeting that claim before an admin can approve it.

22. **Patient claim ownership**: `claims.patient_id` must equal `prescription.patient_id` (via `prescription_item → prescription`). Enforced in service and tested.

23. **Self-claim prevention**: A user cannot claim their own listing (`claims.patient_id != listing.donor_id`). Enforced in service.

## Listings

24. **Donor withdrawal restriction**: A donor cannot withdraw a listing while `quantity_reserved > 0`. Enforced in service.

25. **Concurrency at claim approval**: The listing row is locked with PESSIMISTIC_WRITE, then the service re-verifies that the requested quantity is still unreserved. The `version` column (optimistic lock) is retained for other listing updates.

## Prescriptions

26. **Prescription validity**: `prescriptions.valid_until` defaults to `issued_date + capsule.prescription.validity-days` (configurable, default 180 days). Prescriptions past `valid_until` cannot be used for new claims. Set by the service at creation time.

27. **No doctor_id on prescriptions**: Doctor involvement is represented entirely by the `doctor_confirmations` table. A prescription has no direct FK to a doctor.

## Handover

28. **Admin-mediated handover (v1)**: In v1, handover is admin-mediated. After claim approval, the admin sets `handover_note` and `handover_arranged_at`. Both patient and donor confirm completion in the app. No patient contact details are ever exposed to donors. The donor sees only the medicine details and the patient's masked `public_alias`.

## Security & Identity

29. **public_alias generation**: Random `PT-` + 6 uppercase alphanumeric characters from an alphabet excluding ambiguous characters (`0`, `O`, `1`, `I`, `L`), resulting in format `PT-XXXXXX` (e.g. `PT-247K9M`), not derived from UUID. Generation and persistence retries on unique-constraint violation in an isolated transaction (`REQUIRES_NEW`) to cleanly handle collisions.

30. **Refresh token rotation**: Reusing a revoked token triggers revocation of the entire token family (all descendants via `replaced_by` chain).

31. **Audit log transactions**: Audit log entries are written in the same transaction as the admin action they record, ensuring atomicity.

32. **NIC handling (v1)**: `nic_number` is stored as plain text in v1. It is never logged and never exposed outside admin-facing DTOs. Future improvement: HMAC hash for lookups plus AES encryption for the stored value, so the plain-text NIC is only visible when an admin explicitly decrypts it.

## General

33. **Patient-as-donor**: APPROVED patients can create listings as INDIVIDUAL donors from the same account. Same handling-class restrictions as regular INDIVIDUAL donors apply (e.g. Class B rejected).

34. **File storage**: Local-disk implementation only in v1, behind a `FileStorageService` interface for future cloud migration.

35. **Price arrangement**: For FAIR_PRICE listings, price negotiation happens outside the app. `price_note` is informational only.

36. **Controlled/restricted drugs**: Excluded from v1 as stated in the spec.

37. **Notifications**: Stub implementations for FCM push and email in v1; in-app notifications fully functional.

38. **Database Role Privileges (v1)**: In v1, the application connects as the database/table owner (`capsule_user`). Introducing a dedicated, privilege-restricted application role (e.g. revoking TRUNCATE/DROP and enforcing DDL restrictions at the PostgreSQL user/grant level) is documented as a future security hardening step.

39. **API Error Format Choice**: A standardized custom `ErrorResponse` schema (`timestamp`, `status`, `error`, `message`, `path`, and `validationErrors` map) is used across all `@ControllerAdvice` handlers rather than RFC 7807 `ProblemDetail`. This ensures clean, predictable, and strongly typed JSON parsing for Flutter client models (both Flutter Mobile and Flutter Web) while keeping field-level validation errors intuitive. Adoption of RFC 7807/RFC 9457 `ProblemDetail` is documented as an alternative standard.




40. **QuantityUnit Compatibility by DosageForm**:
    Dispensing units (`quantity_unit`) are strictly validated against the item's `dosage_form` using the approved mapping matrix:
    - `TABLET` → `TABLET`
    - `CAPSULE` → `CAPSULE`
    - `ORAL_SOLUTION` → `BOTTLE`
    - `ORAL_GRANULES` → `SACHET`, `BOTTLE`
    - `SC_INJECTION` → `VIAL`, `AMPOULE`
    - `IV_INJECTION` → `VIAL`, `AMPOULE`
    - `IM_INJECTION` → `VIAL`, `AMPOULE`
    - `SC_PEN` → `PEN`
    - `IV_INFUSION` → `VIAL`
    - `INHALATION` → `VIAL`, `AMPOULE`, `BOTTLE`
    - `IMPLANT` → `OTHER`
    Quantities represent discrete counts of that unit.

41. **Prescription Files and Ownership**:
    Each prescription submission must include 1 to 5 file IDs referencing pre-uploaded `stored_files` rows with `purpose = PRESCRIPTION` owned by the patient. Files cannot be shared or re-used across multiple prescriptions.

42. **Encrypted File Storage & Privacy**:
    Files are stored on local disk under a sandboxed directory configured via `capsule.storage.path` and mapped to a Docker volume (`storage_data`). Every file is encrypted using AES-256-GCM with a random 12-byte IV per file and the file's UUID as Additional Authenticated Data (AAD). Download access is strictly limited to the file owner and `ADMIN` users; unauthorized requests receive HTTP 404 (not 403) to prevent ID enumeration. Admin downloads automatically record an immutable `audit_logs` entry.

43. **Orphaned File Storage Cleanup**:
    Uploaded files that are not subsequently attached to any prescription or listing are considered orphans. The scheduled background job `OrphanFileCleanupJob` runs daily at 03:00 (`Asia/Colombo`) to prune unattached stored files older than `capsule.storage.orphan-retention-days` (default 7 days).

44. **Special-Risk Listing Verification (Class D)**:
    Listings for medicines categorized under handling class D (special-risk oral medicines, e.g. teratogenic agents like lenalidomide) must have `special_risk_verified = true` confirmed by an administrator before the listing can transition to `APPROVED`. Attempting to approve a Class D listing without prior or concurrent special-risk verification is rejected with HTTP 400.

45. **Transactional Audit Logging for Admin Mutations**:
    All administrative mutation endpoints (approvals, rejections, user blocks/unblocks, catalog mutations, and doctor confirmation requests) record immutable entries in the `audit_logs` table within the same database transaction in the service layer. The audit entry details are strictly sanitized to include only relevant entity/user IDs, the action name, and decision rationale (never full request bodies, credentials, tokens, or raw NIC identifiers). If the audit insert fails, the active database transaction is rolled back completely.

46. **Doctor Confirmation Polymorphic Targets and Lifecycle**:
    The `doctor_confirmations` entity supports polymorphic targets (`PRESCRIPTION` and `CLAIM`). When an administrator requires clinical validation for an ambiguous prescription or claim, a confirmation is routed to a verified `DOCTOR`. The assigned doctor can review the details, inspect associated files, and either confirm or reject the request with clinical rationale.

47. **User Verification Document Pre-requisites**:
    Administrative approval of user accounts requires verified supporting documents: any user approval requires at least one uploaded document with `purpose = NIC`. In addition, donors registered with `donor_type = PHARMACY` must also have at least one uploaded document with `purpose = PHARMACY_LICENSE` before administrative approval is permitted (HTTP 400 if missing).

48. **Mandatory Non-Blank Administrative Rejection Reasons**:
    Rejection of users, prescriptions, and donor listings strictly requires a non-blank decision rationale provided in the request body (`reason`). The sanitized rationale is permanently stored in the respective table's `rejection_reason` column and recorded in the audit trail.

49. **Administrative Self and Peer Blocking Safeguards & Token Revocation**:
    An administrator cannot block their own account or another account holding the `ADMIN` role (HTTP 400). Blocking any user immediately revokes and purges all active refresh tokens associated with that user account.

50. **Clinical Document Access for Assigned Doctors**:
    A verified `DOCTOR` who is assigned a pending confirmation request for a prescription is granted read access to stream that specific prescription's attached documents (strictly restricted to `purpose = PRESCRIPTION`). Access to non-prescription documents (such as patient NIC files) or access by any other unassigned practitioner is denied with HTTP 404 to avoid information disclosure.

51. **Approved Listing Modification Lifecycle**:
    Once a listing is `APPROVED`, modifications to critical medical or inventory attributes (`expiry_date`, `batch_number`, `strength_value`, `strength_unit`, `strength_label`, `dosage_form`, or `quantity_total`) immediately reset the listing status to `PENDING` and clear prior verification metadata (`verified_by`, `verified_at`, and Class D `special_risk_verified` metadata), requiring re-verification by an administrator. Editing any listing while `quantity_reserved > 0` is prohibited and rejected with HTTP 409 Conflict.

52. **Doctor Confirmation Constraints & Prescription Approval Gating**:
    Doctor confirmations can only be assigned to approved medical practitioners (`role = DOCTOR` and `verification_status = APPROVED`). An administrator cannot approve a prescription while a confirmation for that prescription remains `PENDING` (HTTP 409 Conflict). Submitting duplicate pending confirmation requests for the same target and practitioner is rejected with HTTP 409 Conflict.



53. **Prescription Urgency Queue Ordering vs Listing Matching**:
    Urgency (`urgent` boolean flag) is strictly a clinical property of the medical prescription, not of an individual medicine listing. Therefore, urgency does not influence the ranking score of candidate listings during smart matching. Instead, urgency governs priority queue ordering: the administrator's pending-claims queue (`GET /api/v1/admin/claims/pending`) and the donor's incoming request queue (`GET /api/v1/donor/requests`) sort urgent requests first (`urgent = true`), followed deterministically by creation timestamp ascending (oldest first).

54. **Remaining Need Accounting and Counting Statuses**:
    A prescription item's remaining need is computed as the item's prescribed quantity minus the sum of `quantity_requested` across all claims for that item in statuses `REQUESTED`, `ADMIN_APPROVED`, `HANDOVER_ARRANGED`, `COMPLETED`, or `ISSUE_REPORTED`. Claims in `ISSUE_REPORTED` continue to count toward remaining need to prevent duplicate claiming during ongoing dispute investigation. Claims in `ADMIN_REJECTED` or `CANCELLED` release need back to the patient.

55. **Smart Matching Candidate Eligibility & Ranking Hierarchy**:
    Candidate listings for a prescription item must satisfy all matching constraints: status `APPROVED`, unreserved quantity > 0, expiry date greater than current date plus handover buffer (default 14 days), donor verified and active, donor not equal to the patient, identical medicine catalog code, identical dosage form, identical quantity unit, and exact strength matching (numerical value and unit for single entities, or case-insensitive label matching for combination medicines). Candidates are ranked strictly by: (1) coverage (unreserved quantity >= remaining need first), (2) Haversine geographic distance ascending (missing coordinates placed last), (3) earliest expiration date ascending (FEFO), and (4) deterministic tie-break by listing UUID ascending.

56. **Two-Party Handover Confirmation and Inventory Settlement**:
    Medicine handover completion requires physical receipt confirmation from both parties (`patientConfirmedAt` and `donorConfirmedAt`). Either party can confirm handover once the claim reaches `HANDOVER_ARRANGED`. Confirmations are idempotent per party. When both confirmations are recorded, a pessimistic write lock is acquired on the listing, the claim status transitions to `COMPLETED`, reserved quantity is deducted, and handed over quantity is incremented. If total handed over equals total listing quantity, the listing completes; otherwise, if unreserved quantity remains and the listing has not expired, the listing automatically returns to `APPROVED`.

57. **Handover Dispute Freezing & Administrative Resolution**:
    Either party may report an issue on a claim in `ADMIN_APPROVED` or `HANDOVER_ARRANGED`, placing the claim into `ISSUE_REPORTED` and freezing inventory reservations. An administrator can resolve the issue with either `CANCEL` (which releases reserved listing inventory and marks the claim `CANCELLED`) or `RESUME` (which restores the claim to `HANDOVER_ARRANGED` for continued handover).

58. **User Account Suspension Cascade**:
    When an administrator blocks a user account, any active `REQUESTED` claims initiated by or against that user are immediately `CANCELLED` with inventory released. Claims that are already `ADMIN_APPROVED` or `HANDOVER_ARRANGED` are transitioned to `ISSUE_REPORTED` for administrative investigation. In addition, all `APPROVED` listings belonging to the blocked user that have zero current reservations (`quantity_reserved = 0`) are automatically set to `WITHDRAWN`. Affected parties receive immediate in-app notifications.

59. **Strict Multi-Role Privacy Masking**:
    All patient identity attributes (full name, phone, email, NIC, street address, prescription identifiers, and file attachments) are strictly hidden from donors and reviewing doctors. Donors and doctors only observe the patient's random `public_alias`. Similarly, patient-facing match and claim responses conceal donor contact details (phone, email, NIC, and personal name), presenting only the donor's district, distance, donor type, and registered pharmacy name where applicable.

60. **In-Transaction In-App Notifications & Decoupled Push Stubs**:
    Internal in-app notifications (`NotificationService.create`) are persisted within the same database transaction as the governing business event. External delivery stubs (`FcmPushSender` and `EmailSender`) are triggered via `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` with sanitized logs indicating notification type only. External delivery failures never impact or roll back the primary database transaction.

61. **Canonical Endpoint Paths Under `/api/v1`**:
    All Phase 5 endpoints use strict canonical paths under `/api/v1` without redundant root aliases or role-duplicated mutation paths:
    - Medicine listing search is canonically served at `GET /api/v1/listings/search`.
    - Counterparty handover confirmation is canonically served at `POST /api/v1/claims/{id}/confirm-handover`.
    - Handover dispute reporting is canonically served at `POST /api/v1/claims/{id}/report-issue`.
    Access to listings search is restricted to authenticated, approved, and unblocked users (`PATIENT` or `DONOR`), returning minimal DTOs (`MatchedListingResponse`) with complete donor contact masking. Common claim handover and dispute endpoints are accessible to authenticated counterparties and authenticate the user's role and party involvement dynamically.

62. **Handover Confirmation Concurrency & Race Condition Prevention**:
    Handover confirmations from patient and donor (`confirmHandoverByParty`) utilize pessimistic write locking on the claim entity (`findByIdWithPessimisticLock`). This guarantees serialized execution and prevents lost-update anomalies when both counterparties submit physical handover confirmations simultaneously.

63. **Scheduled Background Jobs and Audit Isolation**:
    Automated background tasks in `com.capsule.jobs` execute as automated system maintenance routines without acting on behalf of a specific human administrator. Consequently, system-driven actions (such as automated request timeout cancellation via `StaleClaimRequestJob` and automated listing expiration via `ListingExpiryJob`) do not write to the `audit_logs` table (which is reserved exclusively for traceable administrative user actions). System transitions set `cancelled_by = null`, `issue_reported_by = null`, and issue system notifications to affected parties with appropriate public alias masking.

64. **Prescription Non-Resubmission**:
    Prescriptions rejected during medical/administrative verification cannot be edited or resubmitted in place. Patients must submit a new prescription with updated file documentation to ensure audit integrity of clinical history.

65. **User Verification Resubmission Policy**:
    Users whose identity verification is rejected by an administrator can resubmit their verification via `POST /api/v1/users/me/resubmit` up to a maximum of 3 attempts (`capsule.verification.max-resubmissions = 3`). Resubmission requires at least one newly uploaded NIC document created strictly after the user's rejection timestamp (`verified_at`). Upon successful resubmission, the user's status resets to `PENDING`, previous rejection reasons and verification metadata are cleared, and `resubmission_count` increments.

66. **User Reports and Administrative Lifecycle**:
    Users can submit reports (`SUSPICIOUS_LISTING` or `SUSPICIOUS_USER`) with rate limiting (max 10/day) and partial unique constraints preventing duplicate active reports. Resolving a report with `REJECT_LISTING` directly transitions the listing to `REJECTED` status and sets the rejection note. Resolving with `BLOCK_USER` initiates the comprehensive account suspension cascade from Phase 5. All report resolutions record an audit log in the same transaction and notify the reporter with generic non-identifying messaging.

67. **Admin Summary Reports Aggregation via Native SQL**:
    All management summary reports (`/api/v1/admin/reports/...`) utilize native SQL queries via `JdbcTemplate` to perform in-database grouping and aggregation without hydrating JPA entities into heap memory. Date range filtering enforces a maximum interval of 366 days (defaulting to 30 days when omitted).

68. **Strict Jackson Deserialization (Mass Assignment Prevention)**:
    `spring.jackson.deserialization.fail-on-unknown-properties` is enabled (`true`). Request payloads containing unmapped or privileged fields (e.g. `role`, `verificationStatus`, `isBlocked`, `verifiedBy`) fail deserialization immediately with HTTP 400 Bad Request ("Unrecognized field: ...") via `GlobalExceptionHandler`, preventing mass assignment at the gateway layer.

69. **In-Memory Fixed-Window Rate Limiting**:
    Authentication routes (`/api/v1/auth/login`, `/api/v1/auth/register`, `/api/v1/auth/refresh`) enforce dual-tier fixed-window rate limits (per-IP and per-account/email) returning HTTP 429 Too Many Requests with standard `Retry-After` headers. In-memory tracking (`RateLimiterService`) uses a single bounded, expiring Caffeine cache storing `WindowState(long windowStartMillis, int count)` records updated atomically via `Cache.asMap().compute(key, ...)`. This fixed-window algorithm guarantees atomic checks and increments without cache drift or race conditions under high concurrency. Reverse proxy client IP forwarding is respected when `capsule.security.trust-proxy = true` via `X-Forwarded-For`. A distributed rate limiter (e.g., Redis) is planned for multi-replica deployments.

70. **Account Lockout vs Email Rate Limiting Defense**:
    Authentication abuse is defended at two distinct levels: sliding-window email rate limiting provides short-term throttling against automated credential stuffing without locking the victim's account, while persistent failed-attempt tracking triggers administrative account locking (`is_blocked = true`) after exceeding defined thresholds.

71. **Explicit Public Allowlist and Strict Zero-Trust Authorization**:
    Only explicitly listed endpoints are accessible unauthenticated: `/api/v1/auth/register`, `/api/v1/auth/login`, `/api/v1/auth/refresh`, `/api/v1/auth/logout`, `/actuator/health`, and Swagger/OpenAPI docs in dev profiles. All other endpoints strictly require a valid JWT Bearer token and reject unauthenticated requests with HTTP 401 Unauthorized. Handler mapping sweeps automatically assert that any new unclassified endpoint fails the authorization test suite.

---

## Client Notes (For Flutter Mobile Team)

72. **Strict Request Body Validation & Mass Assignment Protection**:
    - The backend enforces strict deserialization (`fail-on-unknown-properties: true`).
    - Sending any unrecognized, misspelled, or obsolete JSON field in request bodies will immediately result in **HTTP 400 Bad Request** (`Unrecognized field "..."`).
    - Do not pass metadata or server-generated fields (such as `id`, `createdAt`, `updatedAt`, `status`, `role`, `isBlocked`, `verificationStatus`, etc.) back in update or creation payloads. Only send the exact fields specified in request schemas.

73. **Rate Limiting & Throttling (HTTP 429 Too Many Requests)**:
    - Authentication routes (`/api/v1/auth/login`, `/api/v1/auth/register`, `/api/v1/auth/refresh`) are rate limited per IP and per account (email).
    - When throttled, the server returns **HTTP 429 Too Many Requests** accompanied by a standard **`Retry-After: <seconds>`** response header.
    - The client application must inspect the `Retry-After` header and wait for the specified number of seconds before allowing the user to retry, presenting a clear cooldown countdown in the UI.

74. **Explicit Public Allowlist (Unauthenticated Endpoints)**:
    - Only the following endpoints are accessible without a Bearer token:
      - `POST /api/v1/auth/register` (User registration)
      - `POST /api/v1/auth/login` (User login / access token generation)
      - `POST /api/v1/auth/refresh` (Refresh access token via refresh token)
      - `POST /api/v1/auth/logout` (Revoke refresh token)
      - `GET /api/v1/health` (Application health check)
      - `/actuator/health` (Infrastructure health probe)
      - `/swagger-ui/**`, `/v3/api-docs/**` (API documentation — only available in `dev` profile; disabled/404 in `prod`)
    - **All other endpoints** strictly require an `Authorization: Bearer <token>` header; missing or invalid tokens return **HTTP 401 Unauthorized**.

## Phase 6B Hardening & Part 2 Deliverables

75. **Rate Limiting Reverse Proxy Hop Traversal**:
    When `capsule.security.trust-proxy = true`, the client IP is extracted from the right side of the `X-Forwarded-For` header rather than the leftmost value. The index is determined by `capsule.security.trusted-proxy-hops` (defaulting to 1). This prevents spoofing attacks where an attacker prepends arbitrary fake IPs to the `X-Forwarded-For` chain.

76. **Dynamic Rate Limiter Cache Expiry with Safety Margin**:
    The rate limiter's internal Caffeine cache expiration is dynamically calculated at startup from the maximum configured rate limit window (`max(ipLimitWindow, emailLimitWindow)`) plus a configurable safety margin (defaulting to 60 seconds). If the configured cache expiration is shorter than the longest window plus margin, startup validation fails fast to prevent premature key eviction.

77. **Production Profile Strict Rate Limit Enforcement**:
    `ProductionProfileValidator` requires `capsule.security.rate-limit.enabled` to be explicitly set to `true` when running under the `prod` profile, failing application startup if rate limiting is disabled.

78. **Synthetic Demo Dataset Integrity**:
    `DemoDataSeeder` runs exclusively under the `demo` profile (or when `capsule.demo.seed.enabled=true`). All generated users, listings, claims, and reports are populated with valid synthetic relationships (including real PNG byte images for identity documents and medicine photos). Shelf-life validations, doctor confirmations for Class D medicines, and claim concurrency sequencing rules are enforced cleanly during data loading.

80. **Dynamic Happy Path Smoke Verification (`scripts/smoke-test.ps1`)**:
    Executes a dynamic, stateful lifecycle against the running demo container stack using unique timestamp-suffixed accounts. The workflow covers multi-part binary file uploads (PNG magic bytes), administrative user approvals, prescription submission and approval, listing creation with photos and approval, smart matching candidate verification, claim generation, administrative claim approval and handover arrangement, two-party physical receipt confirmations, and assertions of final COMPLETED status, inventory adjustments (available and handed-over quantities), notification deliveries, and strict zero-PII masking (`PT-XXXXXX` public alias).

81. **Elimination of Tracked Default Credentials**:
    Hardcoded default credentials (such as example admin or demo passwords) are forbidden in all git-tracked files. The application reads runtime credentials via environment variables (`ADMIN_PASSWORD`, `DEMO_PASSWORD`), and CI / verification suites enforce empty results on cached git scans for known placeholders.

82. **Documentation Example Provenance & JSON Validity Verification**:
    All 29 JSON request/response payloads in `docs/API_GUIDE.md` are captured from real HTTP interactions against the live demo stack via `scripts/smoke-test.ps1 -SaveExamples` and saved to `docs/examples/`. `ApiGuideDocumentationTest.java` verifies that every JSON code block in `docs/API_GUIDE.md` equals a file in `docs/examples/`, every file in `docs/examples/` is represented in the guide, every top-level property across all examples is defined in `docs/openapi.json` schemas, and all examples are free of raw tokens, secrets, and unauthorized email domains.

83. **Authoritative Traceability Matrix & Documentation Path Verification**:
    `docs/traceability.yml` and `docs/TRACEABILITY.md` maintain a 1:1 mapping of all functional (FR1–FR13) and non-functional (NFR1–NFR8) requirements. `TraceabilityTest.java` reflectively guarantees that every referenced Spring MVC endpoint exists, every referenced test method exists by exact name, and all documentation paths referenced in notes exist on disk. Transport encryption (NFR1/NFR8) requires an external TLS reverse proxy (example in `docs/DEPLOYMENT.md`) as the container stack does not bundle a TLS proxy; NIC numbers remain plain text in v1 (NFR1 marked PARTIAL). Claim approval performs pessimistic write lock reservation on listing inventory; claim creation (REQUESTED) reserves no inventory (FR7).






