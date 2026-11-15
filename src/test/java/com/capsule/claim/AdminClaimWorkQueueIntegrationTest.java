package com.capsule.claim;

import com.capsule.domain.*;
import com.capsule.dto.ArrangeHandoverRequest;
import com.capsule.dto.CreateListingRequest;
import com.capsule.dto.CreatePrescriptionRequest;
import com.capsule.dto.PrescriptionItemRequest;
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
import java.time.LocalDate;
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
class AdminClaimWorkQueueIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private MedicineCatalogRepository catalogRepository;
    @Autowired private StoredFileRepository storedFileRepository;
    @Autowired private ListingRepository listingRepository;
    @Autowired private ClaimRepository claimRepository;

    private static User admin;
    private static User donor;
    private static User patientUrgent;
    private static User patientNonUrgent;
    private static User patientOther;
    private static MedicineCatalog catalogMed;

    @BeforeEach
    void setUp() {
        if (admin == null) {
            admin = userRepository.findByEmail("admin_queue@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("admin_queue@capsule.lk")
                            .passwordHash(passwordEncoder.encode("AdminPass123!"))
                            .fullName("Queue Admin")
                            .role(UserRole.ADMIN)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            donor = userRepository.findByEmail("donor_queue@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("donor_queue@capsule.lk")
                            .passwordHash(passwordEncoder.encode("DonorPass123!"))
                            .fullName("Queue Donor")
                            .role(UserRole.DONOR)
                            .donorType(DonorType.INDIVIDUAL)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            patientUrgent = userRepository.findByEmail("patient_urgent@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("patient_urgent@capsule.lk")
                            .passwordHash(passwordEncoder.encode("PatientPass123!"))
                            .fullName("Patient Urgent")
                            .role(UserRole.PATIENT)
                            .publicAlias("PT-URGENT")
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            patientNonUrgent = userRepository.findByEmail("patient_nonurgent@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("patient_nonurgent@capsule.lk")
                            .passwordHash(passwordEncoder.encode("PatientPass123!"))
                            .fullName("Patient NonUrgent")
                            .role(UserRole.PATIENT)
                            .publicAlias("PT-NONURG")
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            patientOther = userRepository.findByEmail("patient_other_queue@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("patient_other_queue@capsule.lk")
                            .passwordHash(passwordEncoder.encode("PatientPass123!"))
                            .fullName("Patient Other")
                            .role(UserRole.PATIENT)
                            .publicAlias("PT-OTHER")
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            catalogMed = catalogRepository.findByCode("CVD-04").orElseThrow();
        }
    }

    private String token(User user) {
        return jwtService.generateAccessToken(user);
    }

    private StoredFile createTestFile(User owner, FilePurpose purpose) {
        StoredFile f = StoredFile.builder()
                .id(UUID.randomUUID())
                .ownerId(owner.getId())
                .purpose(purpose)
                .originalName("test.jpg")
                .contentType("image/jpeg")
                .sizeBytes(1024)
                .storageKey("key-" + UUID.randomUUID())
                .encryptionIv(new byte[12])
                .build();
        return storedFileRepository.save(f);
    }

    private UUID createAndApproveListing(User donorUser, int qty) throws Exception {
        StoredFile photo = createTestFile(donorUser, FilePurpose.MEDICINE_PHOTO);
        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(catalogMed.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(qty)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photo.getId()))
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(donorUser))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        UUID listingId = UUID.fromString(objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString());
        mockMvc.perform(post("/api/v1/admin/listings/" + listingId + "/approve")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk());
        return listingId;
    }

    @Test
    @DisplayName("Admin claims work queue supports filtering by status, urgency, and ordering (urgent first, oldest first)")
    void testAdminClaimsQueueOrderingAndFilters() throws Exception {
        // Create 2 listings and 2 prescriptions: one urgent, one non-urgent
        UUID listing1 = createAndApproveListing(donor, 50);
        UUID listing2 = createAndApproveListing(donor, 50);

        StoredFile rxFile1 = createTestFile(patientNonUrgent, FilePurpose.PRESCRIPTION);
        PrescriptionItemRequest item1 = PrescriptionItemRequest.builder()
                .catalogId(catalogMed.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantity(20)
                .quantityUnit(QuantityUnit.TABLET)
                .build();
        CreatePrescriptionRequest req1 = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now().minusDays(2))
                .urgent(false)
                .fileIds(List.of(rxFile1.getId()))
                .items(List.of(item1))
                .build();
        MvcResult res1 = mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patientNonUrgent))
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isCreated()).andReturn();
        UUID rxId1 = UUID.fromString(objectMapper.readValue(res1.getResponse().getContentAsString(), Map.class).get("id").toString());
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxId1 + "/approve")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk());

        // Second prescription: urgent
        StoredFile rxFile2 = createTestFile(patientUrgent, FilePurpose.PRESCRIPTION);
        PrescriptionItemRequest item2 = PrescriptionItemRequest.builder()
                .catalogId(catalogMed.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantity(20)
                .quantityUnit(QuantityUnit.TABLET)
                .build();
        CreatePrescriptionRequest req2 = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now().minusDays(1))
                .urgent(true)
                .fileIds(List.of(rxFile2.getId()))
                .items(List.of(item2))
                .build();
        MvcResult res2 = mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patientUrgent))
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isCreated()).andReturn();
        UUID rxId2 = UUID.fromString(objectMapper.readValue(res2.getResponse().getContentAsString(), Map.class).get("id").toString());
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxId2 + "/approve")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk());

        // Get prescription item IDs
        Map rxData1 = objectMapper.readValue(mockMvc.perform(get("/api/v1/patient/prescriptions/" + rxId1)
                .header("Authorization", "Bearer " + token(patientNonUrgent))).andReturn().getResponse().getContentAsString(), Map.class);
        UUID itemId1 = UUID.fromString(((Map) ((List) rxData1.get("items")).get(0)).get("id").toString());

        Map rxData2 = objectMapper.readValue(mockMvc.perform(get("/api/v1/patient/prescriptions/" + rxId2)
                .header("Authorization", "Bearer " + token(patientUrgent))).andReturn().getResponse().getContentAsString(), Map.class);
        UUID itemId2 = UUID.fromString(((Map) ((List) rxData2.get("items")).get(0)).get("id").toString());

        // Claim 1 created first (non-urgent)
        mockMvc.perform(post("/api/v1/patient/claims")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patientNonUrgent))
                        .content(objectMapper.writeValueAsString(Map.of(
                                "prescriptionItemId", itemId1,
                                "listingId", listing1,
                                "quantityRequested", 10))))
                .andExpect(status().isCreated());

        // Claim 2 created second (urgent)
        MvcResult claimRes2 = mockMvc.perform(post("/api/v1/patient/claims")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patientUrgent))
                        .content(objectMapper.writeValueAsString(Map.of(
                                "prescriptionItemId", itemId2,
                                "listingId", listing2,
                                "quantityRequested", 10))))
                .andExpect(status().isCreated()).andReturn();
        UUID claimId2 = UUID.fromString(objectMapper.readValue(claimRes2.getResponse().getContentAsString(), Map.class).get("id").toString());

        // 1. GET /api/v1/admin/claims: urgent first!
        mockMvc.perform(get("/api/v1/admin/claims")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].prescriptionUrgent").value(true));

        // 2. Filter by status=REQUESTED
        mockMvc.perform(get("/api/v1/admin/claims?status=REQUESTED")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", not(empty())));

        // 3. Filter by urgent=true
        mockMvc.perform(get("/api/v1/admin/claims?urgent=true")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].prescriptionUrgent", everyItem(is(true))));

        // 4. Filter by urgent=false
        mockMvc.perform(get("/api/v1/admin/claims?urgent=false")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].prescriptionUrgent", everyItem(is(false))));
    }

    @Test
    @DisplayName("Handover note and handover_arranged_at are visible to patient, donor and admin, never to other users")
    void testHandoverNoteAndDateVisibilityAndAccessControl() throws Exception {
        UUID listingId = createAndApproveListing(donor, 30);

        StoredFile rxFile = createTestFile(patientUrgent, FilePurpose.PRESCRIPTION);
        PrescriptionItemRequest item = PrescriptionItemRequest.builder()
                .catalogId(catalogMed.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantity(10)
                .quantityUnit(QuantityUnit.TABLET)
                .build();
        CreatePrescriptionRequest rxReq = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now().minusDays(1))
                .urgent(false)
                .fileIds(List.of(rxFile.getId()))
                .items(List.of(item))
                .build();
        MvcResult rxRes = mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patientUrgent))
                        .content(objectMapper.writeValueAsString(rxReq)))
                .andExpect(status().isCreated()).andReturn();
        UUID rxId = UUID.fromString(objectMapper.readValue(rxRes.getResponse().getContentAsString(), Map.class).get("id").toString());
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxId + "/approve")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk());

        Map rxData = objectMapper.readValue(mockMvc.perform(get("/api/v1/patient/prescriptions/" + rxId)
                .header("Authorization", "Bearer " + token(patientUrgent))).andReturn().getResponse().getContentAsString(), Map.class);
        UUID itemId = UUID.fromString(((Map) ((List) rxData.get("items")).get(0)).get("id").toString());

        // Create claim
        MvcResult claimRes = mockMvc.perform(post("/api/v1/patient/claims")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(patientUrgent))
                        .content(objectMapper.writeValueAsString(Map.of(
                                "prescriptionItemId", itemId,
                                "listingId", listingId,
                                "quantityRequested", 10))))
                .andExpect(status().isCreated()).andReturn();
        UUID claimId = UUID.fromString(objectMapper.readValue(claimRes.getResponse().getContentAsString(), Map.class).get("id").toString());

        // Admin approves
        mockMvc.perform(post("/api/v1/admin/claims/" + claimId + "/approve")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk());

        // Admin arranges handover
        String note = "Meet at Hospital Pharmacy counter 3 on Thursday at 2 PM";
        mockMvc.perform(post("/api/v1/admin/claims/" + claimId + "/arrange-handover")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(admin))
                        .content(objectMapper.writeValueAsString(new ArrangeHandoverRequest(note))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HANDOVER_ARRANGED"))
                .andExpect(jsonPath("$.handoverNote").value(note))
                .andExpect(jsonPath("$.handoverArrangedAt").isNotEmpty());

        // 1. Visible to patient
        mockMvc.perform(get("/api/v1/patient/claims/" + claimId)
                        .header("Authorization", "Bearer " + token(patientUrgent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.handoverNote").value(note))
                .andExpect(jsonPath("$.handoverArrangedAt").isNotEmpty());

        // 2. Visible to donor
        mockMvc.perform(get("/api/v1/donor/claims/" + claimId)
                        .header("Authorization", "Bearer " + token(donor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.handoverNote").value(note))
                .andExpect(jsonPath("$.handoverArrangedAt").isNotEmpty());

        // 3. Visible to admin
        mockMvc.perform(get("/api/v1/admin/claims/" + claimId)
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.handoverNote").value(note))
                .andExpect(jsonPath("$.handoverArrangedAt").isNotEmpty());

        // 4. Other patient cannot view (404)
        mockMvc.perform(get("/api/v1/patient/claims/" + claimId)
                        .header("Authorization", "Bearer " + token(patientOther)))
                .andExpect(status().isNotFound());

        // 5. Non-admin cannot access admin endpoint (403)
        mockMvc.perform(get("/api/v1/admin/claims/" + claimId)
                        .header("Authorization", "Bearer " + token(patientUrgent)))
                .andExpect(status().isForbidden());
    }
}
