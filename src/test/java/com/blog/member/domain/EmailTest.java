package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EmailTest {

    @Test
    void createsEmailWhenFormatIsValid() {
        Email email = new Email("member.one+1@sub.blog.co.kr");

        assertThat(email.value()).isEqualTo("member.one+1@sub.blog.co.kr");
    }

    @Test
    void normalizesEmailByTrimmingAndLowercasing() {
        Email email = new Email("  Member.One@Blog.COM  ");

        assertThat(email.value()).isEqualTo("member.one@blog.com");
        assertThat(email).isEqualTo(new Email("member.one@blog.com"));
    }

    @Test
    void allowsEmailWithExactMaxLengthOf254Characters() {
        String domain = "@blog.com";
        String local = "a".repeat(Email.MAX_LENGTH - domain.length());
        String maxLengthEmail = local + domain;

        Email email = new Email(maxLengthEmail);

        assertThat(email.value()).hasSize(254);
    }

    @Test
    void rejectsEmailWhenExceeding254Characters() {
        String domain = "@blog.com";
        String local = "a".repeat(Email.MAX_LENGTH - domain.length() + 1);
        String tooLongEmail = local + domain;

        assertThatThrownBy(() -> new Email(tooLongEmail))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_EMAIL);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @Test
    void rejectsNullEmail() {
        assertThatThrownBy(() -> new Email(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_EMAIL);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "   ",
                "plainaddress",
                "member@@blog.com",
                "@blog.com",
                "member@",
                "member@localhost",
                "member@blog.c",
                ".member@blog.com",
                "member.@blog.com",
                "mem..ber@blog.com",
                "mem ber@blog.com",
                "member@-blog.com",
                "member@blog-.com"
            })
    void rejectsInvalidEmailFormat(String invalidValue) {
        assertThatThrownBy(() -> new Email(invalidValue))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_EMAIL);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }
}
