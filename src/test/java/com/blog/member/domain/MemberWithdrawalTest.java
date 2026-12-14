package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class MemberWithdrawalTest {

    private static final Email VALID_EMAIL = new Email("member@blog.com");
    private static final PasswordHash VALID_PASSWORD_HASH =
            new PasswordHash("$2a$10$exampleBcryptHashStringValue1234567890123456789012");
    private static final Nickname VALID_NICKNAME = new Nickname("블로거1");
    private static final Instant WITHDRAWN_AT = Instant.parse("2026-12-11T01:00:00Z");

    @Test
    void withdrawsMemberTransitionsStatusRecordsTimestampAndAnonymizesPersonalData() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);
        member.changeProfileImage(ProfileImageKey.generate(ProfileImageType.PNG));

        member.withdraw(WITHDRAWN_AT);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(member.isWithdrawn()).isTrue();
        assertThat(member.getWithdrawnAt()).isEqualTo(WITHDRAWN_AT);
        assertThat(member.getEmail()).isNull();
        assertThat(member.getNickname()).isNull();
        assertThat(member.getPasswordHash()).isNull();
        assertThat(member.getProfileImageKey()).isNull();
        assertThat(member.toString())
                .contains("WITHDRAWN")
                .contains(WITHDRAWN_AT.toString())
                .doesNotContain(VALID_PASSWORD_HASH.value())
                .doesNotContain("passwordHash");
    }

    @Test
    void rejectsNullWithdrawnAtWithoutChangingState() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);

        assertThatThrownBy(() -> member.withdraw(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.isWithdrawn()).isFalse();
        assertThat(member.getWithdrawnAt()).isNull();
        assertThat(member.getEmail()).isEqualTo(VALID_EMAIL);
        assertThat(member.getNickname()).isEqualTo(VALID_NICKNAME);
        assertThat(member.getPasswordHash()).isEqualTo(VALID_PASSWORD_HASH);
    }

    @Test
    void rejectsReWithdrawingAlreadyWithdrawnMember() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);
        member.withdraw(WITHDRAWN_AT);
        Instant later = WITHDRAWN_AT.plusSeconds(60);

        assertThatThrownBy(() -> member.withdraw(later))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.ALREADY_WITHDRAWN);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
        assertThat(member.getWithdrawnAt()).isEqualTo(WITHDRAWN_AT);
    }

    @Test
    void rejectsChangingNicknameOfWithdrawnMember() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);
        member.withdraw(WITHDRAWN_AT);

        assertThatThrownBy(() -> member.changeNickname(new Nickname("새닉네임2")))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.ALREADY_WITHDRAWN);
                });
        assertThat(member.getNickname()).isNull();
    }

    @Test
    void rejectsChangingPasswordOfWithdrawnMember() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);
        member.withdraw(WITHDRAWN_AT);
        PasswordHash updatedHash =
                new PasswordHash("$2a$10$updatedBcryptHashStringValue1234567890123456789012");

        assertThatThrownBy(() -> member.changePassword(updatedHash))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.ALREADY_WITHDRAWN);
                });
        assertThat(member.getPasswordHash()).isNull();
    }
}
