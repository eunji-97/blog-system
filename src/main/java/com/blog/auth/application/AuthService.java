package com.blog.auth.application;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.AuthException;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.infrastructure.MemberRepository;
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

    @Transactional(readOnly = true)
    public LoginResult login(String rawEmail, String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new AuthException(AuthErrorCode.INVALID_CREDENTIALS);
        }
        Email email = parseEmailOrReject(rawEmail);
        Member member =
                memberRepository
                        .findByEmail(email)
                        .orElseThrow(() -> new AuthException(AuthErrorCode.INVALID_CREDENTIALS));
        if (!passwordEncoder.matches(rawPassword, member.getPasswordHash().value())) {
            throw new AuthException(AuthErrorCode.INVALID_CREDENTIALS);
        }
        String accessToken = jwtTokenProvider.createAccessToken(member.getId());
        return LoginResult.bearer(accessToken, jwtTokenProvider.getAccessTokenExpirationSeconds());
    }

    private static Email parseEmailOrReject(String rawEmail) {
        try {
            return new Email(rawEmail);
        } catch (MemberDomainException exception) {
            throw new AuthException(AuthErrorCode.INVALID_CREDENTIALS, exception);
        }
    }
}
