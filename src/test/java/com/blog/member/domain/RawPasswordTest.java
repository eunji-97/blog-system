package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RawPasswordTest {

    @Test
    void createsRawPasswordAtMinimumLengthOf8Characters() {
        RawPassword rawPassword = new RawPassword("Abcdef1!");

        assertThat(rawPassword.value()).isEqualTo("Abcdef1!");
    }

    @Test
    void createsRawPasswordAtMaximumLengthOf72Characters() {
        String maxPassword = "Aa1!" + "a".repeat(RawPassword.MAX_LENGTH - 4);

        RawPassword rawPassword = new RawPassword(maxPassword);

        assertThat(rawPassword.value()).hasSize(72);
    }

    @Test
    void masksRawPasswordInToString() {
        RawPassword rawPassword = new RawPassword("Secret123!");

        assertThat(rawPassword.toString())
                .isEqualTo("RawPassword[****]")
                .doesNotContain("Secret123!");
    }

    @Test
    void rejectsNullRawPassword() {
        assertThatThrownBy(() -> new RawPassword(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_RAW_PASSWORD);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @Test
    void rejectsRawPasswordShorterThan8Characters() {
        assertThatThrownBy(() -> new RawPassword("Abcde1!"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_RAW_PASSWORD);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @Test
    void rejectsRawPasswordLongerThan72Characters() {
        String tooLongPassword = "Aa1!" + "a".repeat(RawPassword.MAX_LENGTH - 3);

        assertThatThrownBy(() -> new RawPassword(tooLongPassword))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_RAW_PASSWORD);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "abcdef1!", // missing uppercase
                "ABCDEF1!", // missing lowercase
                "Abcdefg!", // missing digit
                "Abcdef12", // missing special character
                "Abcdef1 " // space does not satisfy special character requirement
            })
    void rejectsRawPasswordMissingRequiredCharacterTypes(String invalidValue) {
        assertThatThrownBy(() -> new RawPassword(invalidValue))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_RAW_PASSWORD);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }
}
