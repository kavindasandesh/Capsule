package com.capsule.resubmission;

import com.capsule.domain.*;
import com.capsule.dto.CreateListingRequest;
import com.capsule.dto.ReasonRequest;
import com.capsule.dto.UpdateListingRequest;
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
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class ResubmissionIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private StoredFileRepository storedFileRepository;
    @Autowired private ListingRepository listingRepository;
    @Autowired private MedicineCatalogRepository catalogRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private static User admin;
    private static MedicineCatalog catalogMed;

    @BeforeEach
    void setUp() {
        if (admin == null) {
            admin = userRepository.findByEmail("admin_resubmit@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("admin_resubmit@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Admin Resubmit")
                            .role(UserRole.ADMIN)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            catalogMed = catalogRepository.findByCode("CVD-04").orElseThrow();
        }
    }

    private String token(User user) {
        return jwtService.generateAccessToken(user);
    }

    private StoredFile createTestFile(User owner, FilePurpose purpose, Instant createdAt) {
        StoredFile f = StoredFile.builder()
                .id(UUID.randomUUID())
                .ownerId(owner.getId())
                .purpose(purpose)
                .originalName("test_file.jpg")
                .contentType("image/jpeg")
                .sizeBytes(1024)
                .storageKey("key-" + UUID.randomUUID())
                .encryptionIv(new byte[12])
                .build();
        StoredFile saved = storedFileRepository.save(f);
        jdbcTemplate.update("UPDATE stored_files SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(createdAt), saved.getId());
        return storedFileRepository.findById(saved.getId()).orElseThrow();
    }

    @Test
    @DisplayName("User resubmission: rejected user with new NIC resubmits successfully, clears verified fields")
    void testUserResubmissionSuccess() throws Exception {
        User rejectedUser = userRepository.save(User.builder()
                .email("rej_user_" + UUID.randomUUID() + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("Rejected User")
                .role(UserRole.PATIENT)
                .verificationStatus(VerificationStatus.REJECTED)
                .rejectionReason("NIC document illegible")
                .verifiedBy(admin.getId())
                .verifiedAt(Instant.now().minus(2, ChronoUnit.DAYS))
                .resubmissionCount(0)
                .build());

        // Upload old NIC before rejection time
        createTestFile(rejectedUser, FilePurpose.NIC, Instant.now().minus(3, ChronoUnit.DAYS));

        // 1. Resubmit without new NIC -> 400 Bad Request
        mockMvc.perform(post("/api/v1/users/me/resubmit")
                        .header("Authorization", "Bearer " + token(rejectedUser)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("At least one new NIC file")));

        // 2. Upload new NIC after rejection time
        createTestFile(rejectedUser, FilePurpose.NIC, Instant.now());

        // 3. Resubmit now succeeds
        mockMvc.perform(post("/api/v1/users/me/resubmit")
                        .header("Authorization", "Bearer " + token(rejectedUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.resubmissionCount").value(1));

        User reloaded = userRepository.findById(rejectedUser.getId()).orElseThrow();
        assertThat(reloaded.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(reloaded.getVerifiedBy()).isNull();
        assertThat(reloaded.getVerifiedAt()).isNull();
        assertThat(reloaded.getResubmissionCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("User resubmission: limits to maximum 3 attempts and blocks blocked users")
    void testUserResubmissionLimits() throws Exception {
        // User with 3 resubmissions already
        User maxedOutUser = userRepository.save(User.builder()
                .email("max_user_" + UUID.randomUUID() + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("Max User")
                .role(UserRole.PATIENT)
                .verificationStatus(VerificationStatus.REJECTED)
                .verifiedAt(Instant.now().minus(2, ChronoUnit.DAYS))
                .resubmissionCount(3)
                .build());

        createTestFile(maxedOutUser, FilePurpose.NIC, Instant.now());

        // 4th attempt rejected -> 400 Bad Request
        mockMvc.perform(post("/api/v1/users/me/resubmit")
                        .header("Authorization", "Bearer " + token(maxedOutUser)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Maximum resubmission limit reached")));

        // Blocked user cannot resubmit -> 401 Unauthorized (JWT revoked on blocked)
        User blockedUser = userRepository.save(User.builder()
                .email("blocked_rej_" + UUID.randomUUID() + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("Blocked Rej")
                .role(UserRole.PATIENT)
                .verificationStatus(VerificationStatus.REJECTED)
                .isBlocked(true)
                .build());

        mockMvc.perform(post("/api/v1/users/me/resubmit")
                        .header("Authorization", "Bearer " + token(blockedUser)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Editing a REJECTED listing returns it to PENDING and clears rejection reason & verification fields")
    void testDonorEditingRejectedListingReturnsToPending() throws Exception {
        User donor = userRepository.save(User.builder()
                .email("donor_rej_edit_" + UUID.randomUUID() + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("Donor Rej Edit")
                .role(UserRole.DONOR)
                .donorType(DonorType.INDIVIDUAL)
                .verificationStatus(VerificationStatus.APPROVED)
                .build());

        StoredFile photo = createTestFile(donor, FilePurpose.MEDICINE_PHOTO, Instant.now());

        // Create listing
        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(catalogMed.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(30)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photo.getId()))
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(donor))
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated()).andReturn();
        UUID listingId = UUID.fromString(objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString());

        // Admin rejects listing with reason
        mockMvc.perform(post("/api/v1/admin/listings/" + listingId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(admin))
                        .content(objectMapper.writeValueAsString(new ReasonRequest("Invalid packaging photo"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Invalid packaging photo"));

        // Donor edits listing: updates batch number
        UpdateListingRequest upd = UpdateListingRequest.builder()
                .batchNumber("CORRECT-BATCH-100")
                .build();

        mockMvc.perform(put("/api/v1/donor/listings/" + listingId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(donor))
                        .content(objectMapper.writeValueAsString(upd)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.rejectionReason").doesNotExist())
                .andExpect(jsonPath("$.verifiedBy").doesNotExist())
                .andExpect(jsonPath("$.verifiedAt").doesNotExist());

        Listing reloaded = listingRepository.findById(listingId).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ListingStatus.PENDING);
        assertThat(reloaded.getRejectionReason()).isNull();
        assertThat(reloaded.getVerifiedBy()).isNull();
        assertThat(reloaded.getVerifiedAt()).isNull();
    }
}
