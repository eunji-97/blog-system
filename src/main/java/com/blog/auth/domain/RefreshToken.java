package com.blog.auth.domain;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Entity
@Table(
        name = "refresh_tokens",
        uniqueConstraints = {
            @UniqueConstraint(name = "uk_refresh_tokens_token_hash", columnNames = "token_hash")
        },
        indexes = {
            @Index(name = "idx_refresh_tokens_token_family", columnList = "token_family"),
            @Index(name = "idx_refresh_tokens_member_id", columnList = "member_id")
        })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@ToString(of = {"id", "memberId", "tokenFamily", "issuedAt", "expiresAt", "revoked"})
public class RefreshToken {

    private static final int TOKEN_FAMILY_MAX_LENGTH = 36;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Embedded
    @AttributeOverride(
            name = "value",
            column =
                    @Column(
                            name = "token_hash",
                            nullable = false,
                            length = RefreshTokenHash.LENGTH))
    private RefreshTokenHash tokenHash;

    @Column(name = "token_family", nullable = false, length = TOKEN_FAMILY_MAX_LENGTH)
    private String tokenFamily;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked", nullable = false)
    private boolean revoked;

    private RefreshToken(
            Long memberId,
            RefreshTokenHash tokenHash,
            String tokenFamily,
            Instant issuedAt,
            Instant expiresAt) {
        this.memberId = memberId;
        this.tokenHash = tokenHash;
        this.tokenFamily = tokenFamily;
        this.issuedAt = issuedAt;
        this.expiresAt = expiresAt;
        this.revoked = false;
    }

    public static RefreshToken issue(
            Long memberId, RefreshTokenHash tokenHash, Instant issuedAt, Instant expiresAt) {
        validate(memberId, tokenHash, issuedAt, expiresAt);
        return new RefreshToken(
                memberId, tokenHash, UUID.randomUUID().toString(), issuedAt, expiresAt);
    }

    public RefreshToken rotate(
            RefreshTokenHash newTokenHash, Instant newIssuedAt, Instant newExpiresAt) {
        if (revoked) {
            throw new AuthException(AuthErrorCode.REUSED_REFRESH_TOKEN);
        }
        validate(memberId, newTokenHash, newIssuedAt, newExpiresAt);
        this.revoked = true;
        return new RefreshToken(memberId, newTokenHash, tokenFamily, newIssuedAt, newExpiresAt);
    }

    private static void validate(
            Long memberId, RefreshTokenHash tokenHash, Instant issuedAt, Instant expiresAt) {
        if (memberId == null) {
            throw new IllegalArgumentException("회원 식별자는 비어 있을 수 없습니다.");
        }
        if (tokenHash == null) {
            throw new AuthException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }
        if (issuedAt == null || expiresAt == null || !expiresAt.isAfter(issuedAt)) {
            throw new IllegalArgumentException("만료 시각은 발급 시각 이후여야 합니다.");
        }
    }

    public void revoke() {
        this.revoked = true;
    }

    public boolean isExpired(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("현재 시각은 비어 있을 수 없습니다.");
        }
        return !expiresAt.isAfter(now);
    }
}
