# CAPSULE — Entity-Relationship Diagram (v5)

```mermaid
erDiagram

    users {
        uuid id PK
        varchar email UK "citext"
        varchar password_hash "BCrypt"
        varchar full_name
        varchar phone
        varchar role "PATIENT DONOR DOCTOR ADMIN"
        varchar donor_type "INDIVIDUAL PHARMACY"
        varchar nic_number "partial unique WHERE NOT NULL"
        varchar district
        numeric latitude
        numeric longitude
        varchar verification_status "PENDING APPROVED REJECTED"
        text rejection_reason
        uuid verified_by FK "admin"
        timestamptz verified_at
        boolean is_blocked
        varchar pharmacy_name
        varchar pharmacy_registration_no
        varchar pharmacy_license_no
        varchar doctor_council_reg_no
        varchar public_alias UK "PT-XXXX random"
        integer failed_login_count "default 0"
        integer resubmission_count "default 0"
        timestamptz locked_until
        timestamptz created_at
        timestamptz updated_at
    }

    refresh_tokens {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        timestamptz expires_at
        timestamptz revoked_at
        uuid replaced_by FK "self-ref"
        timestamptz created_at
    }

    stored_files {
        uuid id PK
        uuid owner_id FK
        varchar purpose "NIC PRESCRIPTION MEDICINE_PHOTO PHARMACY_LICENSE"
        varchar original_name
        varchar content_type
        bigint size_bytes
        varchar storage_key
        bytea encryption_iv
        timestamptz created_at
        timestamptz updated_at
    }

    medicine_catalog {
        uuid id PK
        varchar code UK "ONC-01 etc"
        varchar generic_name
        varchar display_name
        varchar category
        varchar indication_group
        varchar drug_class
        varchar example_brand
        varchar form_description "original text"
        varchar handling_class "A B C D"
        varchar nmra_status "REGISTERED NOT_REGISTERED UNKNOWN"
        text nmra_evidence
        varchar nmra_checked_by
        timestamptz nmra_checked_at
        boolean is_combination "default false"
        boolean active "default true"
        timestamptz created_at
        timestamptz updated_at
    }

    medicine_catalog_dosage_forms {
        uuid id PK
        uuid catalog_id FK
        varchar dosage_form "TABLET CAPSULE etc"
        timestamptz created_at
    }

    prescriptions {
        uuid id PK
        uuid patient_id FK
        varchar status "PENDING APPROVED REJECTED"
        text rejection_reason
        date issued_date
        date valid_until "issued_date plus validity-days"
        boolean urgent "default false"
        uuid verified_by FK "admin"
        timestamptz verified_at
        timestamptz created_at
        timestamptz updated_at
    }

    prescription_files {
        uuid id PK
        uuid prescription_id FK
        uuid file_id FK "UNIQUE"
        timestamptz created_at
    }

    prescription_items {
        uuid id PK
        uuid prescription_id FK
        uuid catalog_id FK
        numeric strength_value "nullable NUMERIC 15-6"
        varchar strength_unit "nullable canonical"
        varchar strength_label "nullable combo products"
        varchar dosage_form "one specific form"
        integer quantity "CHECK gt 0"
        varchar quantity_unit "TABLET CAPSULE VIAL PEN etc"
        timestamptz created_at
        timestamptz updated_at
    }

    listings {
        uuid id PK
        uuid donor_id FK "donor or approved patient"
        uuid catalog_id FK
        numeric strength_value "nullable NUMERIC 15-6"
        varchar strength_unit "nullable canonical"
        varchar strength_label "nullable combo products"
        varchar dosage_form "one specific form"
        integer quantity_total "CHECK gt 0"
        integer quantity_reserved "default 0"
        integer quantity_handed_over "default 0"
        varchar quantity_unit "TABLET CAPSULE VIAL PEN etc"
        varchar batch_number
        date expiry_date
        varchar listing_type "DONATE FAIR_PRICE"
        text price_note
        boolean packaging_sealed
        text storage_note
        varchar status "PENDING thru EXPIRED"
        text rejection_reason
        boolean special_risk_verified "default false"
        uuid special_risk_verified_by FK
        timestamptz special_risk_verified_at
        uuid verified_by FK "admin"
        timestamptz verified_at
        integer version "optimistic lock"
        timestamptz created_at
        timestamptz updated_at
    }

    listing_photos {
        uuid id PK
        uuid listing_id FK
        uuid file_id FK "UNIQUE"
        timestamptz created_at
    }

    claims {
        uuid id PK
        uuid prescription_item_id FK
        uuid listing_id FK
        uuid patient_id FK
        integer quantity_requested "CHECK gt 0"
        varchar status "REQUESTED thru ISSUE_REPORTED"
        uuid admin_id FK
        text decision_reason
        timestamptz handover_arranged_at
        text handover_note
        timestamptz patient_confirmed_at
        timestamptz donor_confirmed_at
        text issue_reason
        uuid issue_reported_by FK
        timestamptz issue_reported_at
        text cancel_reason
        uuid cancelled_by FK
        timestamptz cancelled_at
        timestamptz created_at
        timestamptz updated_at
    }

    doctor_confirmations {
        uuid id PK
        varchar target_type "PRESCRIPTION CLAIM"
        uuid target_id "polymorphic"
        uuid requested_by FK "admin"
        uuid doctor_id FK
        varchar status "PENDING CONFIRMED REJECTED"
        timestamptz decided_at
        text note
        timestamptz created_at
        timestamptz updated_at
    }

    notifications {
        uuid id PK
        uuid user_id FK
        varchar title
        text message
        varchar type
        uuid reference_id
        timestamptz read_at
        timestamptz created_at
        timestamptz updated_at
    }

    device_tokens {
        uuid id PK
        uuid user_id FK
        varchar token
        varchar platform
        timestamptz created_at
        timestamptz updated_at
    }

    reports {
        uuid id PK
        uuid reporter_id FK
        uuid reported_user_id FK
        uuid reported_listing_id FK
        uuid claim_id FK "claims"
        varchar report_type "SUSPICIOUS_LISTING SUSPICIOUS_USER"
        text description
        varchar status "OPEN REVIEWED RESOLVED DISMISSED"
        uuid reviewed_by FK
        text resolution_note
        timestamptz created_at
        timestamptz updated_at
    }

    audit_logs {
        uuid id PK
        uuid admin_id FK
        varchar action
        varchar entity_type
        uuid entity_id
        jsonb details
        timestamptz created_at
    }

    %% ── Relationships ──

    users ||--o{ refresh_tokens : "has sessions"
    users ||--o{ stored_files : "owns"
    users ||--o{ notifications : "receives"
    users ||--o{ device_tokens : "registers"
    users ||--o{ audit_logs : "admin performs"

    users ||--o{ prescriptions : "patient uploads"
    prescriptions ||--o{ prescription_files : "has"
    prescriptions ||--o{ prescription_items : "contains"
    prescription_files }o--|| stored_files : "links to"

    medicine_catalog ||--o{ medicine_catalog_dosage_forms : "allowed forms"
    medicine_catalog ||--o{ prescription_items : "references"
    medicine_catalog ||--o{ listings : "references"

    users ||--o{ listings : "creates"
    listings ||--o{ listing_photos : "has"
    listing_photos }o--|| stored_files : "links to"

    prescription_items ||--o{ claims : "fulfilled by"
    listings ||--o{ claims : "claimed from"
    users ||--o{ claims : "patient claims"
    users ||--o{ claims : "admin decides"

    users ||--o{ doctor_confirmations : "admin requests"
    users ||--o{ doctor_confirmations : "doctor decides"

    users ||--o{ reports : "reporter submits"
    users ||--o{ reports : "reported user"
    users ||--o{ reports : "admin reviews"
    listings ||--o{ reports : "reported listing"
    claims ||--o{ reports : "references claim"
```

