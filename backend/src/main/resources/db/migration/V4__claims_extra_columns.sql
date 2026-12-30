-- V4: Add extra audit and tracking columns to claims table
ALTER TABLE claims
    ADD COLUMN IF NOT EXISTS issue_reason TEXT,
    ADD COLUMN IF NOT EXISTS issue_reported_by UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS issue_reported_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS cancel_reason TEXT,
    ADD COLUMN IF NOT EXISTS cancelled_by UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS cancelled_at TIMESTAMPTZ;
