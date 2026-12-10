package com.blog.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.AuthException;
import com.blog.auth.domain.RefreshTokenHash;
import com.blog.common.exception.ErrorCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class RefreshTokenHasherTest {

    private final RefreshTokenHasher hasher = new RefreshTokenHasher();

    @Test
    void hashesRawTokenDeterministicallyWithSha256LowercaseHex() {
        RefreshTokenHash first = hasher.hash("abc");
        RefreshTokenHash second = hasher.hash("abc");
        RefreshTokenHash different = hasher.hash("abcd");

        assertThat(first.value())
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(first).isEqualTo(second);
        assertThat(first).isNotEqualTo(different);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rejectsNullOrBlankRawToken(String invalidRawToken) {
        assertThatThrownBy(() -> hasher.hash(invalidRawToken))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                });
    }
}
