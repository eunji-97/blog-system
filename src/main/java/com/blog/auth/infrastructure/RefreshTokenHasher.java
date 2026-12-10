package com.blog.auth.infrastructure;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.AuthException;
import com.blog.auth.domain.RefreshTokenHash;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

@Component
public class RefreshTokenHasher {

    private static final String SHA_256 = "SHA-256";
    private static final HexFormat HEX_FORMAT = HexFormat.of();

    public RefreshTokenHash hash(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new AuthException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }
        byte[] digest = sha256(rawRefreshToken);
        return new RefreshTokenHash(HEX_FORMAT.formatHex(digest));
    }

    private static byte[] sha256(String input) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance(SHA_256);
            return messageDigest.digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 알고리즘을 사용할 수 없습니다.", exception);
        }
    }
}
