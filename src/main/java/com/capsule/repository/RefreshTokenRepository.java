package com.capsule.repository;

import com.capsule.domain.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    List<RefreshToken> findByUserId(UUID userId);

    void deleteByUserId(UUID userId);

    @org.springframework.data.jpa.repository.Query("""
        SELECT r FROM RefreshToken r
        WHERE r.expiresAt < :cutoff
        ORDER BY r.expiresAt ASC
    """)
    org.springframework.data.domain.Page<RefreshToken> findExpiredTokens(
            @org.springframework.data.repository.query.Param("cutoff") java.time.Instant cutoff,
            org.springframework.data.domain.Pageable pageable
    );

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("UPDATE RefreshToken r SET r.replacedBy = null WHERE r.id IN :ids OR r.replacedBy IN :ids")
    int nullifyReplacedByForIds(@org.springframework.data.repository.query.Param("ids") java.util.Collection<UUID> ids);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("DELETE FROM RefreshToken r WHERE r.id IN :ids")
    int deleteByIds(@org.springframework.data.repository.query.Param("ids") java.util.Collection<UUID> ids);
}
