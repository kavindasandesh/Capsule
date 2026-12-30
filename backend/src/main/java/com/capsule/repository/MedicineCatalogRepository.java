package com.capsule.repository;

import com.capsule.domain.MedicineCatalog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface MedicineCatalogRepository extends JpaRepository<MedicineCatalog, UUID> {

    Optional<MedicineCatalog> findByCode(String code);

    @Query(value = """
        SELECT * FROM medicine_catalog m
        WHERE m.active = true
        AND (cast(:q as text) IS NULL OR m.generic_name ILIKE CONCAT('%', cast(:q as text), '%') OR m.display_name ILIKE CONCAT('%', cast(:q as text), '%'))
        AND (cast(:category as text) IS NULL OR LOWER(m.category) = LOWER(cast(:category as text)))
        AND (cast(:handlingClass as text) IS NULL OR m.handling_class = cast(:handlingClass as text))
        """,
        countQuery = """
        SELECT count(*) FROM medicine_catalog m
        WHERE m.active = true
        AND (cast(:q as text) IS NULL OR m.generic_name ILIKE CONCAT('%', cast(:q as text), '%') OR m.display_name ILIKE CONCAT('%', cast(:q as text), '%'))
        AND (cast(:category as text) IS NULL OR LOWER(m.category) = LOWER(cast(:category as text)))
        AND (cast(:handlingClass as text) IS NULL OR m.handling_class = cast(:handlingClass as text))
        """,
        nativeQuery = true)
    Page<MedicineCatalog> search(
            @Param("q") String q,
            @Param("category") String category,
            @Param("handlingClass") String handlingClass,
            Pageable pageable);

    @Query(value = """
        SELECT DISTINCT m.* FROM medicine_catalog m
        JOIN medicine_catalog_dosage_forms df ON df.catalog_id = m.id
        WHERE m.active = true
        AND df.dosage_form = cast(:dosageForm as text)
        AND (cast(:q as text) IS NULL OR m.generic_name ILIKE CONCAT('%', cast(:q as text), '%') OR m.display_name ILIKE CONCAT('%', cast(:q as text), '%'))
        AND (cast(:category as text) IS NULL OR LOWER(m.category) = LOWER(cast(:category as text)))
        AND (cast(:handlingClass as text) IS NULL OR m.handling_class = cast(:handlingClass as text))
        """,
        countQuery = """
        SELECT count(DISTINCT m.id) FROM medicine_catalog m
        JOIN medicine_catalog_dosage_forms df ON df.catalog_id = m.id
        WHERE m.active = true
        AND df.dosage_form = cast(:dosageForm as text)
        AND (cast(:q as text) IS NULL OR m.generic_name ILIKE CONCAT('%', cast(:q as text), '%') OR m.display_name ILIKE CONCAT('%', cast(:q as text), '%'))
        AND (cast(:category as text) IS NULL OR LOWER(m.category) = LOWER(cast(:category as text)))
        AND (cast(:handlingClass as text) IS NULL OR m.handling_class = cast(:handlingClass as text))
        """,
        nativeQuery = true)
    Page<MedicineCatalog> searchWithDosageForm(
            @Param("q") String q,
            @Param("category") String category,
            @Param("handlingClass") String handlingClass,
            @Param("dosageForm") String dosageForm,
            Pageable pageable);

    @Query(value = """
        SELECT * FROM medicine_catalog m
        WHERE (cast(:active as boolean) IS NULL OR m.active = cast(:active as boolean))
        AND (cast(:q as text) IS NULL OR m.generic_name ILIKE CONCAT('%', cast(:q as text), '%') OR m.display_name ILIKE CONCAT('%', cast(:q as text), '%') OR m.code ILIKE CONCAT('%', cast(:q as text), '%'))
        AND (cast(:category as text) IS NULL OR LOWER(m.category) = LOWER(cast(:category as text)))
        AND (cast(:handlingClass as text) IS NULL OR m.handling_class = cast(:handlingClass as text))
        """,
        countQuery = """
        SELECT count(*) FROM medicine_catalog m
        WHERE (cast(:active as boolean) IS NULL OR m.active = cast(:active as boolean))
        AND (cast(:q as text) IS NULL OR m.generic_name ILIKE CONCAT('%', cast(:q as text), '%') OR m.display_name ILIKE CONCAT('%', cast(:q as text), '%') OR m.code ILIKE CONCAT('%', cast(:q as text), '%'))
        AND (cast(:category as text) IS NULL OR LOWER(m.category) = LOWER(cast(:category as text)))
        AND (cast(:handlingClass as text) IS NULL OR m.handling_class = cast(:handlingClass as text))
        """,
        nativeQuery = true)
    Page<MedicineCatalog> searchAdmin(
            @Param("q") String q,
            @Param("category") String category,
            @Param("handlingClass") String handlingClass,
            @Param("active") Boolean active,
            Pageable pageable);

    long countByActive(boolean active);

    long countByHandlingClassAndActive(String handlingClass, boolean active);

    @Query("SELECT COUNT(m) FROM MedicineCatalog m WHERE m.active = true AND m.nmraStatus = :status")
    long countActiveByNmraStatus(@Param("status") String status);
}
