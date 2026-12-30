package com.capsule.config;

import com.capsule.domain.*;
import com.capsule.dto.*;
import com.capsule.repository.ListingRepository;
import com.capsule.repository.MedicineCatalogRepository;
import com.capsule.repository.PrescriptionItemRepository;
import com.capsule.repository.UserRepository;
import com.capsule.security.UserPrincipal;
import com.capsule.service.*;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.*;
import java.util.List;

@Slf4j
@Component
@Profile("demo")
@Order(10)
@ConditionalOnProperty(name = "capsule.demo.seed.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    private static final Set<String> PLACEHOLDER_PASSWORDS = Set.of(
            "CHANGE_ME", "changeme", "password", "AdminDefaultPass!", "123456789012"
    );

    private final Environment environment;
    private final UserRepository userRepository;
    private final MedicineCatalogRepository catalogRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;
    private final ListingRepository listingRepository;

    private final AuthService authService;
    private final AdminVerificationService adminVerificationService;
    private final AdminClaimService adminClaimService;
    private final ClaimService claimService;
    private final PrescriptionService prescriptionService;
    private final ListingService listingService;
    private final FileService fileService;
    private final UserReportService userReportService;
    private final DoctorConfirmationService doctorConfirmationService;

    @Value("${capsule.demo.seed.password:${DEMO_PASSWORD:}}")
    private String demoPassword;

    @Value("${admin.email:admin@capsule.lk}")
    private String adminEmail;

    @PostConstruct
    public void validateEnvironment() {
        List<String> activeProfiles = Arrays.asList(environment.getActiveProfiles());
        if (activeProfiles.contains("prod")) {
            throw new IllegalStateException("Startup failed: DemoDataSeeder cannot run in production profile.");
        }
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("Checking demo data seeding preconditions...");

        if (demoPassword == null || demoPassword.isBlank()) {
            throw new IllegalStateException("Startup failed: DEMO_PASSWORD environment variable is required when demo profile is active.");
        }
        if (demoPassword.length() < 12) {
            throw new IllegalStateException("Startup failed: DEMO_PASSWORD must be at least 12 characters long.");
        }
        if (PLACEHOLDER_PASSWORDS.contains(demoPassword.trim())) {
            throw new IllegalStateException("Startup failed: DEMO_PASSWORD cannot equal a placeholder/default password.");
        }

        if (userRepository.findByEmail("patient1@demo.capsule.test").isPresent()) {
            log.info("Demo data already seeded, skipping");
            return;
        }

        User admin = userRepository.findByEmail(adminEmail)
                .orElseThrow(() -> new IllegalStateException("Admin user not found: " + adminEmail));

        log.info("Starting demo data seeding through domain services...");

        try {
            // 1. Seed Doctors
            User doctor1 = registerUser("doctor1@demo.capsule.test", "Dr. Rohan Silva", "+94771110001", UserRole.DOCTOR, null, "198012345671", "Colombo", new BigDecimal("6.9271"), new BigDecimal("79.8612"), null, null, null, "SLMC-12345");
            User doctor2 = registerUser("doctor2@demo.capsule.test", "Dr. Anoma Perera", "+94771110002", UserRole.DOCTOR, null, "198112345672", "Kandy", new BigDecimal("7.2906"), new BigDecimal("80.6337"), null, null, null, "SLMC-67890");
            User doctorPending = registerUser("doctor.pending@demo.capsule.test", "Dr. Kasun Jayawardena", "+94771110003", UserRole.DOCTOR, null, "198212345673", "Galle", new BigDecimal("6.0535"), new BigDecimal("80.2210"), null, null, null, "SLMC-99999");

            asAdmin(admin, () -> {
                adminVerificationService.approveUser(doctor1.getId(), admin.getId());
                adminVerificationService.approveUser(doctor2.getId(), admin.getId());
            });

            // 2. Seed Patients
            User patient1 = registerUser("patient1@demo.capsule.test", "Sunil Bandara", "+94772220001", UserRole.PATIENT, null, "198512345674", "Colombo", new BigDecimal("6.9271"), new BigDecimal("79.8612"), null, null, null, null);
            User patient2 = registerUser("patient2@demo.capsule.test", "Nimal Fernando", "+94772220002", UserRole.PATIENT, null, "198612345675", "Kandy", new BigDecimal("7.2906"), new BigDecimal("80.6337"), null, null, null, null);
            User patient3 = registerUser("patient3@demo.capsule.test", "Chamari Gamage", "+94772220003", UserRole.PATIENT, null, "198712345676", "Galle", new BigDecimal("6.0535"), new BigDecimal("80.2210"), null, null, null, null);
            User patient4 = registerUser("patient4@demo.capsule.test", "Kugan Sivanesan", "+94772220004", UserRole.PATIENT, null, "198812345677", "Jaffna", new BigDecimal("9.6615"), new BigDecimal("80.0255"), null, null, null, null);
            User patientPending = registerUser("patient.pending@demo.capsule.test", "Kumara Rathnayake", "+94772220005", UserRole.PATIENT, null, "198912345678", "Colombo", new BigDecimal("6.9271"), new BigDecimal("79.8612"), null, null, null, null);
            User patientRejected = registerUser("patient.rejected@demo.capsule.test", "Malini Jayasinghe", "+94772220006", UserRole.PATIENT, null, "199012345679", "Colombo", new BigDecimal("6.9271"), new BigDecimal("79.8612"), null, null, null, null);

            asAdmin(admin, () -> {
                adminVerificationService.approveUser(patient1.getId(), admin.getId());
                adminVerificationService.approveUser(patient2.getId(), admin.getId());
                adminVerificationService.approveUser(patient3.getId(), admin.getId());
                adminVerificationService.approveUser(patient4.getId(), admin.getId());
                adminVerificationService.rejectUser(patientRejected.getId(), "NIC document image blurred and unreadable", admin.getId());
            });

            // 3. Seed Donors
            User donor1 = registerUser("donor1.ind@demo.capsule.test", "Dinesh Gunawardena", "+94773330001", UserRole.DONOR, DonorType.INDIVIDUAL, "198312345680", "Colombo", new BigDecimal("6.9271"), new BigDecimal("79.8612"), null, null, null, null);
            User donor2 = registerUser("donor2.ind@demo.capsule.test", "Priyani Senanayake", "+94773330002", UserRole.DONOR, DonorType.INDIVIDUAL, "198412345681", "Kandy", new BigDecimal("7.2906"), new BigDecimal("80.6337"), null, null, null, null);
            User donor3 = registerUser("donor3.ind@demo.capsule.test", "Mahesh Dias", "+94773330003", UserRole.DONOR, DonorType.INDIVIDUAL, "198512345682", "Galle", new BigDecimal("6.0535"), new BigDecimal("80.2210"), null, null, null, null);
            User pharmacy1 = registerUser("pharmacy1@demo.capsule.test", "Lanka Care Pharmacy", "+94112330004", UserRole.DONOR, DonorType.PHARMACY, null, "Colombo", new BigDecimal("6.9271"), new BigDecimal("79.8612"), "Lanka Care Pharmacy", "PH-COL-001", "NMRA/LIC/2026/01", null);
            User pharmacy2 = registerUser("pharmacy2@demo.capsule.test", "Hill Country Pharmacy", "+94812330005", UserRole.DONOR, DonorType.PHARMACY, null, "Kandy", new BigDecimal("7.2906"), new BigDecimal("80.6337"), "Hill Country Pharmacy", "PH-KDY-002", "NMRA/LIC/2026/02", null);
            User donorBlocked = registerUser("donor.blocked@demo.capsule.test", "Saman Weerasinghe", "+94773330006", UserRole.DONOR, DonorType.INDIVIDUAL, "198612345683", "Colombo", new BigDecimal("6.9271"), new BigDecimal("79.8612"), null, null, null, null);

            asAdmin(admin, () -> {
                adminVerificationService.approveUser(donor1.getId(), admin.getId());
                adminVerificationService.approveUser(donor2.getId(), admin.getId());
                adminVerificationService.approveUser(donor3.getId(), admin.getId());
                adminVerificationService.approveUser(pharmacy1.getId(), admin.getId());
                adminVerificationService.approveUser(pharmacy2.getId(), admin.getId());
                adminVerificationService.approveUser(donorBlocked.getId(), admin.getId());
                adminVerificationService.blockUser(donorBlocked.getId(), "Repeated non-delivery of promised donation", admin.getId());
            });

            // 4. Catalog References
            MedicineCatalog cvd04 = catalogRepository.findByCode("CVD-04").orElseThrow(); // Rivaroxaban (Class A, TABLET)
            MedicineCatalog cvd01 = catalogRepository.findByCode("CVD-01").orElseThrow(); // Sacubitril/valsartan (Class A combo, TABLET)
            MedicineCatalog end01 = catalogRepository.findByCode("END-01").orElseThrow(); // Semaglutide (Class B, SC_PEN)
            MedicineCatalog cvd12 = catalogRepository.findByCode("CVD-12").orElseThrow(); // Bosentan (Class D, TABLET)

            // 5. Prescriptions
            // Prescription 1: Approved with multiple items for patient1
            FileUploadResponse rxFile1 = uploadSyntheticFile(patient1, "rx_patient1.png", FilePurpose.PRESCRIPTION, "DEMO - NOT A REAL DOCUMENT");
            CreatePrescriptionRequest rxReq1 = CreatePrescriptionRequest.builder()
                    .issuedDate(LocalDate.now().minusDays(5))
                    .validUntil(LocalDate.now().plusMonths(6))
                    .urgent(true)
                    .fileIds(List.of(rxFile1.getId()))
                    .items(List.of(
                            PrescriptionItemRequest.builder()
                                    .catalogId(cvd04.getId())
                                    .strengthValue(new BigDecimal("10"))
                                    .strengthUnit("MG")
                                    .dosageForm(DosageForm.TABLET)
                                    .quantity(40)
                                    .quantityUnit(QuantityUnit.TABLET)
                                    .build(),
                            PrescriptionItemRequest.builder()
                                    .catalogId(cvd01.getId())
                                    .strengthLabel("24mg/26mg")
                                    .dosageForm(DosageForm.TABLET)
                                    .quantity(60)
                                    .quantityUnit(QuantityUnit.TABLET)
                                    .build(),
                            PrescriptionItemRequest.builder()
                                    .catalogId(end01.getId())
                                    .strengthValue(new BigDecimal("1"))
                                    .strengthUnit("MG")
                                    .dosageForm(DosageForm.SC_PEN)
                                    .quantity(5)
                                    .quantityUnit(QuantityUnit.PEN)
                                    .build()
                    ))
                    .build();
            PrescriptionResponse rx1 = prescriptionService.createPrescription(rxReq1, patient1);
            asAdmin(admin, () -> adminVerificationService.approvePrescription(rx1.getId(), admin.getId()));

            // Prescription 2: Pending for patient2
            FileUploadResponse rxFile2 = uploadSyntheticFile(patient2, "rx_patient2.png", FilePurpose.PRESCRIPTION, "DEMO - NOT A REAL DOCUMENT");
            CreatePrescriptionRequest rxReq2 = CreatePrescriptionRequest.builder()
                    .issuedDate(LocalDate.now().minusDays(2))
                    .validUntil(LocalDate.now().plusMonths(6))
                    .urgent(false)
                    .fileIds(List.of(rxFile2.getId()))
                    .items(List.of(
                            PrescriptionItemRequest.builder()
                                    .catalogId(cvd04.getId())
                                    .strengthValue(new BigDecimal("10"))
                                    .strengthUnit("MG")
                                    .dosageForm(DosageForm.TABLET)
                                    .quantity(30)
                                    .quantityUnit(QuantityUnit.TABLET)
                                    .build()
                    ))
                    .build();
            prescriptionService.createPrescription(rxReq2, patient2);

            // Prescription 3: Rejected for patient3
            FileUploadResponse rxFile3 = uploadSyntheticFile(patient3, "rx_patient3.png", FilePurpose.PRESCRIPTION, "DEMO - NOT A REAL DOCUMENT");
            CreatePrescriptionRequest rxReq3 = CreatePrescriptionRequest.builder()
                    .issuedDate(LocalDate.now().minusDays(10))
                    .validUntil(LocalDate.now().plusMonths(6))
                    .urgent(false)
                    .fileIds(List.of(rxFile3.getId()))
                    .items(List.of(
                            PrescriptionItemRequest.builder()
                                    .catalogId(cvd04.getId())
                                    .strengthValue(new BigDecimal("10"))
                                    .strengthUnit("MG")
                                    .dosageForm(DosageForm.TABLET)
                                    .quantity(20)
                                    .quantityUnit(QuantityUnit.TABLET)
                                    .build()
                    ))
                    .build();
            PrescriptionResponse rx3 = prescriptionService.createPrescription(rxReq3, patient3);
            asAdmin(admin, () -> adminVerificationService.rejectPrescription(rx3.getId(), "Prescription expired or signature illegible", admin.getId()));

            // Prescription 4: Awaiting doctor confirmation for patient1 targeting doctor1
            FileUploadResponse rxFile4 = uploadSyntheticFile(patient1, "rx_patient1_special.png", FilePurpose.PRESCRIPTION, "DEMO - NOT A REAL DOCUMENT");
            CreatePrescriptionRequest rxReq4 = CreatePrescriptionRequest.builder()
                    .issuedDate(LocalDate.now().minusDays(1))
                    .validUntil(LocalDate.now().plusMonths(6))
                    .urgent(true)
                    .fileIds(List.of(rxFile4.getId()))
                    .items(List.of(
                            PrescriptionItemRequest.builder()
                                    .catalogId(cvd12.getId())
                                    .strengthValue(new BigDecimal("62.5"))
                                    .strengthUnit("MG")
                                    .dosageForm(DosageForm.TABLET)
                                    .quantity(30)
                                    .quantityUnit(QuantityUnit.TABLET)
                                    .build()
                    ))
                    .build();
            PrescriptionResponse rx4 = prescriptionService.createPrescription(rxReq4, patient1);
            asAdmin(admin, () -> adminVerificationService.requestDoctorConfirmationForPrescription(
                    rx4.getId(), doctor1.getId(), "Please confirm treatment duration and dosage", admin.getId()
            ));

            // 6. Listings
            // Listing 1: Class A approved (donor1) - Rivaroxaban
            FileUploadResponse photo1 = uploadSyntheticFile(donor1, "rivaroxaban_photo.png", FilePurpose.MEDICINE_PHOTO, "DEMO - NOT A REAL DOCUMENT");
            CreateListingRequest lReq1 = CreateListingRequest.builder()
                    .catalogId(cvd04.getId())
                    .strengthValue(new BigDecimal("10"))
                    .strengthUnit("MG")
                    .dosageForm(DosageForm.TABLET)
                    .quantityTotal(100)
                    .quantityUnit(QuantityUnit.TABLET)
                    .batchNumber("BAT-RIV-01")
                    .expiryDate(LocalDate.now().plusMonths(10))
                    .listingType(ListingType.DONATE)
                    .packagingSealed(true)
                    .photoFileIds(List.of(photo1.getId()))
                    .build();
            ListingResponse l1 = listingService.createListing(lReq1, donor1.getId());
            asAdmin(admin, () -> adminVerificationService.approveListing(l1.getId(), admin.getId()));

            // Listing 2: Class B approved (pharmacy1 only) - Semaglutide
            FileUploadResponse photo2 = uploadSyntheticFile(pharmacy1, "semaglutide_photo.png", FilePurpose.MEDICINE_PHOTO, "DEMO - NOT A REAL DOCUMENT");
            CreateListingRequest lReq2 = CreateListingRequest.builder()
                    .catalogId(end01.getId())
                    .strengthValue(new BigDecimal("1"))
                    .strengthUnit("MG")
                    .dosageForm(DosageForm.SC_PEN)
                    .quantityTotal(10)
                    .quantityUnit(QuantityUnit.PEN)
                    .batchNumber("BAT-SEM-01")
                    .expiryDate(LocalDate.now().plusMonths(8))
                    .listingType(ListingType.DONATE)
                    .packagingSealed(true)
                    .photoFileIds(List.of(photo2.getId()))
                    .build();
            ListingResponse l2 = listingService.createListing(lReq2, pharmacy1.getId());
            asAdmin(admin, () -> adminVerificationService.approveListing(l2.getId(), admin.getId()));

            // Listing 3: Class D approved (pharmacy2) with special-risk verified - Bosentan
            FileUploadResponse photo3 = uploadSyntheticFile(pharmacy2, "bosentan_photo.png", FilePurpose.MEDICINE_PHOTO, "DEMO - NOT A REAL DOCUMENT");
            CreateListingRequest lReq3 = CreateListingRequest.builder()
                    .catalogId(cvd12.getId())
                    .strengthValue(new BigDecimal("62.5"))
                    .strengthUnit("MG")
                    .dosageForm(DosageForm.TABLET)
                    .quantityTotal(50)
                    .quantityUnit(QuantityUnit.TABLET)
                    .batchNumber("BAT-BOS-01")
                    .expiryDate(LocalDate.now().plusMonths(9))
                    .listingType(ListingType.DONATE)
                    .packagingSealed(true)
                    .photoFileIds(List.of(photo3.getId()))
                    .build();
            ListingResponse l3 = listingService.createListing(lReq3, pharmacy2.getId());
            asAdmin(admin, () -> {
                adminVerificationService.verifySpecialRisk(l3.getId(), admin.getId());
                adminVerificationService.approveListing(l3.getId(), admin.getId());
            });

            // Listing 4: Combination medicine (donor2) - Sacubitril/valsartan
            FileUploadResponse photo4 = uploadSyntheticFile(donor2, "sacubitril_photo.png", FilePurpose.MEDICINE_PHOTO, "DEMO - NOT A REAL DOCUMENT");
            CreateListingRequest lReq4 = CreateListingRequest.builder()
                    .catalogId(cvd01.getId())
                    .strengthLabel("24mg/26mg")
                    .dosageForm(DosageForm.TABLET)
                    .quantityTotal(120)
                    .quantityUnit(QuantityUnit.TABLET)
                    .batchNumber("BAT-SAC-01")
                    .expiryDate(LocalDate.now().plusMonths(12))
                    .listingType(ListingType.DONATE)
                    .packagingSealed(true)
                    .photoFileIds(List.of(photo4.getId()))
                    .build();
            ListingResponse l4 = listingService.createListing(lReq4, donor2.getId());
            asAdmin(admin, () -> adminVerificationService.approveListing(l4.getId(), admin.getId()));

            // Listing 5: Pending listing (donor3)
            FileUploadResponse photo5 = uploadSyntheticFile(donor3, "pending_photo.png", FilePurpose.MEDICINE_PHOTO, "DEMO - NOT A REAL DOCUMENT");
            CreateListingRequest lReq5 = CreateListingRequest.builder()
                    .catalogId(cvd04.getId())
                    .strengthValue(new BigDecimal("10"))
                    .strengthUnit("MG")
                    .dosageForm(DosageForm.TABLET)
                    .quantityTotal(30)
                    .quantityUnit(QuantityUnit.TABLET)
                    .expiryDate(LocalDate.now().plusMonths(6))
                    .listingType(ListingType.DONATE)
                    .packagingSealed(true)
                    .photoFileIds(List.of(photo5.getId()))
                    .build();
            listingService.createListing(lReq5, donor3.getId());

            // Listing 6: Rejected listing (donor1)
            FileUploadResponse photo6 = uploadSyntheticFile(donor1, "rejected_photo.png", FilePurpose.MEDICINE_PHOTO, "DEMO - NOT A REAL DOCUMENT");
            CreateListingRequest lReq6 = CreateListingRequest.builder()
                    .catalogId(cvd04.getId())
                    .strengthValue(new BigDecimal("10"))
                    .strengthUnit("MG")
                    .dosageForm(DosageForm.TABLET)
                    .quantityTotal(20)
                    .quantityUnit(QuantityUnit.TABLET)
                    .expiryDate(LocalDate.now().plusMonths(7))
                    .listingType(ListingType.DONATE)
                    .packagingSealed(false)
                    .photoFileIds(List.of(photo6.getId()))
                    .build();
            ListingResponse l6 = listingService.createListing(lReq6, donor1.getId());
            asAdmin(admin, () -> adminVerificationService.rejectListing(l6.getId(), "Packaging seal compromised", admin.getId()));

            // Listing 7: Expiring in ~30 days (donor1)
            FileUploadResponse photo7 = uploadSyntheticFile(donor1, "expiring_photo.png", FilePurpose.MEDICINE_PHOTO, "DEMO - NOT A REAL DOCUMENT");
            CreateListingRequest lReq7 = CreateListingRequest.builder()
                    .catalogId(cvd04.getId())
                    .strengthValue(new BigDecimal("10"))
                    .strengthUnit("MG")
                    .dosageForm(DosageForm.TABLET)
                    .quantityTotal(40)
                    .quantityUnit(QuantityUnit.TABLET)
                    .expiryDate(LocalDate.now().plusMonths(7))
                    .listingType(ListingType.DONATE)
                    .packagingSealed(true)
                    .photoFileIds(List.of(photo7.getId()))
                    .build();
            ListingResponse l7 = listingService.createListing(lReq7, donor1.getId());
            asAdmin(admin, () -> adminVerificationService.approveListing(l7.getId(), admin.getId()));
            Listing l7Entity = listingRepository.findById(l7.getId()).orElseThrow();
            l7Entity.setExpiryDate(LocalDate.now().plusDays(30));
            listingRepository.save(l7Entity);

            // Listing 8: Fully reserved listing (donor2)
            FileUploadResponse photo8 = uploadSyntheticFile(donor2, "reserved_photo.png", FilePurpose.MEDICINE_PHOTO, "DEMO - NOT A REAL DOCUMENT");
            CreateListingRequest lReq8 = CreateListingRequest.builder()
                    .catalogId(cvd04.getId())
                    .strengthValue(new BigDecimal("10"))
                    .strengthUnit("MG")
                    .dosageForm(DosageForm.TABLET)
                    .quantityTotal(10)
                    .quantityUnit(QuantityUnit.TABLET)
                    .expiryDate(LocalDate.now().plusMonths(8))
                    .listingType(ListingType.DONATE)
                    .packagingSealed(true)
                    .photoFileIds(List.of(photo8.getId()))
                    .build();
            ListingResponse l8 = listingService.createListing(lReq8, donor2.getId());
            asAdmin(admin, () -> adminVerificationService.approveListing(l8.getId(), admin.getId()));

            // Listing 9: Completed listing (donor3)
            FileUploadResponse photo9 = uploadSyntheticFile(donor3, "completed_photo.png", FilePurpose.MEDICINE_PHOTO, "DEMO - NOT A REAL DOCUMENT");
            CreateListingRequest lReq9 = CreateListingRequest.builder()
                    .catalogId(cvd04.getId())
                    .strengthValue(new BigDecimal("10"))
                    .strengthUnit("MG")
                    .dosageForm(DosageForm.TABLET)
                    .quantityTotal(15)
                    .quantityUnit(QuantityUnit.TABLET)
                    .expiryDate(LocalDate.now().plusMonths(9))
                    .listingType(ListingType.DONATE)
                    .packagingSealed(true)
                    .photoFileIds(List.of(photo9.getId()))
                    .build();
            ListingResponse l9 = listingService.createListing(lReq9, donor3.getId());
            asAdmin(admin, () -> adminVerificationService.approveListing(l9.getId(), admin.getId()));

            // 7. Seed Claims across all statuses
            UUID rxItem1Id = rx1.getItems().get(0).getId();
            UUID rxItem2Id = rx1.getItems().get(1).getId();
            UUID rxItem3Id = rx1.getItems().get(2).getId();

            // Status 1: REQUESTED (patient1 claiming 5 from l1)
            ClaimResponse cRequested = claimService.createClaim(new CreateClaimRequest(rxItem1Id, l1.getId(), 5), patient1.getId());

            // Status 5: CANCELLED (patient1 claiming 2 from l4 then cancelling immediately)
            ClaimResponse cCancelled = claimService.createClaim(new CreateClaimRequest(rxItem2Id, l4.getId(), 2), patient1.getId());
            claimService.cancelClaim(cCancelled.getId(), patient1.getId(), "Patient no longer requires surplus quantity");

            // Status 7: ADMIN_REJECTED (patient1 claiming 5 from l4 then admin rejects immediately)
            ClaimResponse cRejected = claimService.createClaim(new CreateClaimRequest(rxItem2Id, l4.getId(), 5), patient1.getId());
            asAdmin(admin, () -> adminClaimService.rejectClaim(cRejected.getId(), "Ineligible patient geographic delivery route", admin.getId()));

            // Status 2: ADMIN_APPROVED (patient1 claiming 10 from l4)
            ClaimResponse cApproved = claimService.createClaim(new CreateClaimRequest(rxItem2Id, l4.getId(), 10), patient1.getId());
            asAdmin(admin, () -> adminClaimService.approveClaim(cApproved.getId(), "Approved for distribution", admin.getId()));

            // Status 3: HANDOVER_ARRANGED (patient1 claiming 5 from l7)
            ClaimResponse cArranged = claimService.createClaim(new CreateClaimRequest(rxItem1Id, l7.getId(), 5), patient1.getId());
            asAdmin(admin, () -> {
                adminClaimService.approveClaim(cArranged.getId(), "Approved for distribution", admin.getId());
                adminClaimService.arrangeHandover(cArranged.getId(), "Collect from community center counter A", admin.getId());
            });

            // Status 4: COMPLETED (patient1 claiming 15 from l9) -> fills listing 9 completely
            ClaimResponse cCompleted = claimService.createClaim(new CreateClaimRequest(rxItem1Id, l9.getId(), 15), patient1.getId());
            asAdmin(admin, () -> {
                adminClaimService.approveClaim(cCompleted.getId(), "Approved for immediate handover", admin.getId());
                adminClaimService.arrangeHandover(cCompleted.getId(), "Counter 3 collection point", admin.getId());
            });
            claimService.confirmHandoverByParty(cCompleted.getId(), patient1.getId());
            claimService.confirmHandoverByParty(cCompleted.getId(), donor3.getId());

            // Status 6: ISSUE_REPORTED (patient1 claiming 2 from l2, approved & arranged, then issue reported)
            ClaimResponse cIssue = claimService.createClaim(new CreateClaimRequest(rxItem3Id, l2.getId(), 2), patient1.getId());
            asAdmin(admin, () -> {
                adminClaimService.approveClaim(cIssue.getId(), "Approved", admin.getId());
                adminClaimService.arrangeHandover(cIssue.getId(), "Collect at clinic", admin.getId());
            });
            claimService.reportIssue(cIssue.getId(), "Medicine cold-chain temperature indicator breached", patient1.getId());

            // Status: Fully reserve listing 8 (patient1 claiming 10 from l8 and getting admin approved)
            ClaimResponse cReserveL8 = claimService.createClaim(new CreateClaimRequest(rxItem1Id, l8.getId(), 10), patient1.getId());
            asAdmin(admin, () -> adminClaimService.approveClaim(cReserveL8.getId(), "Reserved full batch", admin.getId()));

            // 8. Open User Report (patient1 reporting suspicious listing details on listing 1)
            asUser(patient1, () -> userReportService.createReport(
                    CreateReportRequest.builder()
                            .reportType(ReportType.SUSPICIOUS_LISTING)
                            .listingId(l1.getId())
                            .description("Listing photo packaging batch text appears misaligned with physical description.")
                            .build(),
                    patient1.getId()
            ));

            log.info("Demo data seeding completed successfully.");
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private User registerUser(String email, String fullName, String phone, UserRole role, DonorType donorType,
                              String nicNumber, String district, BigDecimal latitude, BigDecimal longitude,
                              String pharmacyName, String pharmacyRegNo, String pharmacyLicNo, String slmcRegNo) {
        RegisterRequest req = RegisterRequest.builder()
                .email(email)
                .password(demoPassword)
                .fullName(fullName)
                .phone(phone)
                .role(role)
                .donorType(donorType)
                .nicNumber(nicNumber)
                .district(district)
                .latitude(latitude)
                .longitude(longitude)
                .pharmacyName(pharmacyName)
                .pharmacyRegistrationNo(pharmacyRegNo)
                .pharmacyLicenseNo(pharmacyLicNo)
                .doctorCouncilRegNo(slmcRegNo)
                .build();

        authService.register(req);
        User user = userRepository.findByEmail(email).orElseThrow();

        // Upload verification documents (NIC for all, plus Pharmacy License for pharmacy donors)
        uploadSyntheticFile(user, "nic_" + email + ".png", FilePurpose.NIC, "DEMO - NOT A REAL DOCUMENT");
        if (role == UserRole.DONOR && donorType == DonorType.PHARMACY) {
            uploadSyntheticFile(user, "license_" + email + ".png", FilePurpose.PHARMACY_LICENSE, "DEMO - NOT A REAL DOCUMENT");
        }

        return user;
    }

    private FileUploadResponse uploadSyntheticFile(User uploader, String filename, FilePurpose purpose, String label) {
        byte[] pngBytes = createSyntheticPng(label);
        MultipartFile multipartFile = new MultipartFile() {
            @Override public String getName() { return "file"; }
            @Override public String getOriginalFilename() { return filename; }
            @Override public String getContentType() { return "image/png"; }
            @Override public boolean isEmpty() { return pngBytes.length == 0; }
            @Override public long getSize() { return pngBytes.length; }
            @Override public byte[] getBytes() { return pngBytes; }
            @Override public InputStream getInputStream() { return new ByteArrayInputStream(pngBytes); }
            @Override public void transferTo(File dest) throws IOException, IllegalStateException {
                Files.write(dest.toPath(), pngBytes);
            }
        };

        return fileService.upload(multipartFile, purpose, uploader);
    }

    private byte[] createSyntheticPng(String text) {
        BufferedImage image = new BufferedImage(320, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 320, 100);
        g.setColor(new Color(200, 0, 0));
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString(text, 20, 55);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", baos);
        } catch (IOException e) {
            throw new RuntimeException("Failed to generate demo PNG image", e);
        }
        return baos.toByteArray();
    }

    private void asAdmin(User admin, Runnable action) {
        UserPrincipal principal = UserPrincipal.fromUser(admin);
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            action.run();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void asUser(User user, Runnable action) {
        UserPrincipal principal = UserPrincipal.fromUser(user);
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            action.run();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
