-- V5: Phase 6 schema changes - resubmission tracking, user reports claim linking & partial unique indexes

-- 1. Resubmission tracking on users
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS resubmission_count INTEGER NOT NULL DEFAULT 0;

-- 2. Link user reports to claims when reporting suspicious counterparty
ALTER TABLE reports
    ADD COLUMN IF NOT EXISTS claim_id UUID REFERENCES claims(id) ON DELETE SET NULL;

-- 3. Partial unique indexes so one reporter cannot have two OPEN or REVIEWED reports on the same target
CREATE UNIQUE INDEX IF NOT EXISTS idx_reports_unique_open_reviewed_listing
    ON reports (reporter_id, reported_listing_id)
    WHERE status IN ('OPEN', 'REVIEWED') AND reported_listing_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS idx_reports_unique_open_reviewed_user
    ON reports (reporter_id, reported_user_id)
    WHERE status IN ('OPEN', 'REVIEWED') AND reported_user_id IS NOT NULL;

-- 4. Indexes for background jobs and admin summary reports
CREATE INDEX IF NOT EXISTS idx_reports_created_at ON reports (created_at);
CREATE INDEX IF NOT EXISTS idx_stored_files_created_at ON stored_files (created_at);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);
CREATE INDEX IF NOT EXISTS idx_listings_expiry_date ON listings (expiry_date);