## Key Constraints

| Table | Constraint |
|-------|-----------|
| **prescription_items / listings** | `CHECK((strength_value IS NOT NULL AND strength_unit IS NOT NULL AND strength_label IS NULL) OR (strength_label IS NOT NULL AND strength_value IS NULL AND strength_unit IS NULL))` |
| **listings** | `CHECK(quantity_reserved + quantity_handed_over <= quantity_total)` |
| **claims** | Partial UNIQUE `(prescription_item_id, listing_id)` WHERE status IN (REQUESTED, ADMIN_APPROVED, HANDOVER_ARRANGED, ISSUE_REPORTED) |
| **medicine_catalog_dosage_forms** | `UNIQUE(catalog_id, dosage_form)` |
| **device_tokens** | `UNIQUE(user_id, token)` |
| **prescription_files** | `UNIQUE(file_id)` |
| **listing_photos** | `UNIQUE(file_id)` |
| **users** | Partial UNIQUE on `nic_number WHERE nic_number IS NOT NULL` |
| **reports** | CHECK: target FK matches report_type |
| **reports** | Partial UNIQUE `(reporter_id, reported_listing_id)` WHERE status IN ('OPEN', 'REVIEWED') AND reported_listing_id IS NOT NULL |
| **reports** | Partial UNIQUE `(reporter_id, reported_user_id)` WHERE status IN ('OPEN', 'REVIEWED') AND reported_user_id IS NOT NULL |
| **audit_logs** | Append-only: trigger blocks UPDATE and DELETE |

## Claim Status Sets

| Purpose | Statuses |
|---------|----------|
| Count toward prescribed quantity | REQUESTED, ADMIN_APPROVED, HANDOVER_ARRANGED, COMPLETED |
| Block duplicate (prescription_item_id, listing_id) | REQUESTED, ADMIN_APPROVED, HANDOVER_ARRANGED, ISSUE_REPORTED |

## Strength

- **Canonical units** (DB): MG, ML, MG_PER_ML, IU, IU_PER_ML, UNITS, UNITS_PER_ML
- **Normalized on save**: g→MG (×1000), mcg→MG (÷1000), mcg/ml→MG_PER_ML (÷1000)
- **Combination products**: use `strength_label` (lowercase, no spaces, fixed order); `strength_value`/`strength_unit` are NULL
- **Non-combination**: use `strength_value` + `strength_unit`; `strength_label` is NULL

## Quantity Unit

`TABLET, CAPSULE, VIAL, PEN, BOTTLE, SACHET, AMPOULE, OTHER` — service validates compatibility with dosage_form.
