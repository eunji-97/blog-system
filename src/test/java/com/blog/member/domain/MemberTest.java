package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MemberTest {

    private static final Email VALID_EMAIL = new Email("member@blog.com");
    private static final PasswordHash VALID_PASSWORD_HASH =
            new PasswordHash("$2a$10$exampleBcryptHashStringValue1234567890123456789012");
    private static final Nickname VALID_NICKNAME = new Nickname("블로거1");

    @Test
    void createsMemberWithValidatedValueObjects() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);

        assertThat(member.getId()).isNull();
        assertThat(member.getEmail()).isEqualTo(VALID_EMAIL);
        assertThat(member.getPasswordHash()).isEqualTo(VALID_PASSWORD_HASH);
        assertThat(member.getNickname()).isEqualTo(VALID_NICKNAME);
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.isWithdrawn()).isFalse();
        assertThat(member.getWithdrawnAt()).isNull();
    }

    @Test
    void excludesPasswordHashFromToString() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);

        assertThat(member.toString())
                .contains("member@blog.com")
                .contains("블로거1")
                .doesNotContain(VALID_PASSWORD_HASH.value())
                .doesNotContain("passwordHash");
    }

    @Test
    void rejectsNullEmail() {
        assertThatThrownBy(() -> Member.register(null, VALID_PASSWORD_HASH, VALID_NICKNAME))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_EMAIL);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @Test
    void rejectsNullPasswordHash() {
        assertThatThrownBy(() -> Member.register(VALID_EMAIL, null, VALID_NICKNAME))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_PASSWORD_HASH);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @Test
    void rejectsNullNickname() {
        assertThatThrownBy(() -> Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_NICKNAME);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @Test
    void changesNicknameWithValidatedValueObject() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);
        Nickname updatedNickname = new Nickname("새블로거2");

        member.changeNickname(updatedNickname);

        assertThat(member.getNickname()).isEqualTo(updatedNickname);
    }

    @Test
    void rejectsNullNicknameWhenChangingNickname() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);

        assertThatThrownBy(() -> member.changeNickname(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_NICKNAME);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
        assertThat(member.getNickname()).isEqualTo(VALID_NICKNAME);
    }

    @Test
    void changesPasswordHashWithValidatedValueObject() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);
        PasswordHash updatedHash =
                new PasswordHash("$2a$10$updatedBcryptHashStringValue1234567890123456789012");

        member.changePassword(updatedHash);

        assertThat(member.getPasswordHash()).isEqualTo(updatedHash);
    }

    @Test
    void rejectsNullPasswordHashWhenChangingPassword() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);

        assertThatThrownBy(() -> member.changePassword(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_PASSWORD_HASH);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
        assertThat(member.getPasswordHash()).isEqualTo(VALID_PASSWORD_HASH);
    }
}
