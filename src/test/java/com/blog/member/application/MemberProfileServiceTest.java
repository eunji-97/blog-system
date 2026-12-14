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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MemberProfileServiceTest {

    private static final String ENCODED_HASH =
            "$2a$10$exampleBcryptHashStringValue1234567890123456789012";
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
    void changesNicknameWhenNewNicknameIsValidAndAvailable() {
        Member member = createMember(10L, "member@blog.com", "블로거1");
        Nickname newNickname = new Nickname("새닉네임2");
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));
        given(memberRepository.existsByNickname(newNickname)).willReturn(false);

        MemberResult result = memberService.changeNickname(10L, "새닉네임2");

        assertThat(result.id()).isEqualTo(10L);
        assertThat(result.email()).isEqualTo("member@blog.com");
        assertThat(result.nickname()).isEqualTo("새닉네임2");
        assertThat(member.getNickname()).isEqualTo(newNickname);
    }

    @Test
    void returnsIdempotentlyWithoutDuplicateCheckWhenNicknameIsUnchanged() {
        Member member = createMember(10L, "member@blog.com", "블로거1");
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));

        MemberResult result = memberService.changeNickname(10L, "블로거1");

        assertThat(result.nickname()).isEqualTo("블로거1");
        verify(memberRepository, never()).existsByNickname(any());
    }

    @Test
    void rejectsNicknameChangeWhenAnotherMemberUsesSameNickname() {
        Member member = createMember(10L, "member@blog.com", "블로거1");
        Nickname takenNickname = new Nickname("다른회원2");
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));
        given(memberRepository.existsByNickname(takenNickname)).willReturn(true);

        assertThatThrownBy(() -> memberService.changeNickname(10L, "다른회원2"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.DUPLICATE_NICKNAME);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                });
        assertThat(member.getNickname()).isEqualTo(new Nickname("블로거1"));
    }

    @Test
    void rejectsNicknameChangeWhenNicknameIsInvalidBeforeQueryingRepository() {
        assertThatThrownBy(() -> memberService.changeNickname(10L, "invalid!"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_NICKNAME);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                });

        verify(memberRepository, never()).findByIdAndStatus(any(), any());
        verify(memberRepository, never()).existsByNickname(any());
    }

    @Test
    void rejectsNicknameChangeWhenMemberDoesNotExist() {
        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> memberService.changeNickname(999L, "새닉네임2"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.NOT_FOUND);
                });
    }

    private static Member createMember(Long id, String email, String nickname) {
        Member member =
                Member.register(
                        new Email(email), new PasswordHash(ENCODED_HASH), new Nickname(nickname));
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }
}
