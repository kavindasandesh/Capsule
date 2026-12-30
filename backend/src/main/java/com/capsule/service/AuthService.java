package com.capsule.service;

import com.capsule.domain.DonorType;
import com.capsule.domain.RefreshToken;
import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.dto.*;
import com.capsule.exception.*;
import com.capsule.repository.RefreshTokenRepository;
import com.capsule.repository.UserRepository;
import com.capsule.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Pattern NIC_PATTERN = Pattern.compile("^([0-9]{9}[vVxX]|[0-9]{12})$");

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PublicAliasService publicAliasService;
    private final PatientRegistrationHelper patientRegistrationHelper;
    private final UserService userService;

    @Value("${capsule.security.max-failed-logins:5}")
    private int maxFailedLogins;

    @Value("${capsule.security.lockout-duration-minutes:15}")
    private int lockoutDurationMinutes;

    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (request.getRole() == UserRole.ADMIN) {
            throw new BadRequestException("Self-registration as ADMIN is not permitted");
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("Email is already registered: " + normalizedEmail);
        }

        String trimmedNic = null;
        if (request.getNicNumber() != null && !request.getNicNumber().isBlank()) {
            trimmedNic = request.getNicNumber().trim();
            if (!NIC_PATTERN.matcher(trimmedNic).matches()) {
                throw new BadRequestException("NIC must be in valid Sri Lankan format (old 9 digits followed by V/X, or new 12 digits)");
            }
            if (userRepository.existsByNicNumber(trimmedNic)) {
                throw new DuplicateResourceException("NIC number is already registered: " + trimmedNic);
            }
        }

        // Role-specific validation
        if (request.getRole() == UserRole.DONOR) {
            if (request.getDonorType() == null) {
                throw new BadRequestException("donorType is required for DONOR registration (INDIVIDUAL or PHARMACY)");
            }
            if (request.getDonorType() == DonorType.PHARMACY) {
                if (request.getPharmacyName() == null || request.getPharmacyName().isBlank()) {
                    throw new BadRequestException("pharmacyName is required for PHARMACY donor registration");
                }
                if (request.getPharmacyRegistrationNo() == null || request.getPharmacyRegistrationNo().isBlank()) {
                    throw new BadRequestException("pharmacyRegistrationNo is required for PHARMACY donor registration");
                }
                if (request.getPharmacyLicenseNo() == null || request.getPharmacyLicenseNo().isBlank()) {
                    throw new BadRequestException("pharmacyLicenseNo is required for PHARMACY donor registration");
                }
            }
        } else if (request.getRole() == UserRole.DOCTOR) {
            if (request.getDoctorCouncilRegNo() == null || request.getDoctorCouncilRegNo().isBlank()) {
                throw new BadRequestException("doctorCouncilRegNo is required for DOCTOR registration");
            }
        }

        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phone(request.getPhone() != null ? request.getPhone().trim() : null)
                .role(request.getRole())
                .donorType(request.getRole() == UserRole.DONOR ? request.getDonorType() : null)
                .nicNumber(trimmedNic)
                .district(request.getDistrict() != null ? request.getDistrict().trim() : null)
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .verificationStatus(VerificationStatus.PENDING)
                .pharmacyName(request.getPharmacyName() != null ? request.getPharmacyName().trim() : null)
                .pharmacyRegistrationNo(request.getPharmacyRegistrationNo() != null ? request.getPharmacyRegistrationNo().trim() : null)
                .pharmacyLicenseNo(request.getPharmacyLicenseNo() != null ? request.getPharmacyLicenseNo().trim() : null)
                .doctorCouncilRegNo(request.getDoctorCouncilRegNo() != null ? request.getDoctorCouncilRegNo().trim() : null)
                .build();

        User savedUser;
        if (request.getRole() == UserRole.PATIENT) {
            savedUser = savePatientWithAliasRetry(user);
        } else {
            savedUser = userRepository.save(user);
        }

        log.info("User registered successfully with ID: {} and role: {}", savedUser.getId(), savedUser.getRole());
        return userService.mapToUserResponse(savedUser);
    }

    private User savePatientWithAliasRetry(User user) {
        for (int attempt = 1; attempt <= 10; attempt++) {
            String candidateAlias = publicAliasService.generateUniquePublicAlias();
            try {
                return patientRegistrationHelper.saveUserWithAlias(user, candidateAlias);
            } catch (DataIntegrityViolationException e) {
                log.warn("Public alias collision in DB on candidate {}, retrying ({}/10)", candidateAlias, attempt);
            }
        }
        throw new IllegalStateException("Failed to persist patient with unique public alias after retries");
    }

    @Transactional(noRollbackFor = {BadCredentialsException.class, AccountBlockedException.class})
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        // Locked account returns the same generic 401 error response
        if (user.isAccountLocked()) {
            log.warn("Login attempt rejected for locked account ID: {}", user.getId());
            throw new BadCredentialsException("Invalid email or password");
        }

        if (user.isBlocked()) {
            throw new AccountBlockedException("Account has been blocked by an administrator");
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            // If a previous lockout has expired, reset the counter so the user gets a fresh attempt window
            if (user.getLockedUntil() != null && !user.isAccountLocked()) {
                user.setFailedLoginCount(0);
                user.setLockedUntil(null);
            }
            int newFailedCount = user.getFailedLoginCount() + 1;
            user.setFailedLoginCount(newFailedCount);
            if (newFailedCount >= maxFailedLogins) {
                user.setLockedUntil(Instant.now().plus(Duration.ofMinutes(lockoutDurationMinutes)));
                log.warn("User ID {} exceeded max failed logins ({}). Account locked for {} minutes",
                        user.getId(), newFailedCount, lockoutDurationMinutes);
            }
            userRepository.save(user);
            throw new BadCredentialsException("Invalid email or password");
        }

        // Reset failed login count and lockout on successful authentication
        if (user.getFailedLoginCount() > 0 || user.getLockedUntil() != null) {
            user.setFailedLoginCount(0);
            user.setLockedUntil(null);
            userRepository.save(user);
        }

        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = jwtService.generateRefreshTokenString();

        RefreshToken refreshToken = RefreshToken.builder()
                .userId(user.getId())
                .tokenHash(jwtService.hashToken(rawRefreshToken))
                .expiresAt(Instant.now().plus(Duration.ofDays(jwtService.getRefreshTokenExpirationDays())))
                .build();
        refreshTokenRepository.save(refreshToken);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(rawRefreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtService.getAccessTokenExpirationSeconds())
                .user(userService.mapToUserResponse(user))
                .build();
    }

    @Transactional(noRollbackFor = {InvalidTokenException.class, AccountBlockedException.class})
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        String tokenHash = jwtService.hashToken(request.getRefreshToken());
        RefreshToken storedToken = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("Invalid refresh token"));

        if (storedToken.isRevoked()) {
            // Token reuse detected! Revoke the entire token family
            log.warn("Revoked refresh token reuse detected for user ID: {}. Invalidation family cascade triggered.",
                    storedToken.getUserId());
            List<RefreshToken> activeTokens = refreshTokenRepository.findByUserId(storedToken.getUserId());
            for (RefreshToken t : activeTokens) {
                t.setRevokedAt(Instant.now());
            }
            refreshTokenRepository.saveAllAndFlush(activeTokens);
            throw new InvalidTokenException("Revoked refresh token reused. All active sessions have been terminated for security.");
        }

        if (storedToken.isExpired()) {
            throw new InvalidTokenException("Refresh token has expired");
        }

        User user = userRepository.findById(storedToken.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (user.isBlocked()) {
            // Revoke the submitted token so it cannot be reused after block
            storedToken.setRevokedAt(Instant.now());
            refreshTokenRepository.saveAndFlush(storedToken);
            throw new AccountBlockedException("Account has been blocked by an administrator");
        }

        // Token rotation: revoke current, issue new
        String newRawRefreshToken = jwtService.generateRefreshTokenString();
        RefreshToken newRefreshToken = RefreshToken.builder()
                .userId(user.getId())
                .tokenHash(jwtService.hashToken(newRawRefreshToken))
                .expiresAt(Instant.now().plus(Duration.ofDays(jwtService.getRefreshTokenExpirationDays())))
                .build();
        RefreshToken savedNewToken = refreshTokenRepository.save(newRefreshToken);

        storedToken.setRevokedAt(Instant.now());
        storedToken.setReplacedBy(savedNewToken.getId());
        refreshTokenRepository.save(storedToken);

        String newAccessToken = jwtService.generateAccessToken(user);

        return AuthResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRawRefreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtService.getAccessTokenExpirationSeconds())
                .user(userService.mapToUserResponse(user))
                .build();
    }

    @Transactional
    public void logout(RefreshTokenRequest request) {
        String tokenHash = jwtService.hashToken(request.getRefreshToken());
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(Instant.now());
                refreshTokenRepository.save(token);
            }
        });
    }
}
