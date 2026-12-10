package com.blog.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class RefreshTokenGeneratorTest {

    private final RefreshTokenGenerator generator = new RefreshTokenGenerator();

    @Test
    void generatesDistinct32ByteUrlSafeBase64TokensWithoutPadding() {
        String first = generator.generate();
        String second = generator.generate();

        assertThat(first).matches("^[A-Za-z0-9_-]{43}$");
        assertThat(second).matches("^[A-Za-z0-9_-]{43}$");
        assertThat(first).isNotEqualTo(second);
        assertThat(Base64.getUrlDecoder().decode(first))
                .hasSize(RefreshTokenGenerator.TOKEN_BYTE_LENGTH);
        assertThat(Base64.getUrlDecoder().decode(second))
                .hasSize(RefreshTokenGenerator.TOKEN_BYTE_LENGTH);
    }
}
