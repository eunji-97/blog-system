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
import com.blog.auth.web.request.LogoutRequest;
import com.blog.auth.web.request.RefreshTokenRequest;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class AuthTokenLifecycleApiTest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenHasher refreshTokenHasher;
    private final JwtTokenProvider jwtTokenProvider;

    @Autowired
    AuthTokenLifecycleApiTest(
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
    void masksRefreshTokenInRequestDtoToString() {
        RefreshTokenRequest refreshRequest = new RefreshTokenRequest("secret-refresh-token");
        LogoutRequest logoutRequest = new LogoutRequest("secret-logout-token");

        assertThat(refreshRequest.toString())
                .isEqualTo("RefreshTokenRequest[refreshToken=****]")
                .doesNotContain("secret-refresh-token");
        assertThat(logoutRequest.toString())
                .isEqualTo("LogoutRequest[refreshToken=****]")
                .doesNotContain("secret-logout-token");
    }

    @Test
    void rotatesRefreshTokenPreservingFamilyAndRevokingPreviousToken() throws Exception {
        Member member = registerMember("member@blog.com", "Strong1!", "블로거1");
        String firstRefreshToken = loginAndGetRefreshToken("member@blog.com", "Strong1!");

        String refreshBody =
                mockMvc.perform(
                                post("/api/v1/auth/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new RefreshTokenRequest(
                                                                firstRefreshToken))))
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

        JsonNode json = objectMapper.readTree(refreshBody);
        String newAccessToken = json.get("accessToken").asString();
        String secondRefreshToken = json.get("refreshToken").asString();
        assertThat(jwtTokenProvider.extractMemberId(newAccessToken)).isEqualTo(member.getId());
        assertThat(secondRefreshToken).isNotEqualTo(firstRefreshToken);

        RefreshToken firstPersisted =
                refreshTokenRepository
                        .findByTokenHash(refreshTokenHasher.hash(firstRefreshToken))
                        .orElseThrow();
        RefreshToken secondPersisted =
                refreshTokenRepository
                        .findByTokenHash(refreshTokenHasher.hash(secondRefreshToken))
                        .orElseThrow();
        assertThat(firstPersisted.isRevoked()).isTrue();
        assertThat(secondPersisted.isRevoked()).isFalse();
        assertThat(secondPersisted.getTokenFamily()).isEqualTo(firstPersisted.getTokenFamily());
    }

    @Test
    void commitsFamilyRevocationOnReuseDetectionAndBlocksLatestRotatedToken() throws Exception {
        registerMember("member@blog.com", "Strong1!", "블로거1");
        String firstRefreshToken = loginAndGetRefreshToken("member@blog.com", "Strong1!");

        String rotatedBody =
                mockMvc.perform(
                                post("/api/v1/auth/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new RefreshTokenRequest(
                                                                firstRefreshToken))))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String secondRefreshToken =
                objectMapper.readTree(rotatedBody).get("refreshToken").asString();

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest(firstRefreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.REUSED_REFRESH_TOKEN.name()))
                .andExpect(
                        jsonPath("$.message")
                                .value(AuthErrorCode.REUSED_REFRESH_TOKEN.getDefaultMessage()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString(firstRefreshToken))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest(secondRefreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.REUSED_REFRESH_TOKEN.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString(secondRefreshToken))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsExpiredAndUnknownRefreshTokensWith401() throws Exception {
        Member member = registerMember("member@blog.com", "Strong1!", "블로거1");
        String expiredRawToken = "expired-refresh-token-value-12345";
        Instant past = Instant.now().minusSeconds(120);
        refreshTokenRepository.saveAndFlush(
                RefreshToken.issue(
                        member.getId(),
                        refreshTokenHasher.hash(expiredRawToken),
                        past.minusSeconds(3600),
                        past));

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest(expiredRawToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.EXPIRED_REFRESH_TOKEN.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString(expiredRawToken))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest("unknown-refresh-token"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.INVALID_REFRESH_TOKEN.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void logsOutIdempotentlyRevokingFamilyAndRejectsSubsequentRefresh() throws Exception {
        registerMember("member@blog.com", "Strong1!", "블로거1");
        String refreshToken = loginAndGetRefreshToken("member@blog.com", "Strong1!");

        mockMvc.perform(
                        post("/api/v1/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new LogoutRequest(refreshToken))))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.REUSED_REFRESH_TOKEN.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new LogoutRequest(refreshToken))))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsUnknownLogoutTokenWith401() throws Exception {
        mockMvc.perform(
                        post("/api/v1/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new LogoutRequest("non-existent-refresh-token"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.INVALID_REFRESH_TOKEN.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void rejectsBlankRefreshTokenPayloadsWith400(String blankToken) throws Exception {
        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest(blankToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new LogoutRequest(blankToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    private Member registerMember(String email, String rawPassword, String nickname)
            throws Exception {
        RegisterMemberRequest request = new RegisterMemberRequest(email, rawPassword, nickname);
        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
        return memberRepository.findByEmail(new Email(email)).orElseThrow();
    }

    private String loginAndGetRefreshToken(String email, String rawPassword) throws Exception {
        String body =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new LoginRequest(email, rawPassword))))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return objectMapper.readTree(body).get("refreshToken").asString();
    }
}
