package com.blog.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CorsPropertiesTest {

    @Test
    void createsCorsPropertiesWithDefensiveCopy() {
        List<String> mutableOrigins = new ArrayList<>(List.of("http://localhost:8081"));
        CorsProperties properties = new CorsProperties(mutableOrigins, false, 1L);
        mutableOrigins.add("http://evil.example.com");

        assertThat(properties.allowedOrigins()).containsExactly("http://localhost:8081");
        assertThat(properties.allowCredentials()).isFalse();
        assertThat(properties.maxAgeSeconds()).isEqualTo(1L);
    }

    @Test
    void normalizesNullAllowedOriginsToEmptyList() {
        CorsProperties properties = new CorsProperties(null, false, 3600L);

        assertThat(properties.allowedOrigins()).isEmpty();
    }

    @Test
    void allowsWildcardOriginWhenAllowCredentialsIsFalse() {
        CorsProperties properties = new CorsProperties(List.of("*"), false, 3600L);

        assertThat(properties.allowedOrigins()).containsExactly("*");
    }

    @Test
    void allowsExplicitOriginWhenAllowCredentialsIsTrue() {
        CorsProperties properties =
                new CorsProperties(List.of("http://localhost:8081"), true, 3600L);

        assertThat(properties.allowedOrigins()).containsExactly("http://localhost:8081");
        assertThat(properties.allowCredentials()).isTrue();
    }

    @Test
    void rejectsNullOriginElement() {
        List<String> originsWithNull = new ArrayList<>();
        originsWithNull.add("http://localhost:8081");
        originsWithNull.add(null);

        assertThatThrownBy(() -> new CorsProperties(originsWithNull, false, 3600L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t"})
    void rejectsBlankOriginElement(String blankOrigin) {
        assertThatThrownBy(() -> new CorsProperties(List.of(blankOrigin), false, 3600L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsWildcardOriginWhenAllowCredentialsIsTrue() {
        assertThatThrownBy(() -> new CorsProperties(List.of("*"), true, 3600L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -3600L})
    void rejectsNonPositiveMaxAgeSeconds(long invalidMaxAge) {
        assertThatThrownBy(() ->
                        new CorsProperties(List.of("http://localhost:8081"), false, invalidMaxAge))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
