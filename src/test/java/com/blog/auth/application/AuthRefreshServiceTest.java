package com.blog.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.AuthException;
import com.blog.auth.domain.RefreshToken;
import com.blog.auth.domain.RefreshTokenHash;
import com.blog.auth.infrastructure.JwtProperties;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.auth.infrastructure.RefreshTokenGenerator;
import com.blog.auth.infrastructure.RefreshTokenHasher;
import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.common.exception.ErrorCategory;
import com.blog.member.domain.MemberStatus;
import com.blog.member.infrastructure.MemberRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthRefreshServiceTest {

    private static final String TEST_SECRET =
            "blog-system-auth-service-unit-test-secret-key-at-least-32-bytes";
    private static final long ACCESS_EXPIRATION_SECONDS = 1800L;
    private static final long REFRESH_EXPIRATION_SECONDS = 1_209_600L;
    private static final Instant FIXED_NOW = Instant.parse("2026-12-10T12:00:00Z");

    @Mock private MemberRepository memberRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RefreshTokenRepository refreshTokenRepository;

    private JwtTokenProvider jwtTokenProvider;
    private RefreshTokenHasher refreshTokenHasher;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        JwtProperties jwtProperties =
                new JwtProperties(
                        TEST_SECRET, ACCESS_EXPIRATION_SECONDS, REFRESH_EXPIRATION_SECONDS);
        jwtTokenProvider = new JwtTokenProvider(jwtProperties);
        refreshTokenHasher = new RefreshTokenHasher();
        authService =
                new AuthService(
                        memberRepository,
                        passwordEncoder,
                        jwtTokenProvider,
                        jwtProperties,
                        refreshTokenRepository,
                        new RefreshTokenGenerator(),
                        refreshTokenHasher,
                        Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void rotatesRefreshTokenAndIssuesNewAccessTokenWithinSameFamily() {
        String rawRefreshToken = "active-refresh-token-1";
        RefreshTokenHash existingHash = refreshTokenHasher.hash(rawRefreshToken);
        RefreshToken existing =
                RefreshToken.issue(
                        42L, existingHash, FIXED_NOW.minusSeconds(60), FIXED_NOW.plusSeconds(3600));
        given(refreshTokenRepository.findByTokenHash(existingHash))
                .willReturn(Optional.of(existing));
        given(memberRepository.existsByIdAndStatus(42L, MemberStatus.ACTIVE)).willReturn(true);

        LoginResult result = authService.refresh(rawRefreshToken);

        assertThat(existing.isRevoked()).isTrue();
        assertThat(result.tokenType()).isEqualTo(LoginResult.BEARER_TOKEN_TYPE);
        assertThat(result.expiresInSeconds()).isEqualTo(ACCESS_EXPIRATION_SECONDS);
        assertThat(result.refreshTokenExpiresInSeconds()).isEqualTo(REFRESH_EXPIRATION_SECONDS);
        assertThat(result.refreshToken()).isNotBlank().isNotEqualTo(rawRefreshToken);
        assertThat(jwtTokenProvider.extractMemberId(result.accessToken())).isEqualTo(42L);

        ArgumentCaptor<RefreshToken> rotatedCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(rotatedCaptor.capture());
        RefreshToken rotated = rotatedCaptor.getValue();
        assertThat(rotated.getMemberId()).isEqualTo(42L);
        assertThat(rotated.getTokenFamily()).isEqualTo(existing.getTokenFamily());
        assertThat(rotated.getTokenHash())
                .isEqualTo(refreshTokenHasher.hash(result.refreshToken()));
        assertThat(rotated.getIssuedAt()).isEqualTo(FIXED_NOW);
        assertThat(rotated.getExpiresAt())
                .isEqualTo(FIXED_NOW.plusSeconds(REFRESH_EXPIRATION_SECONDS));
        assertThat(rotated.isRevoked()).isFalse();
    }

    @Test
    void revokesEntireFamilyAndRejectsWhenRevokedRefreshTokenIsReused() {
        String rawRefreshToken = "reused-refresh-token";
        RefreshTokenHash existingHash = refreshTokenHasher.hash(rawRefreshToken);
        RefreshToken revokedToken =
                RefreshToken.issue(
                        42L, existingHash, FIXED_NOW.minusSeconds(60), FIXED_NOW.plusSeconds(3600));
        revokedToken.revoke();
        given(refreshTokenRepository.findByTokenHash(existingHash))
                .willReturn(Optional.of(revokedToken));

        assertThatThrownBy(() -> authService.refresh(rawRefreshToken))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.REUSED_REFRESH_TOKEN);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                });

        verify(refreshTokenRepository).revokeAllByTokenFamily(revokedToken.getTokenFamily());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rejectsRefreshWhenTokenIsExpired() {
        String rawRefreshToken = "expired-refresh-token";
        RefreshTokenHash existingHash = refreshTokenHasher.hash(rawRefreshToken);
        RefreshToken expiredToken =
                RefreshToken.issue(42L, existingHash, FIXED_NOW.minusSeconds(120), FIXED_NOW);
        given(refreshTokenRepository.findByTokenHash(existingHash))
                .willReturn(Optional.of(expiredToken));

        assertThatThrownBy(() -> authService.refresh(rawRefreshToken))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.EXPIRED_REFRESH_TOKEN);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                });

        verify(refreshTokenRepository, never()).revokeAllByTokenFamily(any());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rejectsRefreshWhenTokenDoesNotExist() {
        String unknownToken = "unknown-refresh-token";
        RefreshTokenHash unknownHash = refreshTokenHasher.hash(unknownToken);
        given(refreshTokenRepository.findByTokenHash(unknownHash)).willReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh(unknownToken))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                });

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void revokesFamilyAndRejectsRefreshWhenMemberNoLongerExists() {
        String rawRefreshToken = "orphan-refresh-token";
        RefreshTokenHash existingHash = refreshTokenHasher.hash(rawRefreshToken);
        RefreshToken existing =
                RefreshToken.issue(
                        999L,
                        existingHash,
                        FIXED_NOW.minusSeconds(60),
                        FIXED_NOW.plusSeconds(3600));
        given(refreshTokenRepository.findByTokenHash(existingHash))
                .willReturn(Optional.of(existing));
        given(memberRepository.existsByIdAndStatus(999L, MemberStatus.ACTIVE)).willReturn(false);

        assertThatThrownBy(() -> authService.refresh(rawRefreshToken))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                });

        verify(refreshTokenRepository).revokeAllByTokenFamily(existing.getTokenFamily());
        verify(refreshTokenRepository, never()).save(any());
    }
}
