package com.capsule.config;

import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${admin.email:admin@capsule.lk}")
    private String adminEmail;

    @Value("${admin.password:Admin@Capsule2026}")
    private String adminPassword;

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            log.warn("ADMIN_EMAIL or ADMIN_PASSWORD not configured. Skipping admin user seeding.");
            return;
        }

        String normalizedEmail = adminEmail.trim().toLowerCase();
        if (!userRepository.existsByEmail(normalizedEmail)) {
            User admin = User.builder()
                    .email(normalizedEmail)
                    .passwordHash(passwordEncoder.encode(adminPassword))
                    .fullName("CAPSULE Administrator")
                    .role(UserRole.ADMIN)
                    .verificationStatus(VerificationStatus.APPROVED)
                    .isBlocked(false)
                    .build();

            userRepository.save(admin);
            log.info("System Administrator account seeded successfully for email: {}", normalizedEmail);
        } else {
            log.debug("System Administrator account already exists for email: {}", normalizedEmail);
        }
    }
}
