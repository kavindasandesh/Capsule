package com.capsule.service;

import com.capsule.exception.DuplicateResourceException;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class PublicAliasService {

    /**
     * Unambiguous base32-like alphabet: digits 2-9 and letters A-Z excluding 0, O, 1, I, L.
     */
    public static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    public static final int RANDOM_CHARS_COUNT = 6;
    private static final int MAX_RETRIES = 10;
    private final SecureRandom secureRandom = new SecureRandom();
    private final UserRepository userRepository;

    public String generateUniquePublicAlias() {
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                return generateInNewTransaction();
            } catch (Exception e) {
                log.warn("Public alias collision for candidate, retrying attempt {}/{}: {}", attempt, MAX_RETRIES, e.getMessage());
            }
        }
        throw new IllegalStateException("Failed to generate a unique public alias after " + MAX_RETRIES + " attempts");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String generateInNewTransaction() {
        String candidate = generateCandidate();
        if (!userRepository.existsByPublicAlias(candidate)) {
            return candidate;
        }
        throw new DuplicateResourceException("Public alias collision on candidate: " + candidate);
    }

    public String generateCandidate() {
        StringBuilder sb = new StringBuilder("PT-");
        for (int i = 0; i < RANDOM_CHARS_COUNT; i++) {
            int index = secureRandom.nextInt(ALPHABET.length());
            sb.append(ALPHABET.charAt(index));
        }
        return sb.toString();
    }
}
