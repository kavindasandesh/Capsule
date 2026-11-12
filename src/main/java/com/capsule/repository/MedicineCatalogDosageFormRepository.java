package com.capsule.repository;

import com.capsule.domain.MedicineCatalogDosageForm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface MedicineCatalogDosageFormRepository extends JpaRepository<MedicineCatalogDosageForm, UUID> {

    List<MedicineCatalogDosageForm> findByCatalogId(UUID catalogId);

    @Query(value = """
        SELECT COUNT(*) > 0 FROM prescription_items
        WHERE catalog_id = :catalogId AND dosage_form = :dosageForm
        UNION ALL
        SELECT COUNT(*) > 0 FROM listings
        WHERE catalog_id = :catalogId AND dosage_form = :dosageForm
        """, nativeQuery = true)
    boolean isReferencedByListingOrPrescription(UUID catalogId, String dosageForm);
}
