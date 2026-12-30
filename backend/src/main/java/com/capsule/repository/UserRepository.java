package com.capsule.repository;

import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByNicNumber(String nicNumber);

    boolean existsByPublicAlias(String publicAlias);

    Page<User> findByVerificationStatus(VerificationStatus status, Pageable pageable);

    Page<User> findByVerificationStatusAndRole(VerificationStatus status, UserRole role, Pageable pageable);

    Page<User> findByRole(UserRole role, Pageable pageable);
}
