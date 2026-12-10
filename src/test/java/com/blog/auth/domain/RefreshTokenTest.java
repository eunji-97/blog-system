package com.blog.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RefreshTokenTest {

    private static final RefreshTokenHash HASH_ONE =
            new RefreshTokenHash(
                    "1111111111111111111111111111111111111111111111111111111111111111");
    private static final RefreshTokenHash HASH_TWO =
            new RefreshTokenHash(
                    "2222222222222222222222222222222222222222222222222222222222222222");
    private static final Instant ISSUED_AT = Instant.parse("2026-12-10T00:00:00Z");
    private static final Instant EXPIRES_AT = ISSUED_AT.plusSeconds(1_209_600L);

    @Test
    void issuesTokenWithNewUuidFamilyAndExcludesHashFromToString() {
        RefreshToken token = RefreshToken.issue(10L, HASH_ONE, ISSUED_AT, EXPIRES_AT);

        assertThat(token.getId()).isNull();
        assertThat(token.getMemberId()).isEqualTo(10L);
        assertThat(token.getTokenHash()).isEqualTo(HASH_ONE);
        assertThat(UUID.fromString(token.getTokenFamily())).isNotNull();
        assertThat(token.getIssuedAt()).isEqualTo(ISSUED_AT);
        assertThat(token.getExpiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(token.isRevoked()).isFalse();
        assertThat(token.toString())
                .contains("memberId=10")
                .contains(token.getTokenFamily())
                .doesNotContain(HASH_ONE.value())
                .doesNotContain("tokenHash");
    }

    @Test
    void rotatesTokenByRevokingPreviousAndPreservingFamily() {
        RefreshToken original = RefreshToken.issue(10L, HASH_ONE, ISSUED_AT, EXPIRES_AT);
        Instant rotatedAt = ISSUED_AT.plusSeconds(60);
        Instant rotatedExpiresAt = rotatedAt.plusSeconds(1_209_600L);

        RefreshToken rotated = original.rotate(HASH_TWO, rotatedAt, rotatedExpiresAt);

        assertThat(original.isRevoked()).isTrue();
        assertThat(rotated.isRevoked()).isFalse();
        assertThat(rotated.getMemberId()).isEqualTo(10L);
        assertThat(rotated.getTokenFamily()).isEqualTo(original.getTokenFamily());
        assertThat(rotated.getTokenHash()).isEqualTo(HASH_TWO);
        assertThat(rotated.getIssuedAt()).isEqualTo(rotatedAt);
        assertThat(rotated.getExpiresAt()).isEqualTo(rotatedExpiresAt);
    }

    @Test
    void rejectsRotationWhenTokenIsAlreadyRevoked() {
        RefreshToken token = RefreshToken.issue(10L, HASH_ONE, ISSUED_AT, EXPIRES_AT);
        token.revoke();

        assertThatThrownBy(() ->
                        token.rotate(
                                HASH_TWO, ISSUED_AT.plusSeconds(60), EXPIRES_AT.plusSeconds(60)))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.REUSED_REFRESH_TOKEN);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                });
    }

    @Test
    void rejectsRotationWithInvalidArgumentsWithoutRevokingOriginalToken() {
        RefreshToken token = RefreshToken.issue(10L, HASH_ONE, ISSUED_AT, EXPIRES_AT);

        assertThatThrownBy(() ->
                        token.rotate(null, ISSUED_AT.plusSeconds(60), EXPIRES_AT.plusSeconds(60)))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
                });
        assertThat(token.isRevoked()).isFalse();
    }

    @Test
    void evaluatesExpirationBoundariesAccurately() {
        RefreshToken token = RefreshToken.issue(10L, HASH_ONE, ISSUED_AT, EXPIRES_AT);

        assertThat(token.isExpired(EXPIRES_AT.minusSeconds(1))).isFalse();
        assertThat(token.isExpired(EXPIRES_AT)).isTrue();
        assertThat(token.isExpired(EXPIRES_AT.plusSeconds(1))).isTrue();
        assertThatThrownBy(() -> token.isExpired(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidIssueArguments() {
        assertThatThrownBy(() -> RefreshToken.issue(null, HASH_ONE, ISSUED_AT, EXPIRES_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RefreshToken.issue(10L, null, ISSUED_AT, EXPIRES_AT))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
                });
        assertThatThrownBy(() -> RefreshToken.issue(10L, HASH_ONE, null, EXPIRES_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RefreshToken.issue(10L, HASH_ONE, ISSUED_AT, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RefreshToken.issue(10L, HASH_ONE, ISSUED_AT, ISSUED_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        RefreshToken.issue(10L, HASH_ONE, ISSUED_AT, ISSUED_AT.minusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
