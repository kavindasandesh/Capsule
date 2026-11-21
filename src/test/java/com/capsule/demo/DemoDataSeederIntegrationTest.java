package com.capsule.demo;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.capsule.config.DemoDataSeeder;
import com.capsule.domain.*;
import com.capsule.dto.AuthResponse;
import com.capsule.dto.LoginRequest;
import com.capsule.dto.MatchedListingResponse;
import com.capsule.exception.AccountBlockedException;
import com.capsule.repository.*;
import com.capsule.service.AuthService;
import com.capsule.service.MatchingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "capsule.demo.seed.password=DemoSecretPassword2026!",
        "capsule.jobs.enabled=false"
})
@ActiveProfiles({"test", "demo"})
@Testcontainers
class DemoDataSeederIntegrationTest {

    private static final String DEMO_PASS = "DemoSecretPassword2026!";

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private DemoDataSeeder demoDataSeeder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PrescriptionRepository prescriptionRepository;

    @Autowired
    private PrescriptionItemRepository prescriptionItemRepository;

    @Autowired
    private ListingRepository listingRepository;

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private ReportRepository userReportRepository;

    @Autowired
    private DoctorConfirmationRepository doctorConfirmationRepository;

    @Autowired
    private AuthService authService;

    @Autowired
    private MatchingService matchingService;

    private ListAppender<ILoggingEvent> listAppender;
    private Logger rootLogger;

    @BeforeEach
    void setUpLogging() {
        rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        listAppender = new ListAppender<>();
        listAppender.start();
        rootLogger.addAppender(listAppender);
    }

    @AfterEach
    void tearDownLogging() {
        if (rootLogger != null && listAppender != null) {
            rootLogger.detachAppender(listAppender);
        }
    }

    @Test
    @DisplayName("DemoDataSeeder seeds exact expected counts across users, prescriptions, listings, claims, and reports")
    void shouldSeedExactCountsAcrossAllStatuses() {
        // Assert Doctors (3)
        List<User> doctors = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.DOCTOR)
                .toList();
        assertThat(doctors).hasSize(3);
        assertThat(doctors.stream().filter(u -> u.getVerificationStatus() == VerificationStatus.APPROVED).count()).isEqualTo(2);
        assertThat(doctors.stream().filter(u -> u.getVerificationStatus() == VerificationStatus.PENDING).count()).isEqualTo(1);

