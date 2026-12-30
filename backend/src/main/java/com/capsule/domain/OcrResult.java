package com.capsule.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Persisted advisory OCR verification verdict linked to a prescription or medicine listing.
 * Full extracted OCR text is intentionally never stored (SRS 4.12 REQ-10).
 */
@Entity
@Table(name = "ocr_results")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OcrResult {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "subject_type", nullable = false, length = 32)
    private OcrSubjectType subjectType;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Enumerated(EnumType.STRING)
    @Column(name = "verdict", nullable = false, length = 16)
    private OcrVerdict verdict;

    @Column(name = "ocr_available", nullable = false)
    private boolean ocrAvailable;

    @Column(name = "confidence", nullable = false)
    private double confidence;

    @Column(name = "advisory_notice", nullable = false, columnDefinition = "TEXT")
    private String advisoryNotice;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "fields_json", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private String fieldsJson = "[]";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reasons_json", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private String reasonsJson = "[]";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "warnings_json", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private String warningsJson = "[]";

    @Column(name = "processing_time_ms", nullable = false)
    private int processingTimeMs;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
