package com.capsule.report;

import com.capsule.domain.*;
import com.capsule.dto.CreateReportRequest;
import com.capsule.dto.ResolveReportRequest;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
    @DisplayName("User can report suspicious listing, but cannot report their own listing")
    void testSuspiciousListingReportValidation() throws Exception {
        Listing listing = createListing(donor);

        // 1. Patient reports donor's listing -> Success
        CreateReportRequest validReq = CreateReportRequest.builder()
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .listingId(listing.getId())
                .description("Suspicious packaging looks damaged and unsealed.")
                .build();

        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patient))
                        .content(objectMapper.writeValueAsString(validReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportType").value("SUSPICIOUS_LISTING"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.listingId").value(listing.getId().toString()));

        // 2. Duplicate active report on same listing -> 409 Conflict
        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patient))
                        .content(objectMapper.writeValueAsString(validReq)))
                .andExpect(status().isConflict());

        // 3. Donor reports own listing -> 400 Bad Request
        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(donor))
                        .content(objectMapper.writeValueAsString(validReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("cannot report your own listing")));
    }

    @Test
    @DisplayName("User can report suspicious counterparty in claim; non-parties get 404")
    void testSuspiciousUserReportValidationAndPrivacy() throws Exception {
        Listing listing = createListing(donor);
        Claim claim = createClaim(patient, listing);

        // 1. Patient reports donor via claim -> server resolves donor automatically
        CreateReportRequest req = CreateReportRequest.builder()
                .reportType(ReportType.SUSPICIOUS_USER)
                .claimId(claim.getId())
                .description("User asked for cash payment outside the platform.")
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patient))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportType").value("SUSPICIOUS_USER"))
                .andExpect(jsonPath("$.claimId").value(claim.getId().toString()))
                // Privacy: user response does not expose counterparty identity
                .andExpect(jsonPath("$.reportedUserId").doesNotExist())
                .andReturn();

        UUID reportId = UUID.fromString(objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString());
        Report savedReport = reportRepository.findById(reportId).orElseThrow();
        // Server resolved reportedUser to donor
        assertThat(savedReport.getReportedUser().getId()).isEqualTo(donor.getId());

        // 2. Third party not involved in claim tries to report -> 404 Not Found (does not leak existence)
        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(thirdPartyUser))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isNotFound());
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
    @DisplayName("Admin user-reports queue orders OPEN first, then oldest, and supports detail and resolution actions")
    void testAdminReportLifecycleAndResolutions() throws Exception {
        Listing listing = createListing(donor);

        // Create 2 reports: one reviewed, one open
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

        // 4. Resolve with REJECT_LISTING action
        ResolveReportRequest resolveReq = ResolveReportRequest.builder()
                .action("REJECT_LISTING")
                .note("Listing rejected due to counterfeit risk")
                .build();

        mockMvc.perform(post("/api/v1/admin/user-reports/" + r2.getId() + "/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(admin))
                        .content(objectMapper.writeValueAsString(resolveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolutionNote").value("Listing rejected due to counterfeit risk"));

        // Verify listing was rejected by cascade
        Listing reloadedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(reloadedListing.getStatus()).isEqualTo(ListingStatus.REJECTED);

        // Verify audit row written
        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("reports", r2.getId());
        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getAction()).isEqualTo("REPORT_RESOLVE_REJECT_LISTING");

        // 5. Non-admin accessing admin reports -> 403 Forbidden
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
