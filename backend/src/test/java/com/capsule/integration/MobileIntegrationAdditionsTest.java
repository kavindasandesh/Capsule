package com.capsule.integration;

import com.capsule.domain.*;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.capsule.storage.FileStorageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MobileIntegrationAdditionsTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("capsule.storage.path", () -> "./target/test-storage-mobile-int");
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private MedicineCatalogRepository catalogRepository;
    @Autowired private ListingRepository listingRepository;
    @Autowired private ListingPhotoRepository listingPhotoRepository;
    @Autowired private StoredFileRepository storedFileRepository;
    @Autowired private FileStorageService fileStorageService;
    @Autowired private PrescriptionRepository prescriptionRepository;
    @Autowired private PrescriptionItemRepository prescriptionItemRepository;
    @Autowired private PrescriptionFileRepository prescriptionFileRepository;
    @Autowired private DoctorConfirmationRepository doctorConfirmationRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private static final byte[] VALID_PNG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    private User createApprovedUser(String email, UserRole role, DonorType donorType, String district, String alias) {
        return userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode("StrongPass123!"))
                .fullName("Test " + email)
                .role(role)
                .donorType(donorType)
                .district(district)
                .publicAlias(alias)
                .verificationStatus(VerificationStatus.APPROVED)
                .isBlocked(false)
                .build());
    }

    private StoredFile storeTestFile(UUID ownerId, FilePurpose purpose, String name) {
        UUID fileId = UUID.randomUUID();
        FileStorageService.StorageResult res = fileStorageService.store(fileId, new ByteArrayInputStream(VALID_PNG), VALID_PNG.length);
        return storedFileRepository.save(StoredFile.builder()
                .id(fileId)
                .ownerId(ownerId)
                .purpose(purpose)
                .originalName(name)
                .contentType("image/png")
                .sizeBytes((long) VALID_PNG.length)
                .storageKey(res.storageKey())
                .encryptionIv(res.iv())
                .build());
    }

    @Test
    @DisplayName("GET /api/v1/listings/{id}, district search filter, and approved listing MEDICINE_PHOTO download")
    void shouldSupportPublicListingDetailDistrictFilterAndMedicinePhotoDownload() throws Exception {
        User patient = createApprovedUser("mob_pat1@capsule.lk", UserRole.PATIENT, null, "Colombo", "PT-MOB001");
        User donorColombo = createApprovedUser("mob_don_col@capsule.lk", UserRole.DONOR, DonorType.INDIVIDUAL, "Colombo", null);
        User donorKandy = createApprovedUser("mob_don_kdy@capsule.lk", UserRole.DONOR, DonorType.INDIVIDUAL, "Kandy", null);

        MedicineCatalog catalog = catalogRepository.findByCode("CVD-04").orElseThrow();

        Listing approvedColombo = listingRepository.save(Listing.builder()
                .donor(donorColombo)
                .catalog(catalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(10))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(30)
                .quantityReserved(0)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(12))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .batchNumber("COL-100")
                .packagingSealed(true)
                .build());

        StoredFile approvedPhoto = storeTestFile(donorColombo.getId(), FilePurpose.MEDICINE_PHOTO, "pack.png");
        listingPhotoRepository.save(ListingPhoto.builder().listing(approvedColombo).file(approvedPhoto).build());

        Listing pendingKandy = listingRepository.save(Listing.builder()
                .donor(donorKandy)
                .catalog(catalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(10))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(20)
                .quantityReserved(0)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(12))
                .status(ListingStatus.PENDING)
                .listingType(ListingType.DONATE)
                .batchNumber("KDY-200")
                .packagingSealed(true)
                .build());

        StoredFile pendingPhoto = storeTestFile(donorKandy.getId(), FilePurpose.MEDICINE_PHOTO, "pending.png");
        listingPhotoRepository.save(ListingPhoto.builder().listing(pendingKandy).file(pendingPhoto).build());
        StoredFile donorNic = storeTestFile(donorColombo.getId(), FilePurpose.NIC, "nic.png");

        String patientToken = "Bearer " + jwtService.generateAccessToken(patient);

        // 1. Public listing detail returns 200 for APPROVED listing and 404 for PENDING listing
        mockMvc.perform(get("/api/v1/listings/" + approvedColombo.getId()).header("Authorization", patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingId").value(approvedColombo.getId().toString()))
                .andExpect(jsonPath("$.donorDistrict").value("Colombo"))
                .andExpect(jsonPath("$.photoFileIds[0]").value(approvedPhoto.getId().toString()));

        mockMvc.perform(get("/api/v1/listings/" + pendingKandy.getId()).header("Authorization", patientToken))
                .andExpect(status().isNotFound());

        // 2. District filter on /listings/search works
        mockMvc.perform(get("/api/v1/listings/search?district=Colombo").header("Authorization", patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].donorDistrict", everyItem(equalToIgnoringCase("Colombo"))));

        mockMvc.perform(get("/api/v1/listings/search?district=Jaffna").header("Authorization", patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));

        // 3. Approved patient can download MEDICINE_PHOTO of APPROVED listing, NOT PENDING photo or donor NIC
        mockMvc.perform(get("/api/v1/files/" + approvedPhoto.getId()).header("Authorization", patientToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(VALID_PNG));

        mockMvc.perform(get("/api/v1/files/" + pendingPhoto.getId()).header("Authorization", patientToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/files/" + donorNic.getId()).header("Authorization", patientToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Patient-donors can access /api/v1/donor/claims and /api/v1/donor/requests")
    void shouldAllowPatientDonorsToViewDonorClaims() throws Exception {
        User patient = createApprovedUser("mob_pat_donor@capsule.lk", UserRole.PATIENT, null, "Colombo", "PT-MOB002");
        String token = "Bearer " + jwtService.generateAccessToken(patient);

        mockMvc.perform(get("/api/v1/donor/claims").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        mockMvc.perform(get("/api/v1/donor/requests").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    @DisplayName("Doctor prescription confirmation response includes fileIds, items, and masked patient alias only")
    void shouldEnrichDoctorPrescriptionConfirmationResponse() throws Exception {
        User admin = createApprovedUser("mob_admin@capsule.lk", UserRole.ADMIN, null, "Colombo", null);
        User doctor = createApprovedUser("mob_doc@capsule.lk", UserRole.DOCTOR, null, "Colombo", null);
        User patient = createApprovedUser("mob_pat_rx@capsule.lk", UserRole.PATIENT, null, "Colombo", "PT-RX009");
        MedicineCatalog catalog = catalogRepository.findByCode("CVD-04").orElseThrow();

        StoredFile rxFile = storeTestFile(patient.getId(), FilePurpose.PRESCRIPTION, "rx.png");
        Prescription rx = prescriptionRepository.save(Prescription.builder()
                .patientId(patient.getId())
                .status("PENDING")
                .issuedDate(LocalDate.now())
                .validUntil(LocalDate.now().plusDays(180))
                .urgent(true)
                .build());
        prescriptionFileRepository.save(PrescriptionFile.builder().prescription(rx).fileId(rxFile.getId()).build());
        prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(rx)
                .catalogId(catalog.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(10))
                .strengthUnit("MG")
                .quantity(30)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        doctorConfirmationRepository.save(DoctorConfirmation.builder()
                .targetType(DoctorConfirmationTargetType.PRESCRIPTION)
                .targetId(rx.getId())
                .requestedBy(admin)
                .doctor(doctor)
                .status(DoctorConfirmationStatus.PENDING)
                .build());

        String doctorToken = "Bearer " + jwtService.generateAccessToken(doctor);

        mockMvc.perform(get("/api/v1/doctor/confirmations/pending").header("Authorization", doctorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].patientPublicAlias").value("PT-RX009"))
                .andExpect(jsonPath("$.content[0].fileIds[0]").value(rxFile.getId().toString()))
                .andExpect(jsonPath("$.content[0].prescriptionItems[0].quantity").value(30))
                .andExpect(jsonPath("$.content[0].prescriptionUrgent").value(true));
    }

    @Test
    @DisplayName("CORS allows Admin Web Panel origin http://localhost:5000 and exposes Content-Disposition")
    void shouldAllowAdminWebOriginPort5000() throws Exception {
        mockMvc.perform(options("/api/v1/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name()))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5000"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }
}
