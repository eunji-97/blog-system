package com.blog.member.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.MemberStatus;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.PasswordHash;
import com.blog.member.domain.ProfileImageKey;
import com.blog.member.domain.ProfileImageType;
import com.blog.member.infrastructure.MemberRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MemberProfileImageServiceTest {

    private static final String HASH = "$2a$10$exampleBcryptHashStringValue1234567890123456789012";
    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T02:30:00Z");
    private static final byte[] PNG_BYTES = {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01
    };
    private static final byte[] JPEG_BYTES = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x02};

    @Mock private MemberRepository memberRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private ProfileImageStorage profileImageStorage;

    private MemberService memberService;

    @BeforeEach
    void setUp() {
        memberService =
                new MemberService(
                        memberRepository,
                        passwordEncoder,
                        eventPublisher,
                        profileImageStorage,
                        Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void uploadsNewProfileImageStoresBytesPublishesRollbackEventAndReturnsUrl() {
        Member member = createMember(10L);
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));

        MemberResult result = memberService.uploadProfileImage(10L, PNG_BYTES, "image/png");

        ProfileImageKey storedKey = member.getProfileImageKey();
        assertThat(storedKey).isNotNull();
        assertThat(storedKey.value()).endsWith(".png");
        assertThat(result.profileImageUrl())
                .isEqualTo("/api/v1/profile-images/" + storedKey.value());
        verify(profileImageStorage).store(eq(storedKey), eq(PNG_BYTES));
        verify(eventPublisher).publishEvent(new ProfileImageStoredEvent(storedKey));
        verify(eventPublisher, never()).publishEvent(any(ProfileImageDeletedEvent.class));
    }

    @Test
    void replacesExistingProfileImageAndPublishesDeletedEventForPreviousKey() {
        Member member = createMember(10L);
        ProfileImageKey previousKey = ProfileImageKey.generate(ProfileImageType.PNG);
        member.changeProfileImage(previousKey);
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));

        MemberResult result = memberService.uploadProfileImage(10L, JPEG_BYTES, "image/jpeg");

        ProfileImageKey newKey = member.getProfileImageKey();
        assertThat(newKey).isNotEqualTo(previousKey);
        assertThat(result.profileImageUrl()).isEqualTo("/api/v1/profile-images/" + newKey.value());
        verify(profileImageStorage).store(eq(newKey), eq(JPEG_BYTES));
        verify(eventPublisher).publishEvent(new ProfileImageStoredEvent(newKey));
        verify(eventPublisher).publishEvent(new ProfileImageDeletedEvent(previousKey));
    }

    @Test
    void rejectsUploadWhenInvalidFileOrMissingMemberWithoutStoringBytes() {
        assertThatThrownBy(() -> memberService.uploadProfileImage(10L, new byte[0], "image/png"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));

        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());
        assertThatThrownBy(() -> memberService.uploadProfileImage(999L, PNG_BYTES, "image/png"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));

        verify(profileImageStorage, never()).store(any(), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void deletesExistingProfileImageAndReturnsIdempotentlyWhenAlreadyUnset() {
        Member member = createMember(10L);
        ProfileImageKey existingKey = ProfileImageKey.generate(ProfileImageType.PNG);
        member.changeProfileImage(existingKey);
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));

        memberService.deleteProfileImage(10L);
        assertThat(member.getProfileImageKey()).isNull();
        verify(eventPublisher).publishEvent(new ProfileImageDeletedEvent(existingKey));

        memberService.deleteProfileImage(10L);
        verify(eventPublisher).publishEvent(new ProfileImageDeletedEvent(existingKey));
    }

    @Test
    void loadsStoredProfileImageAndRejectsInvalidOrMissingKey() {
        ProfileImageKey key = ProfileImageKey.generate(ProfileImageType.PNG);
        given(profileImageStorage.load(key)).willReturn(Optional.of(PNG_BYTES));

        ProfileImageContent loaded = memberService.loadProfileImage(key.value());
        assertThat(loaded.bytes()).isEqualTo(PNG_BYTES);
        assertThat(loaded.imageType()).isEqualTo(ProfileImageType.PNG);

        ProfileImageKey missingKey = ProfileImageKey.generate(ProfileImageType.JPEG);
        given(profileImageStorage.load(missingKey)).willReturn(Optional.empty());
        assertThatThrownBy(() -> memberService.loadProfileImage(missingKey.value()))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.PROFILE_IMAGE_NOT_FOUND));

        assertThatThrownBy(() -> memberService.loadProfileImage("../secret.png"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));
    }

    private static Member createMember(Long id) {
        Member member =
                Member.register(
                        new Email("member@blog.com"), new PasswordHash(HASH), new Nickname("블로거1"));
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }
}
