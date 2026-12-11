package com.blog.auth.application;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.AuthException;
import com.blog.auth.domain.RefreshToken;
import com.blog.auth.domain.RefreshTokenHash;
import com.blog.auth.infrastructure.JwtProperties;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.auth.infrastructure.RefreshTokenGenerator;
import com.blog.auth.infrastructure.RefreshTokenHasher;
import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberStatus;
import com.blog.member.infrastructure.MemberRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenGenerator refreshTokenGenerator;
    private final RefreshTokenHasher refreshTokenHasher;
    private final Clock clock;

    @Transactional
    public LoginResult login(String rawEmail, String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new AuthException(AuthErrorCode.INVALID_CREDENTIALS);
        }
        Email email = parseEmailOrReject(rawEmail);
        Member member =
                memberRepository
                        .findByEmailAndStatus(email, MemberStatus.ACTIVE)
                        .orElseThrow(() -> new AuthException(AuthErrorCode.INVALID_CREDENTIALS));
        if (!passwordEncoder.matches(rawPassword, member.getPasswordHash().value())) {
            throw new AuthException(AuthErrorCode.INVALID_CREDENTIALS);
        }
        String rawRefreshToken = refreshTokenGenerator.generate();
        RefreshTokenHash refreshTokenHash = refreshTokenHasher.hash(rawRefreshToken);
        Instant now = clock.instant();
        long refreshExpirationSeconds = jwtProperties.refreshTokenExpirationSeconds();
        refreshTokenRepository.save(
                RefreshToken.issue(
                        member.getId(),
                        refreshTokenHash,
                        now,
                        now.plusSeconds(refreshExpirationSeconds)));
        String accessToken = jwtTokenProvider.createAccessToken(member.getId());
        return LoginResult.bearer(
                accessToken,
                jwtTokenProvider.getAccessTokenExpirationSeconds(),
                rawRefreshToken,
                refreshExpirationSeconds);
    }

    @Transactional(noRollbackFor = AuthException.class)
    public LoginResult refresh(String rawRefreshToken) {
        RefreshTokenHash tokenHash = refreshTokenHasher.hash(rawRefreshToken);
        RefreshToken existing =
                refreshTokenRepository
                        .findByTokenHash(tokenHash)
                        .orElseThrow(() -> new AuthException(AuthErrorCode.INVALID_REFRESH_TOKEN));
        if (existing.isRevoked()) {
            refreshTokenRepository.revokeAllByTokenFamily(existing.getTokenFamily());
            throw new AuthException(AuthErrorCode.REUSED_REFRESH_TOKEN);
        }
        Instant now = clock.instant();
        if (existing.isExpired(now)) {
            throw new AuthException(AuthErrorCode.EXPIRED_REFRESH_TOKEN);
        }
        if (!memberRepository.existsByIdAndStatus(existing.getMemberId(), MemberStatus.ACTIVE)) {
            refreshTokenRepository.revokeAllByTokenFamily(existing.getTokenFamily());
            throw new AuthException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }
        String newRawRefreshToken = refreshTokenGenerator.generate();
        RefreshTokenHash newTokenHash = refreshTokenHasher.hash(newRawRefreshToken);
        long refreshExpirationSeconds = jwtProperties.refreshTokenExpirationSeconds();
        RefreshToken rotated =
                existing.rotate(newTokenHash, now, now.plusSeconds(refreshExpirationSeconds));
        refreshTokenRepository.save(rotated);
        String accessToken = jwtTokenProvider.createAccessToken(existing.getMemberId());
        return LoginResult.bearer(
                accessToken,
                jwtTokenProvider.getAccessTokenExpirationSeconds(),
                newRawRefreshToken,
                refreshExpirationSeconds);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        RefreshTokenHash tokenHash = refreshTokenHasher.hash(rawRefreshToken);
        RefreshToken existing =
                refreshTokenRepository
                        .findByTokenHash(tokenHash)
                        .orElseThrow(() -> new AuthException(AuthErrorCode.INVALID_REFRESH_TOKEN));
        refreshTokenRepository.revokeAllByTokenFamily(existing.getTokenFamily());
    }

    private static Email parseEmailOrReject(String rawEmail) {
        try {
            return new Email(rawEmail);
        } catch (MemberDomainException exception) {
            throw new AuthException(AuthErrorCode.INVALID_CREDENTIALS, exception);
        }
    }
}
