package com.university.docassistant.repository;

import com.university.docassistant.entity.CalendarToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/** US-21: one subscription token per user, written with upserts so two requests at once never fail on the key. */
@Repository
public interface CalendarTokenRepository extends JpaRepository<CalendarToken, Long> {

    @Query("SELECT t.userId FROM CalendarToken t WHERE t.tokenHash = :hash")
    Optional<Long> findUserIdByTokenHash(@Param("hash") String hash);

    @Query("SELECT t.tokenEncrypted FROM CalendarToken t WHERE t.userId = :userId")
    Optional<String> findEncryptedByUserId(@Param("userId") Long userId);

    /** Stores the user's first token; a no-op (0) when they already have one. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO calendar_tokens (user_id, token_hash, token_encrypted, created_at)
            VALUES (:userId, :hash, :encrypted, :now)
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("hash") String hash,
                       @Param("encrypted") String encrypted, @Param("now") LocalDateTime now);

    /** Stores a new token for the user, replacing the old one (which stops working at once). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO calendar_tokens (user_id, token_hash, token_encrypted, created_at)
            VALUES (:userId, :hash, :encrypted, :now)
            ON CONFLICT (user_id) DO UPDATE SET token_hash = EXCLUDED.token_hash,
                token_encrypted = EXCLUDED.token_encrypted, created_at = EXCLUDED.created_at
            """, nativeQuery = true)
    int replace(@Param("userId") Long userId, @Param("hash") String hash,
                @Param("encrypted") String encrypted, @Param("now") LocalDateTime now);
}
