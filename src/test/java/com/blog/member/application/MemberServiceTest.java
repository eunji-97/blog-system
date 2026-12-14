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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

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
    void registersMemberWithNormalizedEmailAndHashedPassword() {
        Email expectedEmail = new Email("member@blog.com");
        Nickname expectedNickname = new Nickname("블로거1");
        given(memberRepository.existsByEmail(expectedEmail)).willReturn(false);
        given(memberRepository.existsByNickname(expectedNickname)).willReturn(false);
        given(passwordEncoder.encode("Strong1!")).willReturn(ENCODED_HASH);
        given(memberRepository.save(any(Member.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        MemberResult result = memberService.register("  Member@Blog.COM  ", "Strong1!", "블로거1");

        assertThat(result.email()).isEqualTo("member@blog.com");
        assertThat(result.nickname()).isEqualTo("블로거1");

        ArgumentCaptor<Member> memberCaptor = ArgumentCaptor.forClass(Member.class);
        verify(memberRepository).save(memberCaptor.capture());
        Member savedMember = memberCaptor.getValue();
        assertThat(savedMember.getEmail()).isEqualTo(expectedEmail);
        assertThat(savedMember.getPasswordHash()).isEqualTo(new PasswordHash(ENCODED_HASH));
        assertThat(savedMember.getNickname()).isEqualTo(expectedNickname);
    }

    @Test
    void rejectsRegistrationWhenEmailAlreadyExists() {
        Email email = new Email("member@blog.com");
        given(memberRepository.existsByEmail(email)).willReturn(true);

        assertThatThrownBy(() -> memberService.register("MEMBER@BLOG.COM", "Strong1!", "블로거1"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.DUPLICATE_EMAIL);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                    assertThat(domainException.getMessage()).isNotBlank();
                });

        verify(passwordEncoder, never()).encode(any());
        verify(memberRepository, never()).save(any());
    }

    @Test
    void rejectsRegistrationWhenNicknameAlreadyExists() {
        Email email = new Email("member@blog.com");
        Nickname nickname = new Nickname("블로거1");
        given(memberRepository.existsByEmail(email)).willReturn(false);
        given(memberRepository.existsByNickname(nickname)).willReturn(true);

        assertThatThrownBy(() -> memberService.register("member@blog.com", "Strong1!", "블로거1"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.DUPLICATE_NICKNAME);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                    assertThat(domainException.getMessage()).isNotBlank();
                });

        verify(passwordEncoder, never()).encode(any());
        verify(memberRepository, never()).save(any());
    }

    @Test
    void rejectsRegistrationWhenDomainInvariantFailsBeforeRepositoryCall() {
        assertThatThrownBy(() -> memberService.register("member@blog.com", "weakpass", "블로거1"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_RAW_PASSWORD);
                });

        verify(memberRepository, never()).existsByEmail(any());
        verify(memberRepository, never()).save(any());
    }

    @Test
    void findsMemberByIdAndReturnsPublicProfileWithoutPassword() {
        Member member =
                Member.register(
                        new Email("member@blog.com"),
                        new PasswordHash(ENCODED_HASH),
                        new Nickname("블로거1"));
        ReflectionTestUtils.setField(member, "id", 15L);
        given(memberRepository.findByIdAndStatus(15L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(member));

        MemberResult result = memberService.findById(15L);

        assertThat(result.id()).isEqualTo(15L);
        assertThat(result.email()).isEqualTo("member@blog.com");
        assertThat(result.nickname()).isEqualTo("블로거1");
    }

    @Test
    void rejectsLookupWhenMemberDoesNotExist() {
        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> memberService.findById(999L))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.NOT_FOUND);
                    assertThat(domainException.getMessage()).isEqualTo("회원을 찾을 수 없습니다.");
                });
    }

    @Test
    void rejectsLookupWhenMemberIdIsNullWithoutQueryingRepository() {
        assertThatThrownBy(() -> memberService.findById(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.NOT_FOUND);
                });

        verify(memberRepository, never()).findByIdAndStatus(any(), any());
    }
}
