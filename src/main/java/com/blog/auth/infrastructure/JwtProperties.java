package com.blog.auth.infrastructure;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(
        String secret, long accessTokenExpirationSeconds, long refreshTokenExpirationSeconds) {

    public static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("JWT 서명 키는 UTF-8 기준 32바이트 이상이어야 합니다.");
        }
        if (accessTokenExpirationSeconds <= 0) {
            throw new IllegalArgumentException("액세스 토큰 만료 시간은 1초 이상이어야 합니다.");
        }
        if (refreshTokenExpirationSeconds <= 0) {
            throw new IllegalArgumentException("리프레시 토큰 만료 시간은 1초 이상이어야 합니다.");
        }
    }

    @Override
    public String toString() {
        return "JwtProperties[secret=****, accessTokenExpirationSeconds="
                + accessTokenExpirationSeconds
                + ", refreshTokenExpirationSeconds="
                + refreshTokenExpirationSeconds
                + "]";
    }
}
