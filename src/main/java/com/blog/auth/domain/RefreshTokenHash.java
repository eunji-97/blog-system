package com.blog.auth.domain;

import jakarta.persistence.Embeddable;
import java.util.regex.Pattern;

@Embeddable
public record RefreshTokenHash(String value) {

    public static final int LENGTH = 64;
    private static final Pattern SHA256_HEX_PATTERN = Pattern.compile("^[0-9a-f]{64}$");

    public RefreshTokenHash {
        if (value == null || !SHA256_HEX_PATTERN.matcher(value).matches()) {
            throw new AuthException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }
    }

    @Override
    public String toString() {
        return "RefreshTokenHash[****]";
    }
}
