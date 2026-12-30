package com.capsule.security;

import com.capsule.domain.VerificationStatus;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component("userSecurity")
@RequiredArgsConstructor
public class UserSecurity {

    private final UserRepository userRepository;

    /**
     * Checks if the user exists and has APPROVED verification status directly in the database.
     */
    public boolean isApproved(UUID userId) {
        if (userId == null) {
            return false;
        }
        return userRepository.findById(userId)
                .map(u -> u.getVerificationStatus() == VerificationStatus.APPROVED && !u.isBlocked())
                .orElse(false);
    }
}
