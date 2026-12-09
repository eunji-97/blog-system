package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordHashTest {

    @Test
    void createsPasswordHashWhenValueIsNotBlank() {
        String encoded = "$2a$10$exampleBcryptHashStringValue1234567890123456789012";

        PasswordHash passwordHash = new PasswordHash(encoded);

        assertThat(passwordHash.value()).isEqualTo(encoded);
        assertThat(passwordHash).isEqualTo(new PasswordHash(encoded));
    }

    @Test
    void masksPasswordHashInToString() {
        String encoded = "$2a$10$exampleBcryptHashStringValue1234567890123456789012";
        PasswordHash passwordHash = new PasswordHash(encoded);

        assertThat(passwordHash.toString()).isEqualTo("PasswordHash[****]").doesNotContain(encoded);
    }

    @Test
    void rejectsNullPasswordHash() {
        assertThatThrownBy(() -> new PasswordHash(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_PASSWORD_HASH);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t\n"})
    void rejectsBlankPasswordHash(String invalidValue) {
        assertThatThrownBy(() -> new PasswordHash(invalidValue))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_PASSWORD_HASH);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }
}
