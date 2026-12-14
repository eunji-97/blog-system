package com.blog.member.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.blog.common.exception.ErrorCategory;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.MemberStatus;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.PasswordHash;
import com.blog.member.infrastructure.MemberRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MemberPasswordServiceTest {

    private static final String CURRENT_HASH =
            "$2a$10$currentBcryptHashStringValue1234567890123456789012";
    private static final String NEW_HASH =
            "$2a$10$updatedBcryptHashStringValue1234567890123456789012";
    private static final Instant FIXED_NOW = Instant.parse("2026-12-11T02:00:00Z");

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
    void changesPasswordUpdatesHashAndPublishesPasswordChangedEvent() {
        Member member = createMember(15L);
        given(memberRepository.findByIdAndStatus(15L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));
        given(passwordEncoder.matches("Current1!", CURRENT_HASH)).willReturn(true);
        given(passwordEncoder.matches("NewPass2@", CURRENT_HASH)).willReturn(false);
        given(passwordEncoder.encode("NewPass2@")).willReturn(NEW_HASH);

        memberService.changePassword(15L, "Current1!", "NewPass2@");

        assertThat(member.getPasswordHash()).isEqualTo(new PasswordHash(NEW_HASH));
        verify(eventPublisher).publishEvent(new MemberPasswordChangedEvent(15L));
    }

    @Test
    void rejectsPasswordChangeWhenCurrentPasswordDoesNotMatch() {
        Member member = createMember(15L);
        given(memberRepository.findByIdAndStatus(15L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));
        given(passwordEncoder.matches("Wrong1!", CURRENT_HASH)).willReturn(false);

        assertThatThrownBy(() -> memberService.changePassword(15L, "Wrong1!", "NewPass2@"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_CURRENT_PASSWORD);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                });

        assertThat(member.getPasswordHash()).isEqualTo(new PasswordHash(CURRENT_HASH));
        verify(passwordEncoder, never()).encode(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void rejectsPasswordChangeWhenNewPasswordMatchesCurrentPassword() {
        Member member = createMember(15L);
        given(memberRepository.findByIdAndStatus(15L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));
        given(passwordEncoder.matches("Current1!", CURRENT_HASH)).willReturn(true);

        assertThatThrownBy(() -> memberService.changePassword(15L, "Current1!", "Current1!"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.SAME_AS_CURRENT_PASSWORD);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                });

        assertThat(member.getPasswordHash()).isEqualTo(new PasswordHash(CURRENT_HASH));
        verify(passwordEncoder, never()).encode(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rejectsPasswordChangeWhenCurrentPasswordIsBlankBeforeQueryingRepository(
            String blankCurrent) {
        assertThatThrownBy(() -> memberService.changePassword(15L, blankCurrent, "NewPass2@"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_CURRENT_PASSWORD);
                });

        verify(memberRepository, never()).findByIdAndStatus(any(), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void rejectsPasswordChangeWhenNewPasswordViolatesDomainPolicy() {
        assertThatThrownBy(() -> memberService.changePassword(15L, "Current1!", "weakpass"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_RAW_PASSWORD);
                });

        verify(memberRepository, never()).findByIdAndStatus(any(), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void rejectsPasswordChangeWhenMemberDoesNotExist() {
        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> memberService.changePassword(999L, "Current1!", "NewPass2@"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.NOT_FOUND);
                });

        verify(eventPublisher, never()).publishEvent(any());
    }

    private static Member createMember(Long id) {
        Member member =
                Member.register(
                        new Email("member@blog.com"),
                        new PasswordHash(CURRENT_HASH),
                        new Nickname("블로거1"));
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }
}
