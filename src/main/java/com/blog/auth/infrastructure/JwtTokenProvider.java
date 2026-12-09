package com.blog.auth.infrastructure;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.AuthException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public final class JwtTokenProvider {

    private final SecretKey secretKey;
    @Getter private final long accessTokenExpirationSeconds;
    private final Clock clock;

    @Autowired
    public JwtTokenProvider(JwtProperties properties) {
        this(properties, Clock.systemUTC());
    }

    private JwtTokenProvider(JwtProperties properties, Clock clock) {
        this.secretKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        this.accessTokenExpirationSeconds = properties.accessTokenExpirationSeconds();
        this.clock = clock;
    }

    static JwtTokenProvider withClock(JwtProperties properties, Clock clock) {
        return new JwtTokenProvider(properties, clock);
    }

    public String createAccessToken(Long memberId) {
        if (memberId == null) {
            throw new IllegalArgumentException("회원 식별자는 비어 있을 수 없습니다.");
        }
        Instant now = clock.instant();
        Instant expiration = now.plusSeconds(accessTokenExpirationSeconds);
        return Jwts.builder()
                .subject(String.valueOf(memberId))
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public Long extractMemberId(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new AuthException(AuthErrorCode.INVALID_TOKEN);
        }
        try {
            Claims claims =
                    Jwts.parser()
                            .verifyWith(secretKey)
                            .clock(() -> Date.from(clock.instant()))
                            .build()
                            .parseSignedClaims(accessToken)
                            .getPayload();
            return Long.valueOf(claims.getSubject());
        } catch (ExpiredJwtException exception) {
            throw new AuthException(AuthErrorCode.EXPIRED_TOKEN, exception);
        } catch (JwtException | NumberFormatException exception) {
            throw new AuthException(AuthErrorCode.INVALID_TOKEN, exception);
        }
    }
}
