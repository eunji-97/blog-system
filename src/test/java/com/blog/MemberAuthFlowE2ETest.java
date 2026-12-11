package com.blog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.auth.web.request.LoginRequest;
import com.blog.auth.web.request.LogoutRequest;
import com.blog.auth.web.request.RefreshTokenRequest;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.ChangeNicknameRequest;
import com.blog.member.web.request.ChangePasswordRequest;
import com.blog.member.web.request.RegisterMemberRequest;
import com.blog.member.web.request.WithdrawMemberRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class MemberAuthFlowE2ETest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Autowired
    MemberAuthFlowE2ETest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            MemberRepository memberRepository,
            RefreshTokenRepository refreshTokenRepository) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void completesRegisterLoginAndProfileLookupWithoutCreatingHttpSession() throws Exception {
        String rawPassword = "StrongPassword1!";
        long memberId = registerStateless("  E2E.Member@Blog.COM  ", rawPassword, "이투이1");
        JsonNode loginJson = loginStateless("  e2e.member@BLOG.com ", rawPassword);

        String accessToken = loginJson.get("accessToken").asString();
        String tokenType = loginJson.get("tokenType").asString();
        assertThat(loginJson.get("refreshToken").asString()).isNotBlank();
        assertThat(loginJson.get("refreshTokenExpiresInSeconds").asLong()).isEqualTo(1_209_600L);

        assertProfileStateless(
                tokenType, accessToken, memberId, "e2e.member@blog.com", "이투이1", rawPassword);
    }

    @Test
    void completesFullRefreshRotationReuseDetectionAndLogoutLifecycleWithoutSession()
            throws Exception {
        String rawPassword = "StrongPassword1!";
        long memberId = registerStateless("lifecycle@blog.com", rawPassword, "수명주기1");

        JsonNode initialLogin = loginStateless("lifecycle@blog.com", rawPassword);
        String accessToken1 = initialLogin.get("accessToken").asString();
        String refreshToken1 = initialLogin.get("refreshToken").asString();
        assertProfileStateless(
                "Bearer", accessToken1, memberId, "lifecycle@blog.com", "수명주기1", rawPassword);

        MvcResult refreshResult =
                mockMvc.perform(
                                post("/api/v1/auth/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new RefreshTokenRequest(refreshToken1))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andExpect(jsonPath("$.expiresInSeconds").value(1800))
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshTokenExpiresInSeconds").value(1_209_600))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(refreshResult.getRequest().getSession(false)).isNull();

        JsonNode refreshedJson =
                objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        String accessToken2 = refreshedJson.get("accessToken").asString();
        String refreshToken2 = refreshedJson.get("refreshToken").asString();
        assertThat(refreshToken2).isNotEqualTo(refreshToken1);
        assertProfileStateless(
                "Bearer", accessToken2, memberId, "lifecycle@blog.com", "수명주기1", rawPassword);

        assertRefreshRejectedStateless(refreshToken1, AuthErrorCode.REUSED_REFRESH_TOKEN);
        assertRefreshRejectedStateless(refreshToken2, AuthErrorCode.REUSED_REFRESH_TOKEN);

        JsonNode reLogin = loginStateless("lifecycle@blog.com", rawPassword);
        String refreshToken3 = reLogin.get("refreshToken").asString();
        assertThat(refreshToken3).isNotEqualTo(refreshToken2);

        MvcResult logoutResult =
                mockMvc.perform(
                                post("/api/v1/auth/logout")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new LogoutRequest(refreshToken3))))
                        .andExpect(status().isNoContent())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(logoutResult.getRequest().getSession(false)).isNull();

        assertRefreshRejectedStateless(refreshToken3, AuthErrorCode.REUSED_REFRESH_TOKEN);
    }

    @Test
    void completesMultiDeviceProfileAndPasswordUpdateFlowWithoutSession() throws Exception {
        String oldPassword = "OldPassword1!";
        String newPassword = "NewPassword2@";
        long memberId = registerStateless("profile@blog.com", oldPassword, "초기닉네임1");

        JsonNode deviceALogin = loginStateless("profile@blog.com", oldPassword);
        JsonNode deviceBLogin = loginStateless("profile@blog.com", oldPassword);
        String deviceAAccess = deviceALogin.get("accessToken").asString();
        String deviceARefresh = deviceALogin.get("refreshToken").asString();
        String deviceBRefresh = deviceBLogin.get("refreshToken").asString();

        MvcResult nicknameResult =
                mockMvc.perform(
                                patch("/api/v1/members/me/nickname")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + deviceAAccess)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new ChangeNicknameRequest("변경닉네임2"))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(memberId))
                        .andExpect(jsonPath("$.email").value("profile@blog.com"))
                        .andExpect(jsonPath("$.nickname").value("변경닉네임2"))
                        .andExpect(jsonPath("$.rawPassword").doesNotExist())
                        .andExpect(jsonPath("$.passwordHash").doesNotExist())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(nicknameResult.getRequest().getSession(false)).isNull();
        assertThat(nicknameResult.getResponse().getContentAsString()).doesNotContain(oldPassword);

        assertProfileStateless(
                "Bearer", deviceAAccess, memberId, "profile@blog.com", "변경닉네임2", oldPassword);

        MvcResult passwordResult =
                mockMvc.perform(
                                patch("/api/v1/members/me/password")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + deviceAAccess)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new ChangePasswordRequest(
                                                                oldPassword, newPassword))))
                        .andExpect(status().isNoContent())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(passwordResult.getRequest().getSession(false)).isNull();

        assertRefreshRejectedStateless(deviceARefresh, AuthErrorCode.REUSED_REFRESH_TOKEN);
        assertRefreshRejectedStateless(deviceBRefresh, AuthErrorCode.REUSED_REFRESH_TOKEN);

        MvcResult oldLoginFailure =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new LoginRequest(
                                                                "profile@blog.com", oldPassword))))
                        .andExpect(status().isUnauthorized())
                        .andExpect(
                                jsonPath("$.code").value(AuthErrorCode.INVALID_CREDENTIALS.name()))
                        .andExpect(content().string(not(containsString(oldPassword))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(oldLoginFailure.getRequest().getSession(false)).isNull();

        JsonNode newLogin = loginStateless("profile@blog.com", newPassword);
        assertProfileStateless(
                "Bearer",
                newLogin.get("accessToken").asString(),
                memberId,
                "profile@blog.com",
                "변경닉네임2",
                newPassword);
    }

    @Test
    void completesMultiDeviceWithdrawalAccessBlockingAndReRegistrationFlowWithoutSession()
            throws Exception {
        String email = "withdraw.e2e@blog.com";
        String initialPassword = "StrongPassword1!";
        String reRegisteredPassword = "NewPassword2@";
        String nickname = "탈퇴이투이1";

        long originalMemberId = registerStateless(email, initialPassword, nickname);
        JsonNode deviceALogin = loginStateless(email, initialPassword);
        JsonNode deviceBLogin = loginStateless(email, initialPassword);
        String deviceAAccess = deviceALogin.get("accessToken").asString();
        String deviceARefresh = deviceALogin.get("refreshToken").asString();
        String deviceBRefresh = deviceBLogin.get("refreshToken").asString();

        MvcResult withdrawResult =
                mockMvc.perform(
                                delete("/api/v1/members/me")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + deviceAAccess)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new WithdrawMemberRequest(
                                                                initialPassword))))
                        .andExpect(status().isNoContent())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(withdrawResult.getRequest().getSession(false)).isNull();

        assertRefreshRejectedStateless(deviceARefresh, AuthErrorCode.REUSED_REFRESH_TOKEN);
        assertRefreshRejectedStateless(deviceBRefresh, AuthErrorCode.REUSED_REFRESH_TOKEN);

        MvcResult blockedLogin =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new LoginRequest(email, initialPassword))))
                        .andExpect(status().isUnauthorized())
                        .andExpect(
                                jsonPath("$.code").value(AuthErrorCode.INVALID_CREDENTIALS.name()))
                        .andExpect(content().string(not(containsString(initialPassword))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(blockedLogin.getRequest().getSession(false)).isNull();

        MvcResult blockedMe =
                mockMvc.perform(
                                get("/api/v1/members/me")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + deviceAAccess))
                        .andExpect(status().isNotFound())
                        .andExpect(
                                jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(blockedMe.getRequest().getSession(false)).isNull();

        long reRegisteredMemberId = registerStateless(email, reRegisteredPassword, nickname);
        assertThat(reRegisteredMemberId).isNotEqualTo(originalMemberId);

        JsonNode reRegisteredLogin = loginStateless(email, reRegisteredPassword);
        assertProfileStateless(
                "Bearer",
                reRegisteredLogin.get("accessToken").asString(),
                reRegisteredMemberId,
                email,
                nickname,
                reRegisteredPassword);
    }

    private long registerStateless(String email, String rawPassword, String nickname)
            throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/members")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new RegisterMemberRequest(
                                                                email, rawPassword, nickname))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.id").isNumber())
                        .andExpect(jsonPath("$.rawPassword").doesNotExist())
                        .andExpect(jsonPath("$.passwordHash").doesNotExist())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private JsonNode loginStateless(String email, String rawPassword) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new LoginRequest(email, rawPassword))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andExpect(jsonPath("$.expiresInSeconds").value(1800))
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshTokenExpiresInSeconds").value(1_209_600))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain(rawPassword);
        return objectMapper.readTree(body);
    }

    private void assertProfileStateless(
            String tokenType,
            String accessToken,
            long memberId,
            String expectedEmail,
            String expectedNickname,
            String rawPassword)
            throws Exception {
        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/members/me")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                tokenType + " " + accessToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(memberId))
                        .andExpect(jsonPath("$.email").value(expectedEmail))
                        .andExpect(jsonPath("$.nickname").value(expectedNickname))
                        .andExpect(jsonPath("$.rawPassword").doesNotExist())
                        .andExpect(jsonPath("$.passwordHash").doesNotExist())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        assertThat(result.getResponse().getContentAsString()).doesNotContain(rawPassword);
    }

    private void assertRefreshRejectedStateless(
            String refreshToken, AuthErrorCode expectedErrorCode) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new RefreshTokenRequest(refreshToken))))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value(expectedErrorCode.name()))
                        .andExpect(jsonPath("$.timestamp").isNotEmpty())
                        .andExpect(content().string(not(containsString(refreshToken))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
    }
}
