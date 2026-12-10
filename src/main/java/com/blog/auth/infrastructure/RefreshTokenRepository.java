package com.blog.auth.infrastructure;

import com.blog.auth.domain.RefreshToken;
import com.blog.auth.domain.RefreshTokenHash;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(RefreshTokenHash tokenHash);

    List<RefreshToken> findAllByTokenFamily(String tokenFamily);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "update RefreshToken t set t.revoked = true"
                    + " where t.tokenFamily = :tokenFamily and t.revoked = false")
    int revokeAllByTokenFamily(@Param("tokenFamily") String tokenFamily);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "update RefreshToken t set t.revoked = true"
                    + " where t.memberId = :memberId and t.revoked = false")
    int revokeAllByMemberId(@Param("memberId") Long memberId);
}
