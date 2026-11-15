package com.capsule.notification;

import com.capsule.domain.*;
import com.capsule.repository.NotificationRepository;
import com.capsule.repository.UserRepository;
import com.capsule.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class NotificationEventTypesIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_notif_events_test")
            .withUsername("capsule_user")
            .withPassword("capsule_pass");

    private static final String TEST_JWT_SECRET = "capsule-super-secure-jwt-secret-key-32-bytes-long-min!";
    private static final String TEST_FILE_KEY = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("capsule.security.jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("capsule.security.file-encryption-key", () -> TEST_FILE_KEY);
        registry.add("capsule.storage.path", () -> "./target/test-storage-notif-events");
    }

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static User patient;
    private static User donor;
    private static User doctor;

    private static final String SENSITIVE_PHONE = "0771234567";
    private static final String SENSITIVE_EMAIL = "kamal.sensitive@capsule.lk";
    private static final String SENSITIVE_NIC = "199212345678";
    private static final String SENSITIVE_NAME = "Kamal Gunaratne";

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();

        if (patient != null) {
            return;
        }

        String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 8);

        patient = userRepository.save(User.builder()
                .email("patient_" + rand + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName(SENSITIVE_NAME)
                .phone(SENSITIVE_PHONE)
                .nicNumber(SENSITIVE_NIC)
                .role(UserRole.PATIENT)
                .verificationStatus(VerificationStatus.APPROVED)
                .district("Colombo")
                .publicAlias("PT-" + rand.toUpperCase())
                .build());

        donor = userRepository.save(User.builder()
                .email("donor_" + rand + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("Sunil Donor " + rand)
                .phone("071" + rand.substring(0, 7))
                .nicNumber("198" + rand)
                .role(UserRole.DONOR)
                .donorType(DonorType.INDIVIDUAL)
                .verificationStatus(VerificationStatus.APPROVED)
                .district("Kandy")
                .publicAlias("DN-" + rand.toUpperCase())
                .build());

        doctor = userRepository.save(User.builder()
                .email("doctor_" + rand + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("Dr. Perera " + rand)
                .phone("072" + rand.substring(0, 7))
                .nicNumber("197" + rand)
                .role(UserRole.DOCTOR)
                .verificationStatus(VerificationStatus.APPROVED)
                .district("Colombo")
                .publicAlias("DOC-" + rand.toUpperCase())
                .build());
    }

    private void assertNoContactDetails(Notification n) {
        String fullContent = n.getTitle() + " " + n.getMessage();
        assertThat(fullContent).doesNotContain(SENSITIVE_PHONE);
        assertThat(fullContent).doesNotContain(SENSITIVE_EMAIL);
        assertThat(fullContent).doesNotContain(SENSITIVE_NIC);
        assertThat(fullContent).doesNotContain("Password123!");
    }

    @Test
    @DisplayName("Notification: USER_APPROVED")
    void testUserApprovedNotification() {
        Notification n = notificationService.create(patient.getId(), "USER_APPROVED", "Account Approved", "Your account has been approved.", patient.getId());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("USER_APPROVED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: USER_REJECTED")
    void testUserRejectedNotification() {
        Notification n = notificationService.create(patient.getId(), "USER_REJECTED", "Account Rejected", "Your registration was rejected: Incomplete NIC", patient.getId());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("USER_REJECTED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: USER_BLOCKED")
    void testUserBlockedNotification() {
        Notification n = notificationService.create(patient.getId(), "USER_BLOCKED", "Account Suspended", "Your account has been suspended: Terms violation", patient.getId());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("USER_BLOCKED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: USER_UNBLOCKED")
    void testUserUnblockedNotification() {
        Notification n = notificationService.create(patient.getId(), "USER_UNBLOCKED", "Account Suspension Lifted", "Your account suspension has been lifted.", patient.getId());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("USER_UNBLOCKED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: PRESCRIPTION_APPROVED")
    void testPrescriptionApprovedNotification() {
        Notification n = notificationService.create(patient.getId(), "PRESCRIPTION_APPROVED", "Prescription Approved", "Your prescription has been verified and approved.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("PRESCRIPTION_APPROVED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: PRESCRIPTION_REJECTED")
    void testPrescriptionRejectedNotification() {
        Notification n = notificationService.create(patient.getId(), "PRESCRIPTION_REJECTED", "Prescription Rejected", "Your prescription was rejected: Illegible seal", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("PRESCRIPTION_REJECTED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: LISTING_APPROVED")
    void testListingApprovedNotification() {
        Notification n = notificationService.create(donor.getId(), "LISTING_APPROVED", "Listing Approved", "Your medicine listing for Dapagliflozin has been approved.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(donor.getId());
        assertThat(n.getType()).isEqualTo("LISTING_APPROVED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: LISTING_REJECTED")
    void testListingRejectedNotification() {
        Notification n = notificationService.create(donor.getId(), "LISTING_REJECTED", "Listing Rejected", "Your medicine listing was rejected: Expired batch", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(donor.getId());
        assertThat(n.getType()).isEqualTo("LISTING_REJECTED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: CONFIRMATION_REQUESTED")
    void testConfirmationRequestedNotification() {
        Notification n = notificationService.create(doctor.getId(), "CONFIRMATION_REQUESTED", "Clinical Confirmation Requested", "An administrator requested your clinical confirmation.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(doctor.getId());
        assertThat(n.getType()).isEqualTo("CONFIRMATION_REQUESTED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: CONFIRMATION_DECIDED")
    void testConfirmationDecidedNotification() {
        Notification n = notificationService.create(patient.getId(), "CONFIRMATION_DECIDED", "Clinical Confirmation Updated", "Doctor confirmed the clinical review.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("CONFIRMATION_DECIDED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: CLAIM_REQUESTED (sent to donor with patient public alias ONLY)")
    void testClaimRequestedNotification() {
        String msg = "A new medicine request for Dapagliflozin was submitted by patient " + patient.getPublicAlias() + ".";
        Notification n = notificationService.create(donor.getId(), "CLAIM_REQUESTED", "Medicine Request Received", msg, UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(donor.getId());
        assertThat(n.getType()).isEqualTo("CLAIM_REQUESTED");
        assertThat(n.getMessage()).contains(patient.getPublicAlias());
        assertThat(n.getMessage()).doesNotContain(SENSITIVE_NAME);
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: CLAIM_APPROVED")
    void testClaimApprovedNotification() {
        Notification n = notificationService.create(patient.getId(), "CLAIM_APPROVED", "Claim Approved", "Your claim for Dapagliflozin has been approved by admin.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("CLAIM_APPROVED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: CLAIM_REJECTED")
    void testClaimRejectedNotification() {
        Notification n = notificationService.create(patient.getId(), "CLAIM_REJECTED", "Claim Rejected", "Your claim for Dapagliflozin was rejected: Insufficient documentation.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("CLAIM_REJECTED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: CLAIM_CANCELLED (donor notification shows patient alias ONLY)")
    void testClaimCancelledNotification() {
        String msg = "A pending claim by patient " + patient.getPublicAlias() + " was cancelled.";
        Notification n = notificationService.create(donor.getId(), "CLAIM_CANCELLED", "Claim Cancelled", msg, UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(donor.getId());
        assertThat(n.getType()).isEqualTo("CLAIM_CANCELLED");
        assertThat(n.getMessage()).contains(patient.getPublicAlias());
        assertThat(n.getMessage()).doesNotContain(SENSITIVE_NAME);
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: HANDOVER_ARRANGED")
    void testHandoverArrangedNotification() {
        Notification n = notificationService.create(patient.getId(), "HANDOVER_ARRANGED", "Handover Arranged", "Handover arranged: Meet at City Pharmacy.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("HANDOVER_ARRANGED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: HANDOVER_CONFIRMED_BY_OTHER")
    void testHandoverConfirmedByOtherNotification() {
        Notification n = notificationService.create(patient.getId(), "HANDOVER_CONFIRMED_BY_OTHER", "Handover Confirmed by Other Party", "The donor has confirmed the handover.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("HANDOVER_CONFIRMED_BY_OTHER");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: CLAIM_COMPLETED")
    void testClaimCompletedNotification() {
        Notification n = notificationService.create(patient.getId(), "CLAIM_COMPLETED", "Claim Completed", "Handover confirmed by both parties. Claim is completed.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("CLAIM_COMPLETED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: CLAIM_ISSUE_REPORTED")
    void testClaimIssueReportedNotification() {
        Notification n = notificationService.create(donor.getId(), "CLAIM_ISSUE_REPORTED", "Issue Reported on Claim", "An issue was reported for claim: Package damaged.", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(donor.getId());
        assertThat(n.getType()).isEqualTo("CLAIM_ISSUE_REPORTED");
        assertNoContactDetails(n);
    }

    @Test
    @DisplayName("Notification: CLAIM_ISSUE_RESOLVED")
    void testClaimIssueResolvedNotification() {
        Notification n = notificationService.create(patient.getId(), "CLAIM_ISSUE_RESOLVED", "Claim Issue Resolved", "Admin resolved the issue: RESUME", UUID.randomUUID());
        assertThat(n.getUserId()).isEqualTo(patient.getId());
        assertThat(n.getType()).isEqualTo("CLAIM_ISSUE_RESOLVED");
        assertNoContactDetails(n);
    }
}
