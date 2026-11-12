package com.capsule.domain;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "prescription_items")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrescriptionItem extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prescription_id", nullable = false)
    private Prescription prescription;

    @Column(name = "catalog_id", nullable = false)
    private UUID catalogId;

    @Column(name = "strength_value", precision = 15, scale = 6)
    private BigDecimal strengthValue;

    @Column(name = "strength_unit", length = 50)
    private String strengthUnit;

    @Column(name = "strength_label", length = 100)
    private String strengthLabel;

    @Column(name = "dosage_form", nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private DosageForm dosageForm;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "quantity_unit", nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private QuantityUnit quantityUnit;
}
