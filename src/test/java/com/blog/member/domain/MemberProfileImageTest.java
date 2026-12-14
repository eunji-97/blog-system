package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class MemberProfileImageTest {

    private static final Email VALID_EMAIL = new Email("member@blog.com");
    private static final PasswordHash VALID_PASSWORD_HASH =
            new PasswordHash("$2a$10$exampleBcryptHashStringValue1234567890123456789012");
    private static final Nickname VALID_NICKNAME = new Nickname("블로거1");
    private static final Instant WITHDRAWN_AT = Instant.parse("2026-12-14T02:00:00Z");

    @Test
    void changesAndRemovesProfileImageForActiveMember() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);
        ProfileImageKey imageKey = ProfileImageKey.generate(ProfileImageType.PNG);

        assertThat(member.getProfileImageKey()).isNull();

        member.changeProfileImage(imageKey);
        assertThat(member.getProfileImageKey()).isEqualTo(imageKey);

        member.removeProfileImage();
        assertThat(member.getProfileImageKey()).isNull();
    }

    @Test
    void rejectsNullProfileImageKeyWhenChangingProfileImage() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);

        assertThatThrownBy(() -> member.changeProfileImage(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));
        assertThat(member.getProfileImageKey()).isNull();
    }

    @Test
    void rejectsChangingOrRemovingProfileImageOfWithdrawnMember() {
        Member member = Member.register(VALID_EMAIL, VALID_PASSWORD_HASH, VALID_NICKNAME);
        ProfileImageKey imageKey = ProfileImageKey.generate(ProfileImageType.JPEG);
        member.changeProfileImage(imageKey);
        member.withdraw(WITHDRAWN_AT);

        assertThat(member.getProfileImageKey()).isNull();
        assertThatThrownBy(() -> member.changeProfileImage(imageKey))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.ALREADY_WITHDRAWN));
        assertThatThrownBy(member::removeProfileImage)
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.ALREADY_WITHDRAWN));
    }
}
