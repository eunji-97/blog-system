package com.blog.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JwtPropertiesTest {

    private static final String VALID_32_BYTE_SECRET = "12345678901234567890123456789012";

    @Test
    void createsJwtPropertiesAtMinimumBoundaries() {
        JwtProperties properties = new JwtProperties(VALID_32_BYTE_SECRET, 1L, 1L);

        assertThat(properties.secret()).isEqualTo(VALID_32_BYTE_SECRET);
        assertThat(properties.accessTokenExpirationSeconds()).isEqualTo(1L);
        assertThat(properties.refreshTokenExpirationSeconds()).isEqualTo(1L);
    }

    @Test
    void masksSecretInToString() {
        JwtProperties properties = new JwtProperties(VALID_32_BYTE_SECRET, 1800L, 1_209_600L);

        assertThat(properties.toString())
                .isEqualTo(
                        "JwtProperties[secret=****, accessTokenExpirationSeconds=1800,"
                                + " refreshTokenExpirationSeconds=1209600]")
                .doesNotContain(VALID_32_BYTE_SECRET);
    }

    @Test
    void rejectsNullSecret() {
        assertThatThrownBy(() -> new JwtProperties(null, 1800L, 1_209_600L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsSecretShorterThan32Bytes() {
        String shortSecret = "1234567890123456789012345678901";

        assertThatThrownBy(() -> new JwtProperties(shortSecret, 1800L, 1_209_600L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -1800L})
    void rejectsNonPositiveAccessTokenExpirationSeconds(long invalidExpiration) {
        assertThatThrownBy(() ->
                        new JwtProperties(VALID_32_BYTE_SECRET, invalidExpiration, 1_209_600L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -1_209_600L})
    void rejectsNonPositiveRefreshTokenExpirationSeconds(long invalidExpiration) {
        assertThatThrownBy(() -> new JwtProperties(VALID_32_BYTE_SECRET, 1800L, invalidExpiration))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
