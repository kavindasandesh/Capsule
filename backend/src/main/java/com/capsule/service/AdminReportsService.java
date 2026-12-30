package com.capsule.service;

import com.capsule.dto.*;
import com.capsule.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminReportsService {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    @Value("${capsule.timezone:Asia/Colombo}")
    private String timezone;

    @Value("${capsule.reports.stuck-claim-days:14}")
    private int stuckClaimDays;

    public record DateRange(Instant from, Instant to, LocalDate localFrom, LocalDate localTo) {}

    public DateRange validateAndResolveDateRange(LocalDate dateFrom, LocalDate dateTo) {
        LocalDate localTo = (dateTo != null) ? dateTo : LocalDate.now(clock);
        LocalDate localFrom = (dateFrom != null) ? dateFrom : localTo.minusDays(30);

        if (localFrom.isAfter(localTo)) {
            throw new BadRequestException("dateFrom cannot be after dateTo");
        }

        long daysBetween = ChronoUnit.DAYS.between(localFrom, localTo);
        if (daysBetween > 366) {
            throw new BadRequestException("Date range cannot exceed 366 days (requested: " + daysBetween + " days)");
        }

        Instant from = localFrom.atStartOfDay(clock.getZone()).toInstant();
        Instant to = localTo.plusDays(1).atStartOfDay(clock.getZone()).toInstant();

        return new DateRange(from, to, localFrom, localTo);
    }

    @Transactional(readOnly = true)
    public VerificationsSummaryReport getVerificationsSummary(LocalDate dateFrom, LocalDate dateTo) {
        DateRange range = validateAndResolveDateRange(dateFrom, dateTo);

        Map<String, Long> usersByStatus = queryCountMap("SELECT verification_status, count(*) FROM users GROUP BY verification_status");
        Map<String, Long> prescriptionsByStatus = queryCountMap("SELECT status, count(*) FROM prescriptions GROUP BY status");
        Map<String, Long> listingsByStatus = queryCountMap("SELECT status, count(*) FROM listings GROUP BY status");

        List<DailyCount> approvedPerDay = queryDailyCounts("""
            SELECT to_char(verified_at AT TIME ZONE ?, 'YYYY-MM-DD') as day, count(*) as cnt
            FROM (
                SELECT verified_at FROM users WHERE verification_status = 'APPROVED' AND verified_at >= ? AND verified_at < ?
                UNION ALL
                SELECT verified_at FROM prescriptions WHERE status = 'APPROVED' AND verified_at >= ? AND verified_at < ?
                UNION ALL
                SELECT verified_at FROM listings WHERE status = 'APPROVED' AND verified_at >= ? AND verified_at < ?
            ) sub
            GROUP BY day ORDER BY day ASC
        """, timezone, Timestamp.from(range.from()), Timestamp.from(range.to()),
             Timestamp.from(range.from()), Timestamp.from(range.to()),
             Timestamp.from(range.from()), Timestamp.from(range.to()));

        List<DailyCount> rejectedPerDay = queryDailyCounts("""
            SELECT to_char(verified_at AT TIME ZONE ?, 'YYYY-MM-DD') as day, count(*) as cnt
            FROM (
                SELECT verified_at FROM users WHERE verification_status = 'REJECTED' AND verified_at >= ? AND verified_at < ?
                UNION ALL
                SELECT verified_at FROM prescriptions WHERE status = 'REJECTED' AND verified_at >= ? AND verified_at < ?
                UNION ALL
                SELECT verified_at FROM listings WHERE status = 'REJECTED' AND verified_at >= ? AND verified_at < ?
            ) sub
            GROUP BY day ORDER BY day ASC
        """, timezone, Timestamp.from(range.from()), Timestamp.from(range.to()),
             Timestamp.from(range.from()), Timestamp.from(range.to()),
             Timestamp.from(range.from()), Timestamp.from(range.to()));

        Double avgUserHours = jdbcTemplate.queryForObject(
                "SELECT COALESCE(AVG(EXTRACT(EPOCH FROM (verified_at - created_at)) / 3600.0), 0.0) FROM users WHERE verified_at IS NOT NULL", Double.class);
        Double avgPrescriptionHours = jdbcTemplate.queryForObject(
                "SELECT COALESCE(AVG(EXTRACT(EPOCH FROM (verified_at - created_at)) / 3600.0), 0.0) FROM prescriptions WHERE verified_at IS NOT NULL", Double.class);
        Double avgListingHours = jdbcTemplate.queryForObject(
                "SELECT COALESCE(AVG(EXTRACT(EPOCH FROM (verified_at - created_at)) / 3600.0), 0.0) FROM listings WHERE verified_at IS NOT NULL", Double.class);

        Long pendingUsers = jdbcTemplate.queryForObject("SELECT count(*) FROM users WHERE verification_status = 'PENDING'", Long.class);
        Long pendingPrescriptions = jdbcTemplate.queryForObject("SELECT count(*) FROM prescriptions WHERE status = 'PENDING'", Long.class);
        Long pendingListings = jdbcTemplate.queryForObject("SELECT count(*) FROM listings WHERE status = 'PENDING'", Long.class);

        Map<String, Long> currentPendingCounts = Map.of(
                "users", pendingUsers != null ? pendingUsers : 0L,
                "prescriptions", pendingPrescriptions != null ? pendingPrescriptions : 0L,
                "listings", pendingListings != null ? pendingListings : 0L
        );

        Double oldestUserAge = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - created_at)) / 3600.0), 0.0) FROM users WHERE verification_status = 'PENDING'", Double.class);
        Double oldestPrescriptionAge = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - created_at)) / 3600.0), 0.0) FROM prescriptions WHERE status = 'PENDING'", Double.class);
        Double oldestListingAge = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - created_at)) / 3600.0), 0.0) FROM listings WHERE status = 'PENDING'", Double.class);

        return VerificationsSummaryReport.builder()
                .usersByStatus(usersByStatus)
                .prescriptionsByStatus(prescriptionsByStatus)
                .listingsByStatus(listingsByStatus)
                .approvedPerDay(approvedPerDay)
                .rejectedPerDay(rejectedPerDay)
                .averageHoursToVerifyUsers(avgUserHours)
                .averageHoursToVerifyPrescriptions(avgPrescriptionHours)
                .averageHoursToVerifyListings(avgListingHours)
                .currentPendingCounts(currentPendingCounts)
                .oldestPendingUserAgeHours(oldestUserAge)
                .oldestPendingPrescriptionAgeHours(oldestPrescriptionAge)
                .oldestPendingListingAgeHours(oldestListingAge)
                .build();
    }

    @Transactional(readOnly = true)
    public ListingsSummaryReport getListingsSummary(LocalDate dateFrom, LocalDate dateTo) {
        DateRange range = validateAndResolveDateRange(dateFrom, dateTo);
        LocalDate today = LocalDate.now(clock);

        Map<String, Long> countsByStatus = queryCountMap("SELECT status, count(*) FROM listings GROUP BY status");
        Map<String, Long> countsByHandlingClass = queryCountMap(
                "SELECT c.handling_class, count(l.id) FROM listings l JOIN medicine_catalog c ON l.catalog_id = c.id GROUP BY c.handling_class");

        Long expiring30 = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM listings WHERE status = 'APPROVED' AND expiry_date BETWEEN ? AND ?",
                Long.class, java.sql.Date.valueOf(today), java.sql.Date.valueOf(today.plusDays(30)));

        Long expiring60 = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM listings WHERE status = 'APPROVED' AND expiry_date BETWEEN ? AND ?",
                Long.class, java.sql.Date.valueOf(today), java.sql.Date.valueOf(today.plusDays(60)));

        Long expiring90 = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM listings WHERE status = 'APPROVED' AND expiry_date BETWEEN ? AND ?",
                Long.class, java.sql.Date.valueOf(today), java.sql.Date.valueOf(today.plusDays(90)));

        Long expiredInRange = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM listings WHERE expiry_date >= ? AND expiry_date <= ? AND (status = 'EXPIRED' OR expiry_date <= CURRENT_DATE)",
                Long.class, java.sql.Date.valueOf(range.localFrom()), java.sql.Date.valueOf(range.localTo()));

        return ListingsSummaryReport.builder()
                .countsByStatus(countsByStatus)
                .countsByHandlingClass(countsByHandlingClass)
                .approvedExpiringWithin30Days(expiring30 != null ? expiring30 : 0L)
                .approvedExpiringWithin60Days(expiring60 != null ? expiring60 : 0L)
                .approvedExpiringWithin90Days(expiring90 != null ? expiring90 : 0L)
                .expiredInRange(expiredInRange != null ? expiredInRange : 0L)
                .build();
    }

    @Transactional(readOnly = true)
    public HandoversSummaryReport getHandoversSummary(LocalDate dateFrom, LocalDate dateTo) {
        DateRange range = validateAndResolveDateRange(dateFrom, dateTo);

        Map<String, Long> claimsByStatus = queryCountMap("SELECT status, count(*) FROM claims GROUP BY status");

        List<DailyCount> completedPerDay = queryDailyCounts("""
            SELECT to_char(updated_at AT TIME ZONE ?, 'YYYY-MM-DD') as day, count(*) as cnt
            FROM claims
            WHERE status = 'COMPLETED' AND updated_at >= ? AND updated_at < ?
            GROUP BY day ORDER BY day ASC
        """, timezone, Timestamp.from(range.from()), Timestamp.from(range.to()));

        Map<String, Long> qtyByCategory = new LinkedHashMap<>();
        jdbcTemplate.query("""
            SELECT c.category, COALESCE(SUM(cl.quantity_requested), 0) as total_qty
            FROM claims cl
            JOIN listings l ON cl.listing_id = l.id
            JOIN medicine_catalog c ON l.catalog_id = c.id
            WHERE cl.status = 'COMPLETED' AND cl.updated_at >= ? AND cl.updated_at < ?
            GROUP BY c.category
        """, rs -> {
            qtyByCategory.put(rs.getString("category"), rs.getLong("total_qty"));
        }, Timestamp.from(range.from()), Timestamp.from(range.to()));

        Instant stuckCutoff = Instant.now(clock).minus(stuckClaimDays, ChronoUnit.DAYS);
        List<StuckClaimItem> stuckClaims = jdbcTemplate.query("""
            SELECT id, ROUND(EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - created_at)) / 3600.0) as age_hours
            FROM claims
            WHERE status IN ('ADMIN_APPROVED', 'HANDOVER_ARRANGED') AND created_at < ?
            ORDER BY created_at ASC
        """, (rs, rowNum) -> StuckClaimItem.builder()
                .claimId((UUID) rs.getObject("id"))
                .ageHours(rs.getLong("age_hours"))
                .build(), Timestamp.from(stuckCutoff));

        return HandoversSummaryReport.builder()
                .claimsByStatus(claimsByStatus)
                .completedPerDay(completedPerDay)
                .quantityHandedOverByCategory(qtyByCategory)
                .stuckClaims(stuckClaims)
                .build();
    }

    @Transactional(readOnly = true)
    public UserReportsSummaryReport getUserReportsSummary(LocalDate dateFrom, LocalDate dateTo) {
        DateRange range = validateAndResolveDateRange(dateFrom, dateTo);

        Map<String, Long> countsByStatus = queryCountMap("""
            SELECT status, count(*) FROM reports WHERE created_at >= ? AND created_at < ? GROUP BY status
        """, Timestamp.from(range.from()), Timestamp.from(range.to()));

        Map<String, Long> countsByType = queryCountMap("""
            SELECT report_type, count(*) FROM reports WHERE created_at >= ? AND created_at < ? GROUP BY report_type
        """, Timestamp.from(range.from()), Timestamp.from(range.to()));

        Long openCount = jdbcTemplate.queryForObject("SELECT count(*) FROM reports WHERE status = 'OPEN'", Long.class);

        Double avgResolveHours = jdbcTemplate.queryForObject("""
            SELECT COALESCE(AVG(EXTRACT(EPOCH FROM (updated_at - created_at)) / 3600.0), 0.0)
            FROM reports
            WHERE status IN ('RESOLVED', 'DISMISSED') AND created_at >= ? AND created_at < ?
        """, Double.class, Timestamp.from(range.from()), Timestamp.from(range.to()));

        return UserReportsSummaryReport.builder()
                .countsByStatus(countsByStatus)
                .countsByType(countsByType)
                .openCount(openCount != null ? openCount : 0L)
                .averageHoursToResolve(avgResolveHours)
                .build();
    }

    private Map<String, Long> queryCountMap(String sql, Object... params) {
        Map<String, Long> map = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            map.put(rs.getString(1), rs.getLong(2));
        }, params);
        return map;
    }

    private List<DailyCount> queryDailyCounts(String sql, Object... params) {
        List<DailyCount> list = new ArrayList<>();
        jdbcTemplate.query(sql, rs -> {
            list.add(DailyCount.builder()
                    .date(rs.getString("day"))
                    .count(rs.getLong("cnt"))
                    .build());
        }, params);
        return list;
    }
}
