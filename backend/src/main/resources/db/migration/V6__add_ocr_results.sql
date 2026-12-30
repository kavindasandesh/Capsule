-- V6: Advisory OCR verification results for prescriptions and medicine listings.
-- Strictly excludes full extracted OCR text (SRS 4.12 REQ-10 / zero-PII policy).

CREATE TABLE IF NOT EXISTS ocr_results (
    id                 UUID PRIMARY KEY,
    subject_type       VARCHAR(32)      NOT NULL CHECK (subject_type IN ('PRESCRIPTION', 'LISTING')),
    subject_id         UUID             NOT NULL,
    verdict            VARCHAR(16)      NOT NULL CHECK (verdict IN ('PASS', 'WARN', 'FAIL')),
    ocr_available      BOOLEAN          NOT NULL DEFAULT FALSE,
    confidence         DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    advisory_notice    TEXT             NOT NULL,
    fields_json        JSONB            NOT NULL DEFAULT '[]'::jsonb,
    reasons_json       JSONB            NOT NULL DEFAULT '[]'::jsonb,
    warnings_json      JSONB            NOT NULL DEFAULT '[]'::jsonb,
    processing_time_ms INTEGER          NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ      NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ocr_results_subject
    ON ocr_results (subject_type, subject_id, created_at DESC);
