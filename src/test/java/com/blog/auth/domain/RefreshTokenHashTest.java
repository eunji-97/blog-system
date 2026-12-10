package com.blog.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class RefreshTokenHashTest {

    private static final String VALID_SHA256_HEX =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    void createsHashForValid64CharLowercaseHexAndMasksToString() {
        RefreshTokenHash hash = new RefreshTokenHash(VALID_SHA256_HEX);

        assertThat(hash.value()).isEqualTo(VALID_SHA256_HEX);
        assertThat(hash.toString())
                .isEqualTo("RefreshTokenHash[****]")
                .doesNotContain(VALID_SHA256_HEX);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "   ",
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcde", // 63 chars
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef0", // 65 chars
                "0123456789ABCDEF0123456789abcdef0123456789abcdef0123456789abcdef", // uppercase
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdeg" // non-hex
            })
    void rejectsInvalidSha256HexHash(String invalidHash) {
        assertThatThrownBy(() -> new RefreshTokenHash(invalidHash))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                });
    }
}
