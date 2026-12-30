package com.capsule.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "claims")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Claim extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prescription_item_id", nullable = false)
    private PrescriptionItem prescriptionItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "listing_id", nullable = false)
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private User patient;

    @Column(name = "quantity_requested", nullable = false)
    private int quantityRequested;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    @Builder.Default
    private ClaimStatus status = ClaimStatus.REQUESTED;

    @Column(name = "admin_id")
    private UUID adminId;

    @Column(name = "decision_reason", columnDefinition = "TEXT")
    private String decisionReason;

    @Column(name = "handover_arranged_at")
    private Instant handoverArrangedAt;

    @Column(name = "handover_note", columnDefinition = "TEXT")
    private String handoverNote;

    @Column(name = "patient_confirmed_at")
    private Instant patientConfirmedAt;

    @Column(name = "donor_confirmed_at")
    private Instant donorConfirmedAt;

    @Column(name = "issue_reason", columnDefinition = "TEXT")
    private String issueReason;

    @Column(name = "issue_reported_by")
    private UUID issueReportedBy;

    @Column(name = "issue_reported_at")
    private Instant issueReportedAt;

    @Column(name = "cancel_reason", columnDefinition = "TEXT")
    private String cancelReason;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;
}
