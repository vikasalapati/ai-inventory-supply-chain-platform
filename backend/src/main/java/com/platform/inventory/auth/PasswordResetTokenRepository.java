package com.platform.inventory.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {

    @Query("""
            SELECT prt FROM PasswordResetToken prt
            JOIN FETCH prt.user u
            LEFT JOIN FETCH u.roles
            WHERE prt.tokenHash = :hash
            """)
    Optional<PasswordResetToken> findByTokenHashWithUser(@Param("hash") String hash);

    @Modifying
    @Query("UPDATE PasswordResetToken prt SET prt.usedAt = :now WHERE prt.user.id = :userId AND prt.usedAt IS NULL")
    int invalidateAllActiveForUser(@Param("userId") UUID userId, @Param("now") Instant now);
}
