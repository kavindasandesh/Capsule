-- ============================================================================
-- CAPSULE V1 Initial Database Schema Migration
-- ============================================================================

-- 1. Enable Required Extensions
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";
CREATE EXTENSION IF NOT EXISTS "citext";
CREATE EXTENSION IF NOT EXISTS "pg_trgm";

-- 2. USERS TABLE
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email CITEXT NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    phone VARCHAR(50),
    role VARCHAR(50) NOT NULL CHECK (role IN ('PATIENT', 'DONOR', 'DOCTOR', 'ADMIN')),
    donor_type VARCHAR(50) CHECK (donor_type IS NULL OR donor_type IN ('INDIVIDUAL', 'PHARMACY')),
    nic_number VARCHAR(50),
    district VARCHAR(100),
    latitude NUMERIC(10, 7),
    longitude NUMERIC(10, 7),
    verification_status VARCHAR(50) NOT NULL DEFAULT 'PENDING' CHECK (verification_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    rejection_reason TEXT,
    verified_by UUID REFERENCES users(id) ON DELETE SET NULL,
    verified_at TIMESTAMPTZ,
    is_blocked BOOLEAN NOT NULL DEFAULT FALSE,
    pharmacy_name VARCHAR(255),
    pharmacy_registration_no VARCHAR(100),
    pharmacy_license_no VARCHAR(100),
    doctor_council_reg_no VARCHAR(100),
    public_alias VARCHAR(50) UNIQUE,
    failed_login_count INTEGER NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX idx_users_nic_number_unique ON users(nic_number) WHERE nic_number IS NOT NULL;
CREATE INDEX idx_users_role ON users(role);
CREATE INDEX idx_users_verification_status ON users(verification_status);
CREATE INDEX idx_users_is_blocked ON users(is_blocked);

-- 3. REFRESH TOKENS TABLE
CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    replaced_by UUID REFERENCES refresh_tokens(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens(user_id);

-- 4. STORED FILES TABLE
CREATE TABLE stored_files (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    purpose VARCHAR(50) NOT NULL CHECK (purpose IN ('NIC', 'PRESCRIPTION', 'MEDICINE_PHOTO', 'PHARMACY_LICENSE')),
    original_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT NOT NULL,
    storage_key VARCHAR(500) NOT NULL,
    encryption_iv BYTEA NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_stored_files_owner_id ON stored_files(owner_id);

-- 5. MEDICINE CATALOG TABLE
CREATE TABLE medicine_catalog (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(50) NOT NULL UNIQUE,
    generic_name VARCHAR(255) NOT NULL,
    display_name VARCHAR(255) NOT NULL,
    category VARCHAR(100) NOT NULL,
    indication_group VARCHAR(255),
    drug_class VARCHAR(255),
    example_brand VARCHAR(255),
    form_description VARCHAR(255),
    handling_class VARCHAR(10) NOT NULL CHECK (handling_class IN ('A', 'B', 'C', 'D')),
    nmra_status VARCHAR(50) NOT NULL CHECK (nmra_status IN ('REGISTERED', 'NOT_REGISTERED', 'UNKNOWN')),
    nmra_evidence TEXT,
    nmra_checked_by VARCHAR(255),
    nmra_checked_at TIMESTAMPTZ,
    is_combination BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_medicine_catalog_trgm_generic ON medicine_catalog USING gin (generic_name gin_trgm_ops);
CREATE INDEX idx_medicine_catalog_trgm_display ON medicine_catalog USING gin (display_name gin_trgm_ops);
CREATE INDEX idx_medicine_catalog_handling_class ON medicine_catalog(handling_class);
CREATE INDEX idx_medicine_catalog_nmra_status ON medicine_catalog(nmra_status);
CREATE INDEX idx_medicine_catalog_active ON medicine_catalog(active);

-- 6. MEDICINE CATALOG DOSAGE FORMS (Set of allowed dosage forms per catalog entry)
CREATE TABLE medicine_catalog_dosage_forms (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    catalog_id UUID NOT NULL REFERENCES medicine_catalog(id) ON DELETE CASCADE,
    dosage_form VARCHAR(50) NOT NULL CHECK (dosage_form IN (
        'TABLET', 'CAPSULE', 'ORAL_SOLUTION', 'ORAL_GRANULES',
        'SC_INJECTION', 'SC_PEN', 'IV_INFUSION', 'IV_INJECTION',
        'IM_INJECTION', 'INHALATION', 'IMPLANT'
    )),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_catalog_dosage_form UNIQUE (catalog_id, dosage_form)
);

CREATE INDEX idx_catalog_dosage_forms_catalog ON medicine_catalog_dosage_forms(catalog_id);

-- 7. PRESCRIPTIONS TABLE
CREATE TABLE prescriptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    rejection_reason TEXT,
    issued_date DATE NOT NULL,
    valid_until DATE NOT NULL,
    urgent BOOLEAN NOT NULL DEFAULT FALSE,
    verified_by UUID REFERENCES users(id) ON DELETE SET NULL,
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_prescriptions_patient_id ON prescriptions(patient_id);
CREATE INDEX idx_prescriptions_status ON prescriptions(status);
CREATE INDEX idx_prescriptions_valid_until ON prescriptions(valid_until);

-- 8. PRESCRIPTION FILES TABLE
CREATE TABLE prescription_files (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    prescription_id UUID NOT NULL REFERENCES prescriptions(id) ON DELETE CASCADE,
    file_id UUID NOT NULL UNIQUE REFERENCES stored_files(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_prescription_files_prescription_id ON prescription_files(prescription_id);

-- 9. PRESCRIPTION ITEMS TABLE
CREATE TABLE prescription_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    prescription_id UUID NOT NULL REFERENCES prescriptions(id) ON DELETE CASCADE,
    catalog_id UUID NOT NULL REFERENCES medicine_catalog(id) ON DELETE RESTRICT,
    strength_value NUMERIC(15, 6),
    strength_unit VARCHAR(50) CHECK (strength_unit IS NULL OR strength_unit IN (
        'MG', 'ML', 'MG_PER_ML', 'IU', 'IU_PER_ML', 'UNITS', 'UNITS_PER_ML'
    )),
    strength_label VARCHAR(100),
    dosage_form VARCHAR(50) NOT NULL CHECK (dosage_form IN (
        'TABLET', 'CAPSULE', 'ORAL_SOLUTION', 'ORAL_GRANULES',
        'SC_INJECTION', 'SC_PEN', 'IV_INFUSION', 'IV_INJECTION',
        'IM_INJECTION', 'INHALATION', 'IMPLANT'
    )),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    quantity_unit VARCHAR(50) NOT NULL CHECK (quantity_unit IN (
        'TABLET', 'CAPSULE', 'VIAL', 'PEN', 'BOTTLE', 'SACHET', 'AMPOULE', 'OTHER'
    )),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_prescription_items_strength CHECK (
        (strength_value IS NOT NULL AND strength_unit IS NOT NULL AND strength_label IS NULL)
        OR
        (strength_label IS NOT NULL AND strength_value IS NULL AND strength_unit IS NULL)
    )
);

CREATE INDEX idx_prescription_items_prescription_id ON prescription_items(prescription_id);
CREATE INDEX idx_prescription_items_catalog_id ON prescription_items(catalog_id);

-- 10. LISTINGS TABLE
CREATE TABLE listings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    donor_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    catalog_id UUID NOT NULL REFERENCES medicine_catalog(id) ON DELETE RESTRICT,
    strength_value NUMERIC(15, 6),
    strength_unit VARCHAR(50) CHECK (strength_unit IS NULL OR strength_unit IN (
        'MG', 'ML', 'MG_PER_ML', 'IU', 'IU_PER_ML', 'UNITS', 'UNITS_PER_ML'
    )),
    strength_label VARCHAR(100),
    dosage_form VARCHAR(50) NOT NULL CHECK (dosage_form IN (
        'TABLET', 'CAPSULE', 'ORAL_SOLUTION', 'ORAL_GRANULES',
        'SC_INJECTION', 'SC_PEN', 'IV_INFUSION', 'IV_INJECTION',
        'IM_INJECTION', 'INHALATION', 'IMPLANT'
    )),
    quantity_total INTEGER NOT NULL CHECK (quantity_total > 0),
    quantity_reserved INTEGER NOT NULL DEFAULT 0 CHECK (quantity_reserved >= 0),
    quantity_handed_over INTEGER NOT NULL DEFAULT 0 CHECK (quantity_handed_over >= 0),
    quantity_unit VARCHAR(50) NOT NULL CHECK (quantity_unit IN (
        'TABLET', 'CAPSULE', 'VIAL', 'PEN', 'BOTTLE', 'SACHET', 'AMPOULE', 'OTHER'
    )),
    batch_number VARCHAR(100),
    expiry_date DATE NOT NULL,
    listing_type VARCHAR(50) NOT NULL CHECK (listing_type IN ('DONATE', 'FAIR_PRICE')),
    price_note TEXT,
    packaging_sealed BOOLEAN NOT NULL DEFAULT TRUE,
    storage_note TEXT,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING' CHECK (status IN (
        'PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'RESERVED', 'COMPLETED', 'EXPIRED'
    )),
    rejection_reason TEXT,
    special_risk_verified BOOLEAN NOT NULL DEFAULT FALSE,
    special_risk_verified_by UUID REFERENCES users(id) ON DELETE SET NULL,
    special_risk_verified_at TIMESTAMPTZ,
    verified_by UUID REFERENCES users(id) ON DELETE SET NULL,
    verified_at TIMESTAMPTZ,
    version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_listings_quantities CHECK (quantity_reserved + quantity_handed_over <= quantity_total),
    CONSTRAINT chk_listings_strength CHECK (
        (strength_value IS NOT NULL AND strength_unit IS NOT NULL AND strength_label IS NULL)
        OR
        (strength_label IS NOT NULL AND strength_value IS NULL AND strength_unit IS NULL)
    )
);

CREATE INDEX idx_listings_donor_id ON listings(donor_id);
CREATE INDEX idx_listings_catalog_id ON listings(catalog_id);
CREATE INDEX idx_listings_status ON listings(status);
CREATE INDEX idx_listings_expiry_date ON listings(expiry_date);
CREATE INDEX idx_listings_matching ON listings(catalog_id, dosage_form, status, expiry_date);
CREATE INDEX idx_listings_approved_partial ON listings(catalog_id, dosage_form, expiry_date) WHERE status = 'APPROVED';

-- 11. LISTING PHOTOS TABLE
CREATE TABLE listing_photos (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id UUID NOT NULL REFERENCES listings(id) ON DELETE CASCADE,
    file_id UUID NOT NULL UNIQUE REFERENCES stored_files(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_listing_photos_listing_id ON listing_photos(listing_id);

-- 12. CLAIMS TABLE
CREATE TABLE claims (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    prescription_item_id UUID NOT NULL REFERENCES prescription_items(id) ON DELETE RESTRICT,
    listing_id UUID NOT NULL REFERENCES listings(id) ON DELETE RESTRICT,
    patient_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    quantity_requested INTEGER NOT NULL CHECK (quantity_requested > 0),
    status VARCHAR(50) NOT NULL DEFAULT 'REQUESTED' CHECK (status IN (
        'REQUESTED', 'ADMIN_APPROVED', 'ADMIN_REJECTED', 'HANDOVER_ARRANGED', 'COMPLETED', 'CANCELLED', 'ISSUE_REPORTED'
    )),
    admin_id UUID REFERENCES users(id) ON DELETE SET NULL,
    decision_reason TEXT,
    handover_arranged_at TIMESTAMPTZ,
    handover_note TEXT,
    patient_confirmed_at TIMESTAMPTZ,
    donor_confirmed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX idx_claims_active_duplicate ON claims(prescription_item_id, listing_id)
    WHERE status IN ('REQUESTED', 'ADMIN_APPROVED', 'HANDOVER_ARRANGED', 'ISSUE_REPORTED');

CREATE INDEX idx_claims_patient_id ON claims(patient_id);
CREATE INDEX idx_claims_listing_id ON claims(listing_id);
CREATE INDEX idx_claims_prescription_item_id ON claims(prescription_item_id);
CREATE INDEX idx_claims_status ON claims(status);

-- 13. DOCTOR CONFIRMATIONS TABLE
CREATE TABLE doctor_confirmations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    target_type VARCHAR(50) NOT NULL CHECK (target_type IN ('PRESCRIPTION', 'CLAIM')),
    target_id UUID NOT NULL,
    requested_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    doctor_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED')),
    decided_at TIMESTAMPTZ,
    note TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_doctor_confirmations_target ON doctor_confirmations(target_type, target_id);
CREATE INDEX idx_doctor_confirmations_doctor_id ON doctor_confirmations(doctor_id);
CREATE INDEX idx_doctor_confirmations_status ON doctor_confirmations(status);

-- 14. NOTIFICATIONS TABLE
CREATE TABLE notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    type VARCHAR(50) NOT NULL,
    reference_id UUID,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_notifications_user_read ON notifications(user_id, read_at);

-- 15. DEVICE TOKENS TABLE
CREATE TABLE device_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token VARCHAR(500) NOT NULL,
    platform VARCHAR(50) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_user_device_token UNIQUE (user_id, token)
);

CREATE INDEX idx_device_tokens_user_id ON device_tokens(user_id);

-- 16. REPORTS TABLE
CREATE TABLE reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    reported_user_id UUID REFERENCES users(id) ON DELETE CASCADE,
    reported_listing_id UUID REFERENCES listings(id) ON DELETE CASCADE,
    report_type VARCHAR(50) NOT NULL CHECK (report_type IN ('SUSPICIOUS_LISTING', 'SUSPICIOUS_USER')),
    description TEXT NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'REVIEWED', 'RESOLVED', 'DISMISSED')),
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    resolution_note TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_reports_target CHECK (
        (report_type = 'SUSPICIOUS_LISTING' AND reported_listing_id IS NOT NULL AND reported_user_id IS NULL)
        OR
        (report_type = 'SUSPICIOUS_USER' AND reported_user_id IS NOT NULL AND reported_listing_id IS NULL)
    )
);

CREATE INDEX idx_reports_reporter_id ON reports(reporter_id);
CREATE INDEX idx_reports_status ON reports(status);
CREATE INDEX idx_reports_type ON reports(report_type);

-- 17. AUDIT LOGS TABLE (Append-Only)
CREATE TABLE audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id UUID NOT NULL,
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_audit_logs_admin_id ON audit_logs(admin_id);
CREATE INDEX idx_audit_logs_entity ON audit_logs(entity_type, entity_id);
CREATE INDEX idx_audit_logs_created_at ON audit_logs(created_at);

-- Trigger to enforce append-only behavior on audit_logs
CREATE OR REPLACE FUNCTION trg_audit_logs_append_only()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs table is append-only: UPDATE and DELETE operations are prohibited';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_no_update_delete
BEFORE UPDATE OR DELETE ON audit_logs
FOR EACH ROW
EXECUTE FUNCTION trg_audit_logs_append_only();
