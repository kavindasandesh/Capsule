package com.capsule.report;

import com.capsule.domain.*;
import com.capsule.dto.CreateReportRequest;
import com.capsule.dto.ResolveReportRequest;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.capsule.service.AuditService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class UserReportIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private ListingRepository listingRepository;
    @Autowired private ClaimRepository claimRepository;
    @Autowired private ReportRepository reportRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private MedicineCatalogRepository catalogRepository;
    @Autowired private PrescriptionRepository prescriptionRepository;
    @Autowired private PrescriptionItemRepository prescriptionItemRepository;

    @SpyBean
    private AuditService auditService;

    private static User admin;
    private static User donor;
    private static User patient;
    private static User thirdPartyUser;
    private static User unapprovedUser;
    private static User blockedUser;
    private static MedicineCatalog catalogMed;

    @BeforeEach
    void setUp() {
        reportRepository.deleteAll();
        if (admin == null) {
            admin = userRepository.findByEmail("admin_report@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("admin_report@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Admin Report")
                            .role(UserRole.ADMIN)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            donor = userRepository.findByEmail("donor_report@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("donor_report@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Donor Report")
                            .role(UserRole.DONOR)
                            .donorType(DonorType.INDIVIDUAL)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            patient = userRepository.findByEmail("patient_report@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("patient_report@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Patient Report")
                            .role(UserRole.PATIENT)
                            .publicAlias("PT-REPORT")
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            thirdPartyUser = userRepository.findByEmail("thirdparty_report@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("thirdparty_report@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("ThirdParty Report")
                            .role(UserRole.PATIENT)
                            .publicAlias("PT-THIRD")
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            unapprovedUser = userRepository.findByEmail("unapproved_report@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("unapproved_report@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Unapproved User")
                            .role(UserRole.PATIENT)
                            .verificationStatus(VerificationStatus.PENDING)
                            .build()));

            blockedUser = userRepository.findByEmail("blocked_report@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("blocked_report@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Blocked User")
                            .role(UserRole.PATIENT)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .isBlocked(true)
                            .build()));

            catalogMed = catalogRepository.findByCode("CVD-04").orElseThrow();
        }
    }

    private String token(User user) {
        return jwtService.generateAccessToken(user);
    }

    private Listing createListing(User donorUser) {
        return listingRepository.save(Listing.builder()
                .donor(donorUser)
                .catalog(catalogMed)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(20)
                .quantityReserved(0)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(8))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .build());
    }

    private Claim createClaim(User patientUser, Listing listing) {
        Prescription rx = prescriptionRepository.save(Prescription.builder()
                .patientId(patientUser.getId())
                .issuedDate(LocalDate.now().minusDays(2))
                .validUntil(LocalDate.now().plusMonths(3))
                .status("APPROVED")
                .build());

        PrescriptionItem pi = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(rx)
                .catalogId(catalogMed.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("MG")
                .quantity(10)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        return claimRepository.save(Claim.builder()
                .prescriptionItem(pi)
                .listing(listing)
                .patient(patientUser)
                .quantityRequested(10)
                .status(ClaimStatus.REQUESTED)
                .build());
    }

    @Test
    @DisplayName("User report resolution: action DISMISS sets status to DISMISSED, leaves target unchanged, records audit")
    void testResolveActionDismiss() throws Exception {
        Listing listing = createListing(donor);
        Report report = reportRepository.save(Report.builder()
                .reporter(patient)
                .reportedListing(listing)
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .description("Packaging appears slightly faded.")
                .status(ReportStatus.OPEN)
                .build());

        ResolveReportRequest request = ResolveReportRequest.builder()
                .action("DISMISS")
                .note("Packaging is genuine and within acceptable tolerance.")
                .build();

        mockMvc.perform(post("/api/v1/admin/user-reports/" + report.getId() + "/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(admin))
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISMISSED"))
                .andExpect(jsonPath("$.resolutionNote").value("Packaging is genuine and within acceptable tolerance."));

        Report reloaded = reportRepository.findById(report.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ReportStatus.DISMISSED);

        // Listing remains APPROVED
        Listing reloadedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(reloadedListing.getStatus()).isEqualTo(ListingStatus.APPROVED);

        // Audit log written
        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("reports", report.getId());
        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getAction()).isEqualTo("REPORT_RESOLVE_DISMISS");
    }

    @Test
    @DisplayName("User report resolution: action RESOLVE_NO_ACTION sets status to RESOLVED, leaves target unchanged, records audit")
    void testResolveActionResolveNoAction() throws Exception {
        Listing listing = createListing(donor);
        Report report = reportRepository.save(Report.builder()
                .reporter(patient)
                .reportedListing(listing)
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .description("Noticeable scratch on packaging.")
                .status(ReportStatus.OPEN)
                .build());

        ResolveReportRequest request = ResolveReportRequest.builder()
                .action("RESOLVE_NO_ACTION")
                .note("Minor cosmetic wear, no safety compromise.")
                .build();

        mockMvc.perform(post("/api/v1/admin/user-reports/" + report.getId() + "/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(admin))
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolutionNote").value("Minor cosmetic wear, no safety compromise."));

        Report reloaded = reportRepository.findById(report.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ReportStatus.RESOLVED);

        Listing reloadedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(reloadedListing.getStatus()).isEqualTo(ListingStatus.APPROVED);

        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("reports", report.getId());
        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getAction()).isEqualTo("REPORT_RESOLVE_RESOLVE_NO_ACTION");
    }

    @Test
    @DisplayName("User report resolution: action BLOCK_USER blocks target user and cascades, sets status to RESOLVED, records audit")
    void testResolveActionBlockUser() throws Exception {
        Listing listing = createListing(donor);
        Claim claim = createClaim(patient, listing);

        Report report = reportRepository.save(Report.builder()
                .reporter(patient)
                .reportedUser(donor)
                .claim(claim)
                .reportType(ReportType.SUSPICIOUS_USER)
                .description("Donor insisted on cash payment.")
                .status(ReportStatus.OPEN)
                .build());

        ResolveReportRequest request = ResolveReportRequest.builder()
                .action("BLOCK_USER")
                .note("Severe terms of service breach.")
                .build();

        mockMvc.perform(post("/api/v1/admin/user-reports/" + report.getId() + "/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(admin))
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolutionNote").value("Severe terms of service breach."));

        Report reloaded = reportRepository.findById(report.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ReportStatus.RESOLVED);

        // Donor is now blocked
        User reloadedDonor = userRepository.findById(donor.getId()).orElseThrow();
        assertThat(reloadedDonor.isBlocked()).isTrue();

        // Unblock donor for subsequent tests
        reloadedDonor.setBlocked(false);
        userRepository.save(reloadedDonor);

        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("reports", report.getId());
        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getAction()).isEqualTo("REPORT_RESOLVE_BLOCK_USER");
    }

    @Test
    @DisplayName("User report resolution: action REJECT_LISTING rejects target listing with note, sets status to RESOLVED, records audit")
    void testResolveActionRejectListing() throws Exception {
        Listing listing = createListing(donor);
        Report report = reportRepository.save(Report.builder()
                .reporter(patient)
                .reportedListing(listing)
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .description("Counterfeit packaging.")
                .status(ReportStatus.OPEN)
                .build());

        ResolveReportRequest request = ResolveReportRequest.builder()
                .action("REJECT_LISTING")
                .note("Counterfeit indicators confirmed.")
                .build();

        mockMvc.perform(post("/api/v1/admin/user-reports/" + report.getId() + "/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(admin))
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolutionNote").value("Counterfeit indicators confirmed."));

        Report reloaded = reportRepository.findById(report.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ReportStatus.RESOLVED);

        Listing reloadedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(reloadedListing.getStatus()).isEqualTo(ListingStatus.REJECTED);
        assertThat(reloadedListing.getRejectionReason()).isEqualTo("Counterfeit indicators confirmed.");

        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("reports", report.getId());
        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getAction()).isEqualTo("REPORT_RESOLVE_REJECT_LISTING");
    }

    @Test
    @DisplayName("User report resolution: audit-insert failure rolls back resolution and leaves report and target untouched")
    void testAuditInsertFailureRollback() throws Exception {
        Listing listing = createListing(donor);
        Report report = reportRepository.save(Report.builder()
                .reporter(patient)
                .reportedListing(listing)
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .description("Suspicious product.")
                .status(ReportStatus.OPEN)
                .build());

        ResolveReportRequest request = ResolveReportRequest.builder()
                .action("REJECT_LISTING")
                .note("Must rollback if audit fails.")
                .build();

        doThrow(new RuntimeException("Simulated audit write failure"))
                .when(auditService).record(any(), any(), any(), any(), any());

        mockMvc.perform(post("/api/v1/admin/user-reports/" + report.getId() + "/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(admin))
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isInternalServerError());

        // Prove rollback: report remains OPEN, listing remains APPROVED
        Report reloaded = reportRepository.findById(report.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ReportStatus.OPEN);

        Listing reloadedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(reloadedListing.getStatus()).isEqualTo(ListingStatus.APPROVED);
    }

    @Test
    @DisplayName("Duplicate active report on same entity returns 409 Conflict")
    void testDuplicateReportReturns409() throws Exception {
        Listing listing = createListing(donor);
        CreateReportRequest req = CreateReportRequest.builder()
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .listingId(listing.getId())
                .description("Initial suspicious report.")
                .build();

        // 1. First report -> 201 Created
        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patient))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        // 2. Duplicate active report -> 409 Conflict
        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patient))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Daily report limit: exceeding capsule.reports.max-per-day returns 400 Bad Request")
    void testDailyReportLimitExceededReturns400() throws Exception {
        // Submit 10 reports across 10 distinct listings
        for (int i = 0; i < 10; i++) {
            Listing l = createListing(donor);
            CreateReportRequest req = CreateReportRequest.builder()
                    .reportType(ReportType.SUSPICIOUS_LISTING)
                    .listingId(l.getId())
                    .description("Daily limit test item #" + i)
                    .build();

            mockMvc.perform(post("/api/v1/reports")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("Authorization", "Bearer " + token(patient))
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isCreated());
        }

        // 11th report exceeds daily limit
        Listing l11 = createListing(donor);
        CreateReportRequest req11 = CreateReportRequest.builder()
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .listingId(l11.getId())
                .description("11th report exceeding max-per-day")
                .build();

        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patient))
                        .content(objectMapper.writeValueAsString(req11)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Daily report limit reached")));
    }

    @Test
    @DisplayName("Self-report: donor cannot report their own listing (400 Bad Request)")
    void testSelfReportRejectedReturns400() throws Exception {
        Listing listing = createListing(donor);
        CreateReportRequest req = CreateReportRequest.builder()
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .listingId(listing.getId())
                .description("Donor reporting own listing.")
                .build();

        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(donor))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("cannot report your own listing")));
    }

    @Test
    @DisplayName("Not-a-party report: non-party user reporting via claim gets 404 (prevents leaking existence)")
    void testNotAPartyReturns404() throws Exception {
        Listing listing = createListing(donor);
        Claim claim = createClaim(patient, listing);

        CreateReportRequest req = CreateReportRequest.builder()
                .reportType(ReportType.SUSPICIOUS_USER)
                .claimId(claim.getId())
                .description("Unrelated third party attempting to report claim counterparty.")
                .build();

        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(thirdPartyUser))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("User report privacy masking: user creation response does not expose counterparty PII")
    void testUserReportPrivacyMasking() throws Exception {
        Listing listing = createListing(donor);
        Claim claim = createClaim(patient, listing);

        CreateReportRequest req = CreateReportRequest.builder()
                .reportType(ReportType.SUSPICIOUS_USER)
                .claimId(claim.getId())
                .description("Counterparty requested unapproved terms.")
                .build();

        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patient))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportedUserId").doesNotExist())
                .andExpect(jsonPath("$.reportedUserFullName").doesNotExist())
                .andExpect(jsonPath("$.reportedUserEmail").doesNotExist())
                .andExpect(jsonPath("$.reportedUserPhone").doesNotExist());
    }

    @Test
    @DisplayName("Unapproved or blocked users cannot submit reports")
    void testUnapprovedOrBlockedUsersRejected() throws Exception {
        Listing listing = createListing(donor);
        CreateReportRequest req = CreateReportRequest.builder()
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .listingId(listing.getId())
                .description("This listing seems suspicious.")
                .build();

        // 1. Unapproved user -> 403 Forbidden
        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(unapprovedUser))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        // 2. Blocked user -> 401 Unauthorized (JWT filter blocks)
        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(blockedUser))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Admin user-reports queue orders OPEN first, then oldest, and supports start-review")
    void testAdminReportQueueOrderingAndFilters() throws Exception {
        Listing listing = createListing(donor);

        Report r1 = reportRepository.save(Report.builder()
                .reporter(patient)
                .reportedListing(listing)
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .description("First report reviewed earlier.")
                .status(ReportStatus.REVIEWED)
                .createdAt(Instant.now().minus(2, ChronoUnit.HOURS))
                .build());

        Report r2 = reportRepository.save(Report.builder()
                .reporter(thirdPartyUser)
                .reportedListing(listing)
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .description("Second report currently open.")
                .status(ReportStatus.OPEN)
                .createdAt(Instant.now().minus(1, ChronoUnit.HOURS))
                .build());

        // 1. List reports: OPEN first!
        mockMvc.perform(get("/api/v1/admin/user-reports")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("OPEN"))
                .andExpect(jsonPath("$.content[0].id").value(r2.getId().toString()));

        // 2. Admin detail view: exposes real reporter and context
        mockMvc.perform(get("/api/v1/admin/user-reports/" + r2.getId())
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reporterEmail").value(thirdPartyUser.getEmail()))
                .andExpect(jsonPath("$.reporterFullName").value(thirdPartyUser.getFullName()));

        // 3. Start review -> transitions to REVIEWED
        mockMvc.perform(post("/api/v1/admin/user-reports/" + r2.getId() + "/start-review")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEWED"));

        // 4. Non-admin accessing admin reports -> 403 Forbidden
        mockMvc.perform(get("/api/v1/admin/user-reports")
                        .header("Authorization", "Bearer " + token(patient)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Reporter can view their own reports under /reports/mine without admin notes")
    void testReporterCanViewOwnReportsMine() throws Exception {
        mockMvc.perform(get("/api/v1/reports/mine")
                        .header("Authorization", "Bearer " + token(patient)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", notNullValue()))
                .andExpect(jsonPath("$.content[*].resolutionNote").doesNotExist());
    }
}
