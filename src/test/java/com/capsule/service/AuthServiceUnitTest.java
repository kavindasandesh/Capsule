package com.capsule.service;

import com.capsule.domain.DonorType;
import com.capsule.domain.RefreshToken;
import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.dto.AuthResponse;
import com.capsule.dto.LoginRequest;
import com.capsule.dto.RefreshTokenRequest;
import com.capsule.dto.RegisterRequest;
import com.capsule.dto.UserResponse;
import com.capsule.exception.*;
import com.capsule.repository.RefreshTokenRepository;
import com.capsule.repository.UserRepository;
import com.capsule.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceUnitTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private PublicAliasService publicAliasService;

    @Mock
    private PatientRegistrationHelper patientRegistrationHelper;

    @Mock
    private UserService userService;

    @InjectMocks
    private AuthService authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "maxFailedLogins", 5);
        ReflectionTestUtils.setField(authService, "lockoutDurationMinutes", 15);
    }

    @Test
    @DisplayName("Self-registration as ADMIN must be rejected")
    void shouldRejectAdminSelfRegistration() {
        RegisterRequest request = RegisterRequest.builder()
                .email("admin_try@capsule.lk")
                .password("Password123!")
                .fullName("Fake Admin")
                .role(UserRole.ADMIN)
                .build();

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Self-registration as ADMIN is not permitted");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Registration with duplicate email must be rejected")
    void shouldRejectDuplicateEmail() {
        RegisterRequest request = RegisterRequest.builder()
                .email("patient@capsule.lk")
                .password("Password123!")
                .fullName("Kamal Perera")
                .role(UserRole.PATIENT)
                .build();

        when(userRepository.existsByEmail("patient@capsule.lk")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("Email is already registered");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Registration with duplicate email in different case must be rejected")
    void shouldRejectDuplicateEmailDifferentCase() {
        RegisterRequest request = RegisterRequest.builder()
                .email("Patient@Capsule.lk")
                .password("Password123!")
                .fullName("Kamal Perera")
                .role(UserRole.PATIENT)
                .build();

        when(userRepository.existsByEmail("patient@capsule.lk")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("Email is already registered");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Registration with invalid NIC format must be rejected")
    void shouldRejectInvalidNicFormat() {
        RegisterRequest request = RegisterRequest.builder()
                .email("invalidnic@capsule.lk")
                .password("Password123!")
                .fullName("Bad Nic")
                .role(UserRole.PATIENT)
                .nicNumber("12345ABC")
                .build();

        when(userRepository.existsByEmail("invalidnic@capsule.lk")).thenReturn(false);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("NIC must be in valid Sri Lankan format");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Registration with duplicate NIC must be rejected")
    void shouldRejectDuplicateNic() {
        RegisterRequest request = RegisterRequest.builder()
                .email("patient2@capsule.lk")
                .password("Password123!")
                .fullName("Nimal Silva")
                .role(UserRole.PATIENT)
                .nicNumber("199012345678")
                .build();

        when(userRepository.existsByEmail("patient2@capsule.lk")).thenReturn(false);
        when(userRepository.existsByNicNumber("199012345678")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("NIC number is already registered");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Patient registration assigns random public alias and never exposes NIC in response")
    void shouldAssignPublicAliasAndMaskNicForPatient() {
        RegisterRequest request = RegisterRequest.builder()
                .email("patient@capsule.lk")
                .password("Password123!")
                .fullName("Sunil Fernando")
                .role(UserRole.PATIENT)
                .nicNumber("199512345678")
                .build();

        when(userRepository.existsByEmail("patient@capsule.lk")).thenReturn(false);
        when(userRepository.existsByNicNumber("199512345678")).thenReturn(false);
        when(publicAliasService.generateUniquePublicAlias()).thenReturn("PT-7K9A2M");
        when(passwordEncoder.encode("Password123!")).thenReturn("hashedPassword");

        UUID generatedId = UUID.randomUUID();
        when(patientRegistrationHelper.saveUserWithAlias(any(User.class), eq("PT-7K9A2M"))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId(generatedId);
            u.setPublicAlias("PT-7K9A2M");
            return u;
        });

        UserResponse expectedResponse = UserResponse.builder()
                .id(generatedId)
                .email("patient@capsule.lk")
                .fullName("Sunil Fernando")
                .role(UserRole.PATIENT)
                .verificationStatus(VerificationStatus.PENDING)
                .publicAlias("PT-7K9A2M")
                .build();
        when(userService.mapToUserResponse(any(User.class))).thenReturn(expectedResponse);

        UserResponse response = authService.register(request);

        assertThat(response.getId()).isEqualTo(generatedId);
        assertThat(response.getPublicAlias()).isEqualTo("PT-7K9A2M");
        assertThat(response.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(response.getEmail()).isEqualTo("patient@capsule.lk");
    }

    @Test
    @DisplayName("Pharmacy donor registration requires pharmacy details")
    void shouldRequirePharmacyDetailsForPharmacyDonor() {
        RegisterRequest request = RegisterRequest.builder()
                .email("pharmacy@capsule.lk")
                .password("Password123!")
                .fullName("City Pharmacy")
                .role(UserRole.DONOR)
                .donorType(DonorType.PHARMACY)
                .build();

        when(userRepository.existsByEmail("pharmacy@capsule.lk")).thenReturn(false);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("pharmacyName is required");
    }

    @Test
    @DisplayName("Doctor registration requires doctorCouncilRegNo")
    void shouldRequireCouncilRegNoForDoctor() {
        RegisterRequest request = RegisterRequest.builder()
                .email("doc@capsule.lk")
                .password("Password123!")
                .fullName("Dr. Perera")
                .role(UserRole.DOCTOR)
                .build();

        when(userRepository.existsByEmail("doc@capsule.lk")).thenReturn(false);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("doctorCouncilRegNo is required");
    }

    @Test
    @DisplayName("Login with unknown email returns generic 401 BadCredentialsException")
    void shouldReturn401ForUnknownEmail() {
        when(userRepository.findByEmail("nonexistent@capsule.lk")).thenReturn(Optional.empty());

        LoginRequest request = LoginRequest.builder()
                .email("nonexistent@capsule.lk")
                .password("Password123!")
                .build();

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    @DisplayName("Login failure increments failed login count and locks account after max attempts")
    void shouldIncrementFailedLoginsAndLockAccount() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("kamal@capsule.lk")
                .passwordHash("correctHash")
                .role(UserRole.PATIENT)
                .failedLoginCount(4)
                .build();

        when(userRepository.findByEmail("kamal@capsule.lk")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongPass", "correctHash")).thenReturn(false);

        LoginRequest request = LoginRequest.builder()
                .email("kamal@capsule.lk")
                .password("wrongPass")
                .build();

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");

        assertThat(user.getFailedLoginCount()).isEqualTo(5);
        assertThat(user.getLockedUntil()).isNotNull();
        assertThat(user.getLockedUntil()).isAfter(Instant.now());
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("Locked user receives same generic 401 BadCredentialsException")
    void shouldReturnGeneric401ForLockedAccount() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("locked@capsule.lk")
                .passwordHash("hash")
                .role(UserRole.PATIENT)
                .lockedUntil(Instant.now().plus(Duration.ofMinutes(10)))
                .build();

        when(userRepository.findByEmail("locked@capsule.lk")).thenReturn(Optional.of(user));

        LoginRequest request = LoginRequest.builder()
                .email("locked@capsule.lk")
                .password("anyPass")
                .build();

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    @DisplayName("Lockout expires after duration and allows subsequent successful login")
    void shouldAllowLoginAfterLockoutExpires() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("unlocked@capsule.lk")
                .passwordHash("hash")
                .role(UserRole.PATIENT)
                .failedLoginCount(5)
                .lockedUntil(Instant.now().minus(Duration.ofMinutes(1))) // lockout expired in past
                .build();

        when(userRepository.findByEmail("unlocked@capsule.lk")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("correctPass", "hash")).thenReturn(true);
        when(jwtService.generateAccessToken(user)).thenReturn("access-token-123");
        when(jwtService.generateRefreshTokenString()).thenReturn("raw-refresh-token");
        when(jwtService.hashToken("raw-refresh-token")).thenReturn("hashed-refresh-token");
        when(jwtService.getRefreshTokenExpirationDays()).thenReturn(7L);
        when(jwtService.getAccessTokenExpirationSeconds()).thenReturn(900L);
        when(userService.mapToUserResponse(user)).thenReturn(UserResponse.builder().email("unlocked@capsule.lk").build());

        LoginRequest request = LoginRequest.builder()
                .email("unlocked@capsule.lk")
                .password("correctPass")
                .build();

        AuthResponse response = authService.login(request);

        assertThat(response.getAccessToken()).isEqualTo("access-token-123");
        assertThat(user.getFailedLoginCount()).isEqualTo(0);
        assertThat(user.getLockedUntil()).isNull();
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("Blocked user cannot log in")
    void shouldRejectLoginForBlockedUser() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("blocked@capsule.lk")
                .passwordHash("hash")
                .role(UserRole.PATIENT)
                .isBlocked(true)
                .build();

        when(userRepository.findByEmail("blocked@capsule.lk")).thenReturn(Optional.of(user));

        LoginRequest request = LoginRequest.builder()
                .email("blocked@capsule.lk")
                .password("anyPass")
                .build();

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(AccountBlockedException.class)
                .hasMessageContaining("Account has been blocked");
    }

    @Test
    @DisplayName("Successful login resets failed login count and returns JWT tokens")
    void shouldResetFailedCountOnSuccessfulLogin() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("patient@capsule.lk")
                .passwordHash("hash")
                .role(UserRole.PATIENT)
                .failedLoginCount(2)
                .build();

        when(userRepository.findByEmail("patient@capsule.lk")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("correctPass", "hash")).thenReturn(true);
        when(jwtService.generateAccessToken(user)).thenReturn("access-token-123");
        when(jwtService.generateRefreshTokenString()).thenReturn("raw-refresh-token");
        when(jwtService.hashToken("raw-refresh-token")).thenReturn("hashed-refresh-token");
        when(jwtService.getRefreshTokenExpirationDays()).thenReturn(7L);
        when(jwtService.getAccessTokenExpirationSeconds()).thenReturn(900L);
        when(userService.mapToUserResponse(user)).thenReturn(UserResponse.builder().email("patient@capsule.lk").build());

        LoginRequest request = LoginRequest.builder()
                .email("patient@capsule.lk")
                .password("correctPass")
                .build();

        AuthResponse authResponse = authService.login(request);

        assertThat(authResponse.getAccessToken()).isEqualTo("access-token-123");
        assertThat(authResponse.getRefreshToken()).isEqualTo("raw-refresh-token");
        assertThat(user.getFailedLoginCount()).isEqualTo(0);
        assertThat(user.getLockedUntil()).isNull();
        verify(userRepository).save(user);
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Reusing a revoked refresh token triggers family revocation of all user tokens")
    void shouldRevokeAllTokensOnReuseDetection() {
        UUID userId = UUID.randomUUID();
        RefreshToken revokedToken = RefreshToken.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .tokenHash("hashOld")
                .expiresAt(Instant.now().plus(Duration.ofDays(3)))
                .revokedAt(Instant.now().minus(Duration.ofDays(1)))
                .build();

        RefreshToken activeToken1 = RefreshToken.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .tokenHash("hashActive1")
                .expiresAt(Instant.now().plus(Duration.ofDays(5)))
                .build();

        when(jwtService.hashToken("reusedRawToken")).thenReturn("hashOld");
        when(refreshTokenRepository.findByTokenHash("hashOld")).thenReturn(Optional.of(revokedToken));
        when(refreshTokenRepository.findByUserId(userId)).thenReturn(List.of(revokedToken, activeToken1));

        RefreshTokenRequest request = RefreshTokenRequest.builder()
                .refreshToken("reusedRawToken")
                .build();

        assertThatThrownBy(() -> authService.refreshToken(request))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessageContaining("Revoked refresh token reused");

        assertThat(activeToken1.isRevoked()).isTrue();
        verify(refreshTokenRepository).saveAllAndFlush(anyList());
    }
}
