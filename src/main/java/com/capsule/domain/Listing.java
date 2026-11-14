package com.capsule.domain;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "listings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Listing extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "donor_id", nullable = false)
    private User donor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "catalog_id", nullable = false)
    private MedicineCatalog catalog;

    @Column(name = "strength_value", precision = 15, scale = 6)
    private BigDecimal strengthValue;

    @Column(name = "strength_unit", length = 50)
    private String strengthUnit;

    @Column(name = "strength_label", length = 100)
    private String strengthLabel;

    @Enumerated(EnumType.STRING)
    @Column(name = "dosage_form", nullable = false, length = 50)
    private DosageForm dosageForm;

    @Column(name = "quantity_total", nullable = false)
    private int quantityTotal;

    @Column(name = "quantity_reserved", nullable = false)
    @Builder.Default
    private int quantityReserved = 0;

    @Column(name = "quantity_handed_over", nullable = false)
    @Builder.Default
    private int quantityHandedOver = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "quantity_unit", nullable = false, length = 50)
    private QuantityUnit quantityUnit;

    @Column(name = "batch_number", length = 100)
    private String batchNumber;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "listing_type", nullable = false, length = 50)
    private ListingType listingType;

    @Column(name = "price_note", columnDefinition = "TEXT")
    private String priceNote;

    @Column(name = "packaging_sealed", nullable = false)
    @Builder.Default
    private boolean packagingSealed = true;

    @Column(name = "storage_note", columnDefinition = "TEXT")
    private String storageNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    @Builder.Default
    private ListingStatus status = ListingStatus.PENDING;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "special_risk_verified", nullable = false)
    @Builder.Default
    private boolean specialRiskVerified = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "special_risk_verified_by")
    private User specialRiskVerifiedBy;

    @Column(name = "special_risk_verified_at")
    private Instant specialRiskVerifiedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by")
    private User verifiedBy;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private int version = 0;

    @OneToMany(mappedBy = "listing", cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
    @Builder.Default
    private List<ListingPhoto> photos = new ArrayList<>();

    public int getQuantityAvailable() {
        return Math.max(0, quantityTotal - quantityReserved - quantityHandedOver);
    }
}
