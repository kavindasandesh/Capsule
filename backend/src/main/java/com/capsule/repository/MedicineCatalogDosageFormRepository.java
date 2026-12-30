package com.capsule.repository;

import com.capsule.domain.DosageForm;
import com.capsule.domain.MedicineCatalogDosageForm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface MedicineCatalogDosageFormRepository extends JpaRepository<MedicineCatalogDosageForm, UUID> {

    List<MedicineCatalogDosageForm> findByCatalogId(UUID catalogId);

    @Query("SELECT COUNT(df) > 0 FROM MedicineCatalogDosageForm df WHERE df.catalog.id = :catalogId AND df.dosageForm = :dosageForm")
    boolean existsByCatalogIdAndDosageForm(@Param("catalogId") UUID catalogId, @Param("dosageForm") DosageForm dosageForm);

    @Modifying
    @Query("DELETE FROM MedicineCatalogDosageForm df WHERE df.catalog.id = :catalogId AND df.dosageForm = :dosageForm")
    void deleteByCatalogIdAndDosageForm(@Param("catalogId") UUID catalogId, @Param("dosageForm") DosageForm dosageForm);

    @Query(value = """
        SELECT EXISTS (
            SELECT 1 FROM prescription_items WHERE catalog_id = :catalogId AND dosage_form = :dosageForm
            UNION ALL
            SELECT 1 FROM listings WHERE catalog_id = :catalogId AND dosage_form = :dosageForm
        )
        """, nativeQuery = true)
    boolean isReferencedByListingOrPrescription(@Param("catalogId") UUID catalogId, @Param("dosageForm") String dosageForm);
}
