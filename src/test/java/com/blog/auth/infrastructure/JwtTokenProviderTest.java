package com.blog.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.AuthException;
import com.blog.common.exception.ErrorCategory;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JwtTokenProviderTest {

    private static final String SECRET = "test-only-jwt-signing-secret-key-32bytes!";
    private static final String OTHER_SECRET = "other-jwt-signing-secret-key-32bytes-!!";
    private static final long EXPIRATION_SECONDS = 1800L;
    private static final long REFRESH_EXPIRATION_SECONDS = 1_209_600L;

    @Test
    void createsAndExtractsMemberIdFromValidAccessToken() {
        JwtProperties properties =
                new JwtProperties(SECRET, EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS);
        JwtTokenProvider provider = new JwtTokenProvider(properties);

        String token = provider.createAccessToken(42L);

        assertThat(token).isNotBlank();
        assertThat(provider.extractMemberId(token)).isEqualTo(42L);
        assertThat(provider.getAccessTokenExpirationSeconds()).isEqualTo(EXPIRATION_SECONDS);
    }

    @Test
    void rejectsNullMemberIdWhenCreatingAccessToken() {
        JwtTokenProvider provider =
                new JwtTokenProvider(
                        new JwtProperties(SECRET, EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS));

        assertThatThrownBy(() -> provider.createAccessToken(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsTokenBeforeExpirationAndRejectsAfterExpiration() {
        JwtProperties properties =
                new JwtProperties(SECRET, EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS);
        Instant issuedAt = Instant.parse("2026-12-09T00:00:00Z");
        JwtTokenProvider issuer =
                JwtTokenProvider.withClock(properties, Clock.fixed(issuedAt, ZoneOffset.UTC));
        String token = issuer.createAccessToken(7L);

        JwtTokenProvider justBeforeExpiry =
                JwtTokenProvider.withClock(
                        properties,
                        Clock.fixed(issuedAt.plusSeconds(EXPIRATION_SECONDS - 1), ZoneOffset.UTC));
        assertThat(justBeforeExpiry.extractMemberId(token)).isEqualTo(7L);

        JwtTokenProvider afterExpiry =
                JwtTokenProvider.withClock(
                        properties,
                        Clock.fixed(issuedAt.plusSeconds(EXPIRATION_SECONDS + 1), ZoneOffset.UTC));
        assertThatThrownBy(() -> afterExpiry.extractMemberId(token))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode()).isEqualTo(AuthErrorCode.EXPIRED_TOKEN);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                    assertThat(authException.getMessage()).isNotBlank();
                });
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() {
        JwtTokenProvider otherProvider =
                new JwtTokenProvider(
                        new JwtProperties(
                                OTHER_SECRET, EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS));
        JwtTokenProvider verifier =
                new JwtTokenProvider(
                        new JwtProperties(SECRET, EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS));
        String forgedToken = otherProvider.createAccessToken(1L);

        assertThatThrownBy(() -> verifier.extractMemberId(forgedToken))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode()).isEqualTo(AuthErrorCode.INVALID_TOKEN);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                    assertThat(authException.getMessage()).isNotBlank();
                });
    }

    @Test
    void rejectsTamperedToken() {
        JwtTokenProvider provider =
                new JwtTokenProvider(
                        new JwtProperties(SECRET, EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS));
        String token = provider.createAccessToken(1L);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> provider.extractMemberId(tampered))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode()).isEqualTo(AuthErrorCode.INVALID_TOKEN);
                });
    }

    @Test
    void rejectsNullAccessToken() {
        JwtTokenProvider provider =
                new JwtTokenProvider(
                        new JwtProperties(SECRET, EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS));

        assertThatThrownBy(() -> provider.extractMemberId(null))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode()).isEqualTo(AuthErrorCode.INVALID_TOKEN);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "not-a-jwt", "a.b.c"})
    void rejectsBlankOrMalformedAccessToken(String invalidToken) {
        JwtTokenProvider provider =
                new JwtTokenProvider(
                        new JwtProperties(SECRET, EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS));

        assertThatThrownBy(() -> provider.extractMemberId(invalidToken))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode()).isEqualTo(AuthErrorCode.INVALID_TOKEN);
                });
    }

    @Test
    void rejectsSignedTokenWithNonNumericSubject() {
        JwtTokenProvider provider =
                new JwtTokenProvider(
                        new JwtProperties(SECRET, EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS));
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        String nonNumericSubjectToken =
                Jwts.builder()
                        .subject("not-a-number")
                        .issuedAt(Date.from(now))
                        .expiration(Date.from(now.plusSeconds(EXPIRATION_SECONDS)))
                        .signWith(key, Jwts.SIG.HS256)
                        .compact();

        assertThatThrownBy(() -> provider.extractMemberId(nonNumericSubjectToken))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode()).isEqualTo(AuthErrorCode.INVALID_TOKEN);
                });
    }
}
