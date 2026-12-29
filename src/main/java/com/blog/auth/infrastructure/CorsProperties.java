package com.blog.auth.infrastructure;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.cors")
public record CorsProperties(
        List<String> allowedOrigins, boolean allowCredentials, long maxAgeSeconds) {

    public static final String WILDCARD_ORIGIN = "*";

    public CorsProperties {
        if (allowedOrigins == null) {
            allowedOrigins = List.of();
        } else {
            for (String origin : allowedOrigins) {
                if (origin == null || origin.isBlank()) {
                    throw new IllegalArgumentException("CORS 허용 Origin은 비어 있을 수 없습니다.");
                }
            }
            allowedOrigins = List.copyOf(allowedOrigins);
        }
        if (allowCredentials && allowedOrigins.contains(WILDCARD_ORIGIN)) {
            throw new IllegalArgumentException(
                    "allowCredentials가 true일 때는 와일드카드 Origin(*)을 허용할 수 없습니다.");
        }
        if (maxAgeSeconds <= 0) {
            throw new IllegalArgumentException("CORS Preflight 캐시 시간은 1초 이상이어야 합니다.");
        }
    }
}
