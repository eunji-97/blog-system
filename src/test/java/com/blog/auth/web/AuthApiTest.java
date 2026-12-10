package com.blog.auth.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.RefreshToken;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.auth.infrastructure.RefreshTokenHasher;
import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.auth.web.request.LoginRequest;
import com.blog.auth.web.response.LoginResponse;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class AuthApiTest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenHasher refreshTokenHasher;
    private final JwtTokenProvider jwtTokenProvider;

    @Autowired
    AuthApiTest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            MemberRepository memberRepository,
            RefreshTokenRepository refreshTokenRepository,
            RefreshTokenHasher refreshTokenHasher,
            JwtTokenProvider jwtTokenProvider) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshTokenHasher = refreshTokenHasher;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void masksSensitiveFieldsInLoginDtoToString() {
        LoginRequest request = new LoginRequest("member@blog.com", "Strong1!");
        LoginResponse response =
                new LoginResponse(
                        "secret-jwt-token", "Bearer", 1800L, "secret-refresh-token", 1_209_600L);

        assertThat(request.toString())
                .contains("member@blog.com")
                .contains("rawPassword=****")
                .doesNotContain("Strong1!");
        assertThat(response.toString())
                .contains("accessToken=****")
                .contains("tokenType=Bearer")
                .contains("expiresInSeconds=1800")
                .contains("refreshToken=****")
                .contains("refreshTokenExpiresInSeconds=1209600")
                .doesNotContain("secret-jwt-token")
                .doesNotContain("secret-refresh-token");
    }

    @Test
    void logsInWithNormalizedEmailAndReturns200WithSignedBearerTokenAndNoSession()
            throws Exception {
        String rawPassword = "StrongPassword1!";
        registerMember("member@blog.com", rawPassword, "블로거1");
        Member stored = memberRepository.findByEmail(new Email("member@blog.com")).orElseThrow();
        LoginRequest request = new LoginRequest("  MEMBER@BLOG.COM  ", rawPassword);

        String responseBody =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andExpect(jsonPath("$.expiresInSeconds").value(1800))
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshTokenExpiresInSeconds").value(1209600))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        JsonNode json = objectMapper.readTree(responseBody);
        String accessToken = json.get("accessToken").asString();
        String refreshToken = json.get("refreshToken").asString();
        assertThat(jwtTokenProvider.extractMemberId(accessToken)).isEqualTo(stored.getId());
        assertThat(responseBody)
                .doesNotContain(rawPassword)
                .doesNotContain(stored.getPasswordHash().value());

        RefreshToken persisted =
                refreshTokenRepository
                        .findByTokenHash(refreshTokenHasher.hash(refreshToken))
                        .orElseThrow();
        assertThat(persisted.getMemberId()).isEqualTo(stored.getId());
        assertThat(persisted.getTokenFamily()).isNotBlank();
        assertThat(persisted.isRevoked()).isFalse();
    }

    @Test
    void rejectsUnknownEmailAndMismatchedPasswordWithIdentical401ErrorPayload() throws Exception {
        registerMember("member@blog.com", "Strong1!", "블로거1");
        LoginRequest unknownEmailRequest = new LoginRequest("unknown@blog.com", "Strong1!");
        LoginRequest wrongPasswordRequest = new LoginRequest("member@blog.com", "WrongPass1!");

        String unknownEmailBody =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        unknownEmailRequest)))
                        .andExpect(status().isUnauthorized())
                        .andExpect(
                                jsonPath("$.code").value(AuthErrorCode.INVALID_CREDENTIALS.name()))
                        .andExpect(
                                jsonPath("$.message")
                                        .value(
                                                AuthErrorCode.INVALID_CREDENTIALS
                                                        .getDefaultMessage()))
                        .andExpect(jsonPath("$.timestamp").isNotEmpty())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(content().string(not(containsString("Strong1!"))))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        String wrongPasswordBody =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        wrongPasswordRequest)))
                        .andExpect(status().isUnauthorized())
                        .andExpect(
                                jsonPath("$.code").value(AuthErrorCode.INVALID_CREDENTIALS.name()))
                        .andExpect(
                                jsonPath("$.message")
                                        .value(
                                                AuthErrorCode.INVALID_CREDENTIALS
                                                        .getDefaultMessage()))
                        .andExpect(jsonPath("$.timestamp").isNotEmpty())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(content().string(not(containsString("WrongPass1!"))))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        JsonNode unknownJson = objectMapper.readTree(unknownEmailBody);
        JsonNode wrongJson = objectMapper.readTree(wrongPasswordBody);
        assertThat(unknownJson.get("code").asString()).isEqualTo(wrongJson.get("code").asString());
        assertThat(unknownJson.get("message").asString())
                .isEqualTo(wrongJson.get("message").asString());
    }

    @Test
    void rejectsMalformedEmailWith401InvalidCredentials() throws Exception {
        LoginRequest request = new LoginRequest("not-an-email", "Strong1!");

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.INVALID_CREDENTIALS.name()))
                .andExpect(
                        jsonPath("$.message")
                                .value(AuthErrorCode.INVALID_CREDENTIALS.getDefaultMessage()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @ParameterizedTest
    @CsvSource({
        "'', 'Strong1!'",
        "'   ', 'Strong1!'",
        "'member@blog.com', ''",
        "'member@blog.com', '   '"
    })
    void rejectsBlankLoginFieldsWith400(String email, String rawPassword) throws Exception {
        LoginRequest request = new LoginRequest(email, rawPassword);

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    private void registerMember(String email, String rawPassword, String nickname)
            throws Exception {
        RegisterMemberRequest request = new RegisterMemberRequest(email, rawPassword, nickname);
        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }
}
