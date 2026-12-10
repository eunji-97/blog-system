package com.blog.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.AuthException;
import com.blog.auth.infrastructure.JwtProperties;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.common.exception.ErrorCategory;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.PasswordHash;
import com.blog.member.infrastructure.MemberRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String TEST_SECRET =
            "blog-system-auth-service-unit-test-secret-key-at-least-32-bytes";
    private static final long EXPIRATION_SECONDS = 1800L;
    private static final String ENCODED_HASH =
            "$2a$10$exampleBcryptHashStringValue1234567890123456789012";

    @Mock private MemberRepository memberRepository;
    @Mock private PasswordEncoder passwordEncoder;

    private JwtTokenProvider jwtTokenProvider;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        jwtTokenProvider = new JwtTokenProvider(new JwtProperties(TEST_SECRET, EXPIRATION_SECONDS));
        authService = new AuthService(memberRepository, passwordEncoder, jwtTokenProvider);
    }

    @Test
    void logsInWithNormalizedEmailAndIssuesSignedBearerAccessToken() {
        Email normalizedEmail = new Email("member@blog.com");
        Member member = createMember(42L, normalizedEmail);
        given(memberRepository.findByEmail(normalizedEmail)).willReturn(Optional.of(member));
        given(passwordEncoder.matches("Strong1!", ENCODED_HASH)).willReturn(true);

        LoginResult result = authService.login("  Member@Blog.COM  ", "Strong1!");

        assertThat(result.tokenType()).isEqualTo(LoginResult.BEARER_TOKEN_TYPE);
        assertThat(result.expiresInSeconds()).isEqualTo(EXPIRATION_SECONDS);
        assertThat(jwtTokenProvider.extractMemberId(result.accessToken())).isEqualTo(42L);
        assertThat(result.toString())
                .contains("accessToken=****")
                .contains("tokenType=Bearer")
                .contains("expiresInSeconds=1800")
                .doesNotContain(result.accessToken());
    }

    @Test
    void rejectsLoginWithIdenticalErrorWhenEmailDoesNotExistAndWhenPasswordDoesNotMatch() {
        Email missingEmail = new Email("missing@blog.com");
        Email existingEmail = new Email("member@blog.com");
        Member member = createMember(7L, existingEmail);
        given(memberRepository.findByEmail(missingEmail)).willReturn(Optional.empty());
        given(memberRepository.findByEmail(existingEmail)).willReturn(Optional.of(member));
        given(passwordEncoder.matches("Wrong1!", ENCODED_HASH)).willReturn(false);

        AuthException missingEmailException =
                catchAuthException(() -> authService.login("missing@blog.com", "Strong1!"));
        AuthException wrongPasswordException =
                catchAuthException(() -> authService.login("member@blog.com", "Wrong1!"));

        assertThat(missingEmailException.getErrorCode())
                .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
        assertThat(missingEmailException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
        assertThat(missingEmailException.getCode()).isEqualTo(wrongPasswordException.getCode());
        assertThat(missingEmailException.getMessage())
                .isEqualTo(wrongPasswordException.getMessage());
        assertThat(wrongPasswordException.getErrorCode())
                .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "invalid-email", "member@localhost"})
    void rejectsLoginWithInvalidCredentialsWhenEmailFormatIsInvalid(String invalidEmail) {
        assertThatThrownBy(() -> authService.login(invalidEmail, "Strong1!"))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                });

        verify(memberRepository, never()).findByEmail(any());
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rejectsLoginWithInvalidCredentialsWhenRawPasswordIsBlank(String blankPassword) {
        assertThatThrownBy(() -> authService.login("member@blog.com", blankPassword))
                .isInstanceOf(AuthException.class)
                .satisfies(exception -> {
                    AuthException authException = (AuthException) exception;
                    assertThat(authException.getErrorCode())
                            .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
                    assertThat(authException.getCategory()).isEqualTo(ErrorCategory.UNAUTHORIZED);
                });

        verify(memberRepository, never()).findByEmail(any());
        verify(passwordEncoder, never()).matches(any(), any());
    }

    private static Member createMember(Long id, Email email) {
        Member member =
                Member.register(email, new PasswordHash(ENCODED_HASH), new Nickname("블로거1"));
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private static AuthException catchAuthException(Runnable action) {
        try {
            action.run();
        } catch (AuthException exception) {
            return exception;
        }
        throw new AssertionError("AuthException이 발생해야 합니다.");
    }
}