        // Assert Patients (6)
        List<User> patients = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.PATIENT)
                .toList();
        assertThat(patients).hasSize(6);
        assertThat(patients.stream().filter(u -> u.getVerificationStatus() == VerificationStatus.APPROVED).count()).isEqualTo(4);
        assertThat(patients.stream().filter(u -> u.getVerificationStatus() == VerificationStatus.PENDING).count()).isEqualTo(1);
        assertThat(patients.stream().filter(u -> u.getVerificationStatus() == VerificationStatus.REJECTED).count()).isEqualTo(1);

        // Assert Donors (6)
        List<User> donors = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.DONOR)
                .toList();
        assertThat(donors).hasSize(6);
        assertThat(donors.stream().filter(u -> u.getDonorType() == DonorType.INDIVIDUAL && u.getVerificationStatus() == VerificationStatus.APPROVED && !u.isBlocked()).count()).isEqualTo(3);
        assertThat(donors.stream().filter(u -> u.getDonorType() == DonorType.PHARMACY && u.getVerificationStatus() == VerificationStatus.APPROVED && !u.isBlocked()).count()).isEqualTo(2);
        assertThat(donors.stream().filter(User::isBlocked).count()).isEqualTo(1);

        // Assert Prescriptions (4 total: approved with multiple items, pending, rejected, awaiting doctor confirmation)
        List<Prescription> prescriptions = prescriptionRepository.findAll();
        assertThat(prescriptions).hasSize(4);
        assertThat(prescriptions.stream().filter(p -> "APPROVED".equals(p.getStatus())).count()).isEqualTo(1);
        assertThat(prescriptions.stream().filter(p -> "REJECTED".equals(p.getStatus())).count()).isEqualTo(1);
        List<Prescription> pendingRx = prescriptions.stream().filter(p -> "PENDING".equals(p.getStatus())).toList();
        assertThat(pendingRx).hasSize(2);
        boolean hasPendingDoctorConfirmation = pendingRx.stream().anyMatch(p ->
                doctorConfirmationRepository.existsByTargetTypeAndTargetIdAndStatus(
                        DoctorConfirmationTargetType.PRESCRIPTION, p.getId(), DoctorConfirmationStatus.PENDING
                ));
        assertThat(hasPendingDoctorConfirmation).isTrue();

        // Assert Listings (9)
        List<Listing> listings = listingRepository.findAll();
        assertThat(listings).hasSize(9);
        assertThat(listings.stream().filter(l -> l.getStatus() == ListingStatus.APPROVED).count()).isEqualTo(5);
        assertThat(listings.stream().filter(l -> l.getStatus() == ListingStatus.PENDING).count()).isEqualTo(1);
        assertThat(listings.stream().filter(l -> l.getStatus() == ListingStatus.REJECTED).count()).isEqualTo(1);
        assertThat(listings.stream().filter(l -> l.getStatus() == ListingStatus.RESERVED).count()).isEqualTo(1);
        assertThat(listings.stream().filter(l -> l.getStatus() == ListingStatus.COMPLETED).count()).isEqualTo(1);

        // Assert Claims (8 covering all 7 statuses)
        List<Claim> claims = claimRepository.findAll();
        assertThat(claims).hasSize(8);
        assertThat(claims.stream().filter(c -> c.getStatus() == ClaimStatus.REQUESTED).count()).isEqualTo(1);
        assertThat(claims.stream().filter(c -> c.getStatus() == ClaimStatus.ADMIN_APPROVED).count()).isEqualTo(2);
        assertThat(claims.stream().filter(c -> c.getStatus() == ClaimStatus.HANDOVER_ARRANGED).count()).isEqualTo(1);
        assertThat(claims.stream().filter(c -> c.getStatus() == ClaimStatus.COMPLETED).count()).isEqualTo(1);
        assertThat(claims.stream().filter(c -> c.getStatus() == ClaimStatus.CANCELLED).count()).isEqualTo(1);
        assertThat(claims.stream().filter(c -> c.getStatus() == ClaimStatus.ISSUE_REPORTED).count()).isEqualTo(1);
        assertThat(claims.stream().filter(c -> c.getStatus() == ClaimStatus.ADMIN_REJECTED).count()).isEqualTo(1);

        // Assert User Reports (1)
        List<Report> reports = userReportRepository.findAll();
        assertThat(reports).hasSize(1);
        assertThat(reports.get(0).getStatus()).isEqualTo(ReportStatus.OPEN);
        assertThat(reports.get(0).getReportType()).isEqualTo(ReportType.SUSPICIOUS_LISTING);
    }

    @Test
    @DisplayName("DemoDataSeeder is idempotent on second execution")
    void shouldBeIdempotentOnSecondRun() {
        long initialUsers = userRepository.count();
        long initialPrescriptions = prescriptionRepository.count();
        long initialListings = listingRepository.count();
        long initialClaims = claimRepository.count();
        long initialReports = userReportRepository.count();

        // Run second execution
        demoDataSeeder.run(null);

        assertThat(userRepository.count()).isEqualTo(initialUsers);
        assertThat(prescriptionRepository.count()).isEqualTo(initialPrescriptions);
        assertThat(listingRepository.count()).isEqualTo(initialListings);
        assertThat(claimRepository.count()).isEqualTo(initialClaims);
        assertThat(userReportRepository.count()).isEqualTo(initialReports);
    }

    @Test
    @DisplayName("Every demo account can attempt login with DEMO_PASSWORD; blocked accounts receive 403")
    void shouldAllowEveryDemoAccountToLogin() {
        List<String> validAccounts = List.of(
                "doctor1@demo.capsule.test",
                "doctor2@demo.capsule.test",
                "doctor.pending@demo.capsule.test",
                "patient1@demo.capsule.test",
                "patient2@demo.capsule.test",
                "patient3@demo.capsule.test",
                "patient4@demo.capsule.test",
                "patient.pending@demo.capsule.test",
                "patient.rejected@demo.capsule.test",
                "donor1.ind@demo.capsule.test",
                "donor2.ind@demo.capsule.test",
                "donor3.ind@demo.capsule.test",
                "pharmacy1@demo.capsule.test",
                "pharmacy2@demo.capsule.test"
        );

        for (String email : validAccounts) {
            AuthResponse resp = authService.login(new LoginRequest(email, DEMO_PASS));
            assertThat(resp).isNotNull();
            assertThat(resp.getAccessToken()).isNotBlank();
            assertThat(resp.getRefreshToken()).isNotBlank();
        }

        // Blocked account must fail login
        assertThatThrownBy(() -> authService.login(new LoginRequest("donor.blocked@demo.capsule.test", DEMO_PASS)))
                .isInstanceOf(AccountBlockedException.class);
    }

    @Test
    @DisplayName("Demo patient match request returns expected ranked results")
    void shouldReturnRankedResultsForDemoPatientMatch() {
        User patient1 = userRepository.findByEmail("patient1@demo.capsule.test").orElseThrow();
        Prescription rx1 = prescriptionRepository.findAll().stream()
                .filter(p -> p.getPatientId().equals(patient1.getId()) && "APPROVED".equals(p.getStatus()))
                .findFirst()
                .orElseThrow();
        PrescriptionItem item1 = prescriptionItemRepository.findByPrescriptionId(rx1.getId()).get(0);

        List<MatchedListingResponse> matches = matchingService.findMatchesForPrescriptionItem(
                rx1.getId(), item1.getId(), patient1.getId()
        );

        assertThat(matches).isNotEmpty();
        assertThat(matches.get(0).getCatalogCode()).isEqualTo("CVD-04");
        assertThat(matches.get(0).getQuantityAvailable()).isGreaterThan(0);
    }

    @Test
    @DisplayName("DemoDataSeeder bean does NOT exist in default, dev, and prod profiles")
    void shouldNotInstantiateDemoDataSeederInOtherProfiles() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(DemoDataSeeder.class);

        // 1. Default profile
        runner.run(context -> assertThat(context).doesNotHaveBean(DemoDataSeeder.class));

        // 2. Dev profile
        runner.withPropertyValues("spring.profiles.active=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DemoDataSeeder.class));

        // 3. Prod profile
        runner.withPropertyValues("spring.profiles.active=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DemoDataSeeder.class));
    }

    @Test
    @DisplayName("DemoDataSeeder fails startup if prod and demo profiles are combined")
    void shouldFailStartupWhenProdAndDemoProfilesAreCombined() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("demo", "prod");

        DemoDataSeeder seeder = new DemoDataSeeder(
                env, userRepository, null, prescriptionItemRepository,
                listingRepository, authService, null, null,
                null, null, null, null, null, null
        );

        assertThatThrownBy(seeder::validateEnvironment)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Startup failed: DemoDataSeeder cannot run in production profile.");
    }

    @Test
    @DisplayName("DEMO_PASSWORD and bearer tokens never appear in captured logs")
    void shouldNeverLogDemoPasswordOrTokens() {
        // Trigger login and run
        authService.login(new LoginRequest("patient1@demo.capsule.test", DEMO_PASS));

        for (ILoggingEvent event : listAppender.list) {
            String msg = event.getFormattedMessage();
            assertThat(msg)
                    .as("Log message must never contain DEMO_PASSWORD: " + msg)
                    .doesNotContain(DEMO_PASS);
            assertThat(msg)
                    .as("Log message must never contain JWT token structure: " + msg)
                    .doesNotContain("Bearer eyJ")
                    .doesNotContain("eyJhbGciOi");
        }
    }
}
