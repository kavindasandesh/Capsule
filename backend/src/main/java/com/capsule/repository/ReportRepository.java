package com.capsule.repository;

import com.capsule.domain.Report;
import com.capsule.domain.ReportStatus;
import com.capsule.domain.ReportType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

@Repository
public interface ReportRepository extends JpaRepository<Report, UUID> {

    Page<Report> findByReporterIdOrderByCreatedAtDesc(UUID reporterId, Pageable pageable);

    int countByReporterIdAndCreatedAtGreaterThanEqual(UUID reporterId, Instant since);

    boolean existsByReporterIdAndReportedListingIdAndStatusIn(
            UUID reporterId,
            UUID listingId,
            Collection<ReportStatus> statuses
    );

    boolean existsByReporterIdAndReportedUserIdAndStatusIn(
            UUID reporterId,
            UUID userId,
            Collection<ReportStatus> statuses
    );

    @Query("""
        SELECT r FROM Report r
        WHERE (:status IS NULL OR r.status = :status)
          AND (:type IS NULL OR r.reportType = :type)
        ORDER BY CASE WHEN r.status = 'OPEN' THEN 0 ELSE 1 END, r.createdAt ASC
    """)
    Page<Report> findAdminReportsFilterable(
            @Param("status") ReportStatus status,
            @Param("type") ReportType type,
            Pageable pageable
    );
}
