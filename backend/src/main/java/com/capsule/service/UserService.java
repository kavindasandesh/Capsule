package com.capsule.service;

import com.capsule.domain.FilePurpose;
import com.capsule.domain.StoredFile;
import com.capsule.domain.User;
import com.capsule.domain.VerificationStatus;
import com.capsule.dto.UpdateProfileRequest;
import com.capsule.dto.UserResponse;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.ForbiddenException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.StoredFileRepository;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final StoredFileRepository storedFileRepository;

    @Value("${capsule.verification.max-resubmissions:3}")
    private int maxResubmissions;

    @Transactional(readOnly = true)
    public UserResponse getUserProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        return mapToUserResponse(user);
    }

    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        if (request.getPhone() != null) {
            user.setPhone(request.getPhone().trim());
        }
        if (request.getDistrict() != null) {
            user.setDistrict(request.getDistrict().trim());
        }
        if (request.getLatitude() != null) {
            user.setLatitude(request.getLatitude());
        }
        if (request.getLongitude() != null) {
            user.setLongitude(request.getLongitude());
        }

        User updatedUser = userRepository.save(user);
        log.info("Updated profile for user ID: {}", userId);
        return mapToUserResponse(updatedUser);
    }

    @Transactional
    public UserResponse resubmitVerification(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        if (user.isBlocked()) {
            throw new ForbiddenException("Blocked users cannot resubmit for verification");
        }

        if (user.getVerificationStatus() != VerificationStatus.REJECTED) {
            throw new BadRequestException("Only REJECTED users can resubmit for verification (current status: " +
                    user.getVerificationStatus() + ")");
        }

        if (user.getResubmissionCount() >= maxResubmissions) {
            throw new BadRequestException("Maximum resubmission limit reached (" + maxResubmissions + ")");
        }

        // Must have at least one NIC file uploaded after the rejection time (verified_at)
        Instant rejectionTime = user.getVerifiedAt();
        List<StoredFile> nicFiles = storedFileRepository.findByOwnerIdAndPurpose(userId, FilePurpose.NIC);
        boolean hasNewNic = nicFiles.stream()
                .anyMatch(f -> rejectionTime == null || f.getCreatedAt().isAfter(rejectionTime));

        if (!hasNewNic) {
            throw new BadRequestException("At least one new NIC file must be uploaded after the rejection time");
        }

        user.setResubmissionCount(user.getResubmissionCount() + 1);
        user.setVerificationStatus(VerificationStatus.PENDING);
        user.setRejectionReason(null);
        user.setVerifiedBy(null);
        user.setVerifiedAt(null);

        User saved = userRepository.save(user);
        log.info("User {} resubmitted for verification (attempt {}/{})", userId, saved.getResubmissionCount(), maxResubmissions);
        return mapToUserResponse(saved);
    }

    public UserResponse mapToUserResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .phone(user.getPhone())
                .role(user.getRole())
                .donorType(user.getDonorType())
                .district(user.getDistrict())
                .latitude(user.getLatitude())
                .longitude(user.getLongitude())
                .verificationStatus(user.getVerificationStatus())
                .rejectionReason(user.getRejectionReason())
                .pharmacyName(user.getPharmacyName())
                .publicAlias(user.getPublicAlias())
                .createdAt(user.getCreatedAt())
                .resubmissionCount(user.getResubmissionCount())
                .build();
    }
}
