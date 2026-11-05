-- 1. Block TRUNCATE on audit_logs
CREATE OR REPLACE FUNCTION fn_audit_logs_no_truncate()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs table is append-only: TRUNCATE is prohibited';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_no_truncate
BEFORE TRUNCATE ON audit_logs
FOR EACH STATEMENT
EXECUTE FUNCTION fn_audit_logs_no_truncate();

-- 2. Dosage form must be one of the catalog entry's allowed forms
ALTER TABLE prescription_items
    ADD CONSTRAINT fk_prescription_items_catalog_form
    FOREIGN KEY (catalog_id, dosage_form)
    REFERENCES medicine_catalog_dosage_forms (catalog_id, dosage_form) ON DELETE RESTRICT;

ALTER TABLE listings
    ADD CONSTRAINT fk_listings_catalog_form
    FOREIGN KEY (catalog_id, dosage_form)
    REFERENCES medicine_catalog_dosage_forms (catalog_id, dosage_form) ON DELETE RESTRICT;

-- 3. Value checks
ALTER TABLE prescription_items ADD CONSTRAINT chk_prescription_items_strength_positive
    CHECK (strength_value IS NULL OR strength_value > 0);
ALTER TABLE listings ADD CONSTRAINT chk_listings_strength_positive
    CHECK (strength_value IS NULL OR strength_value > 0);
ALTER TABLE prescription_items ADD CONSTRAINT chk_prescription_items_label_format
    CHECK (strength_label IS NULL OR (strength_label = lower(strength_label) AND strength_label !~ '\s'));
ALTER TABLE listings ADD CONSTRAINT chk_listings_label_format
    CHECK (strength_label IS NULL OR (strength_label = lower(strength_label) AND strength_label !~ '\s'));
ALTER TABLE prescriptions ADD CONSTRAINT chk_prescriptions_validity
    CHECK (valid_until >= issued_date);
ALTER TABLE stored_files ADD CONSTRAINT chk_stored_files_size CHECK (size_bytes > 0);
ALTER TABLE stored_files ADD CONSTRAINT uq_stored_files_storage_key UNIQUE (storage_key);
ALTER TABLE users ADD CONSTRAINT chk_users_latitude
    CHECK (latitude IS NULL OR latitude BETWEEN -90 AND 90);
ALTER TABLE users ADD CONSTRAINT chk_users_longitude
    CHECK (longitude IS NULL OR longitude BETWEEN -180 AND 180);

-- 4. Reports and stored files must not be cascade-deleted with users or listings
ALTER TABLE reports DROP CONSTRAINT reports_reported_user_id_fkey;
ALTER TABLE reports ADD CONSTRAINT reports_reported_user_id_fkey
    FOREIGN KEY (reported_user_id) REFERENCES users(id) ON DELETE RESTRICT;
ALTER TABLE reports DROP CONSTRAINT reports_reported_listing_id_fkey;
ALTER TABLE reports ADD CONSTRAINT reports_reported_listing_id_fkey
    FOREIGN KEY (reported_listing_id) REFERENCES listings(id) ON DELETE RESTRICT;
ALTER TABLE reports DROP CONSTRAINT reports_reporter_id_fkey;
ALTER TABLE reports ADD CONSTRAINT reports_reporter_id_fkey
    FOREIGN KEY (reporter_id) REFERENCES users(id) ON DELETE RESTRICT;
ALTER TABLE stored_files DROP CONSTRAINT stored_files_owner_id_fkey;
ALTER TABLE stored_files ADD CONSTRAINT stored_files_owner_id_fkey
    FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE RESTRICT;

-- 5. One pending confirmation request per target and doctor
CREATE UNIQUE INDEX idx_doctor_confirmations_pending
    ON doctor_confirmations (target_type, target_id, doctor_id)
    WHERE status = 'PENDING';
