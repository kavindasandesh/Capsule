package com.capsule.domain;

import com.capsule.domain.BaseAuditableEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "medicine_catalog")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MedicineCatalog extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 50)
    private String code;

    @Column(name = "generic_name", nullable = false, length = 255)
    private String genericName;

    @Column(name = "display_name", nullable = false, length = 255)
    private String displayName;

    @Column(name = "category", nullable = false, length = 100)
    private String category;

    @Column(name = "indication_group", length = 255)
    private String indicationGroup;

    @Column(name = "drug_class", length = 255)
    private String drugClass;

    @Column(name = "example_brand", length = 255)
    private String exampleBrand;

    @Column(name = "form_description", length = 255)
    private String formDescription;

    @Column(name = "handling_class", nullable = false, length = 10)
    private String handlingClass;

    @Column(name = "nmra_status", nullable = false, length = 50)
    private String nmraStatus;

    @Column(name = "is_combination", nullable = false)
    @Builder.Default
    private boolean isCombination = false;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @OneToMany(mappedBy = "catalog", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private Set<MedicineCatalogDosageForm> dosageForms = new HashSet<>();
}
