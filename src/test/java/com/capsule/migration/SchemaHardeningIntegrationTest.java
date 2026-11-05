package com.capsule.migration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers
class SchemaHardeningIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_test")
            .withUsername("capsule_test_user")
            .withPassword("capsule_test_pass");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID adminUserId;
    private UUID donorUserId;
    private UUID testCatalogId;

    @BeforeEach
    void setUpTestData() {
        adminUserId = UUID.randomUUID();
        donorUserId = UUID.randomUUID();
        testCatalogId = UUID.randomUUID();

        // Create admin user for audit log tests
        jdbcTemplate.update("""
            INSERT INTO users (id, email, password_hash, full_name, role, verification_status)
            VALUES (?, ?, ?, ?, 'ADMIN', 'APPROVED')
            ON CONFLICT (email) DO NOTHING
            """,
                adminUserId, "admin_audit_" + adminUserId + "@capsule.lk", "$2a$10$dummyHash", "Audit Admin");

        // Create donor user for listing tests
        jdbcTemplate.update("""
            INSERT INTO users (id, email, password_hash, full_name, role, donor_type, verification_status)
            VALUES (?, ?, ?, ?, 'DONOR', 'INDIVIDUAL', 'APPROVED')
            ON CONFLICT (email) DO NOTHING
            """,
                donorUserId, "donor_" + donorUserId + "@capsule.lk", "$2a$10$dummyHash", "Test Donor");

        // Create a test catalog entry
        jdbcTemplate.update("""
            INSERT INTO medicine_catalog (id, code, generic_name, display_name, category, handling_class, nmra_status)
            VALUES (?, ?, ?, ?, ?, 'A', 'UNKNOWN')
            ON CONFLICT (code) DO NOTHING
            """,
                testCatalogId, "TEST-" + testCatalogId.toString().substring(0, 8),
                "test generic", "Test Display", "Oncology");

        // Insert allowed dosage form: TABLET only
        jdbcTemplate.update("""
            INSERT INTO medicine_catalog_dosage_forms (id, catalog_id, dosage_form)
            VALUES (gen_random_uuid(), ?, 'TABLET')
            ON CONFLICT (catalog_id, dosage_form) DO NOTHING
            """, testCatalogId);
    }

    @Nested
    @DisplayName("Audit Logs Immutability Tests (V1 trigger + V2 truncate trigger)")
    class AuditLogsImmutabilityTests {

        @Test
        @DisplayName("UPDATE on audit_logs must be rejected by trigger")
        void shouldRejectUpdateOnAuditLogs() {
            UUID auditLogId = UUID.randomUUID();
            jdbcTemplate.update("""
                INSERT INTO audit_logs (id, admin_id, action, entity_type, entity_id, details)
                VALUES (?, ?, 'TEST_ACTION', 'USER', ?, '{}'::jsonb)
                """, auditLogId, adminUserId, adminUserId);

            assertThatThrownBy(() -> jdbcTemplate.update(
                    "UPDATE audit_logs SET action = 'MODIFIED_ACTION' WHERE id = ?", auditLogId))
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("audit_logs table is append-only");
        }

        @Test
        @DisplayName("DELETE on audit_logs must be rejected by trigger")
        void shouldRejectDeleteOnAuditLogs() {
            UUID auditLogId = UUID.randomUUID();
            jdbcTemplate.update("""
                INSERT INTO audit_logs (id, admin_id, action, entity_type, entity_id, details)
                VALUES (?, ?, 'TEST_DELETE', 'USER', ?, '{}'::jsonb)
                """, auditLogId, adminUserId, adminUserId);

            assertThatThrownBy(() -> jdbcTemplate.update(
                    "DELETE FROM audit_logs WHERE id = ?", auditLogId))
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("audit_logs table is append-only");
        }

        @Test
        @DisplayName("TRUNCATE on audit_logs must be rejected by V2 trigger")
        void shouldRejectTruncateOnAuditLogs() {
            assertThatThrownBy(() -> jdbcTemplate.execute("TRUNCATE TABLE audit_logs"))
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("TRUNCATE is prohibited");
        }
    }

    @Nested
    @DisplayName("Dosage Form Constraint Tests (V2 foreign key)")
    class DosageFormConstraintTests {

        @Test
        @DisplayName("Listing with dosage_form outside catalog's allowed set must be rejected")
        void shouldRejectListingWithDisallowedDosageForm() {
            UUID listingId = UUID.randomUUID();

            // 'CAPSULE' is NOT in medicine_catalog_dosage_forms for testCatalogId (only TABLET is)
            assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO listings (
                    id, donor_id, catalog_id, strength_value, strength_unit,
                    dosage_form, quantity_total, quantity_unit, expiry_date,
                    listing_type, status
                ) VALUES (?, ?, ?, 500, 'MG', 'CAPSULE', 10, 'CAPSULE', ?, 'DONATE', 'PENDING')
                """,
                    listingId, donorUserId, testCatalogId, LocalDate.now().plusMonths(8)))
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("fk_listings_catalog_form");
        }

        @Test
        @DisplayName("Listing with allowed dosage_form must succeed")
        void shouldAllowListingWithAllowedDosageForm() {
            UUID listingId = UUID.randomUUID();

            // 'TABLET' IS in medicine_catalog_dosage_forms for testCatalogId
            int rowsAffected = jdbcTemplate.update("""
                INSERT INTO listings (
                    id, donor_id, catalog_id, strength_value, strength_unit,
                    dosage_form, quantity_total, quantity_unit, expiry_date,
                    listing_type, status
                ) VALUES (?, ?, ?, 500, 'MG', 'TABLET', 10, 'TABLET', ?, 'DONATE', 'PENDING')
                """,
                    listingId, donorUserId, testCatalogId, LocalDate.now().plusMonths(8));

            assertThat(rowsAffected).isEqualTo(1);
        }
    }
}
