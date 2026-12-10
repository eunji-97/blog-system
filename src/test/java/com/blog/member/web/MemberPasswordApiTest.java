package com.blog.member.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.auth.web.request.LoginRequest;
import com.blog.auth.web.request.RefreshTokenRequest;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.ChangePasswordRequest;
import com.blog.member.web.request.RegisterMemberRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class MemberPasswordApiTest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Autowired
    MemberPasswordApiTest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            MemberRepository memberRepository,
            RefreshTokenRepository refreshTokenRepository,
            JwtTokenProvider jwtTokenProvider) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void masksBothPasswordsInChangePasswordRequestToString() {
        ChangePasswordRequest request = new ChangePasswordRequest("OldPass1!", "NewPass2@");

        assertThat(request.toString())
                .isEqualTo("ChangePasswordRequest[currentRawPassword=****, newRawPassword=****]")
                .doesNotContain("OldPass1!")
                .doesNotContain("NewPass2@");
    }

    @Test
    void changesPasswordAndRevokesAllDevicesRefreshTokensAtomically() throws Exception {
        registerAndLoad("member@blog.com", "OldPass1!", "블로거1");
        JsonNode deviceALogin = login("member@blog.com", "OldPass1!");
        JsonNode deviceBLogin = login("member@blog.com", "OldPass1!");
        String accessToken = deviceALogin.get("accessToken").asString();
        String deviceARefresh = deviceALogin.get("refreshToken").asString();
        String deviceBRefresh = deviceBLogin.get("refreshToken").asString();

        mockMvc.perform(
                        patch("/api/v1/members/me/password")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangePasswordRequest(
                                                        "OldPass1!", "NewPass2@"))))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new LoginRequest("member@blog.com", "OldPass1!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.INVALID_CREDENTIALS.name()));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new LoginRequest("member@blog.com", "NewPass2@"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest(deviceARefresh))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.REUSED_REFRESH_TOKEN.name()));

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest(deviceBRefresh))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.REUSED_REFRESH_TOKEN.name()));
    }

    @Test
    void rejectsMismatchedCurrentPasswordWith400WithoutRevokingRefreshTokens() throws Exception {
        registerAndLoad("member@blog.com", "OldPass1!", "블로거1");
        JsonNode loginJson = login("member@blog.com", "OldPass1!");
        String accessToken = loginJson.get("accessToken").asString();
        String refreshToken = loginJson.get("refreshToken").asString();

        mockMvc.perform(
                        patch("/api/v1/members/me/password")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangePasswordRequest(
                                                        "WrongPass1!", "NewPass2@"))))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.code").value(MemberErrorCode.INVALID_CURRENT_PASSWORD.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString("WrongPass1!"))))
                .andExpect(content().string(not(containsString("NewPass2@"))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsSameAsCurrentPasswordWith400WithoutRevokingRefreshTokens() throws Exception {
        registerAndLoad("member@blog.com", "OldPass1!", "블로거1");
        JsonNode loginJson = login("member@blog.com", "OldPass1!");
        String accessToken = loginJson.get("accessToken").asString();
        String refreshToken = loginJson.get("refreshToken").asString();

        mockMvc.perform(
                        patch("/api/v1/members/me/password")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangePasswordRequest(
                                                        "OldPass1!", "OldPass1!"))))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.code").value(MemberErrorCode.SAME_AS_CURRENT_PASSWORD.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString("OldPass1!"))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Abcde1!", "abcdef1!", "ABCDEF1!", "Abcdefg!", "Abcdef12"})
    void rejectsInvalidNewPasswordWith400WithoutExposingIt(String invalidNewPassword)
            throws Exception {
        Member member = registerAndLoad("member@blog.com", "OldPass1!", "블로거1");
        String accessToken = jwtTokenProvider.createAccessToken(member.getId());

        mockMvc.perform(
                        patch("/api/v1/members/me/password")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangePasswordRequest(
                                                        "OldPass1!", invalidNewPassword))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString(invalidNewPassword))))
                .andExpect(content().string(not(containsString("OldPass1!"))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @ParameterizedTest
    @CsvSource({"'', 'NewPass2@'", "'   ', 'NewPass2@'", "'OldPass1!', ''", "'OldPass1!', '   '"})
    void rejectsBlankPasswordFieldsWith400(String currentPassword, String newPassword)
            throws Exception {
        Member member = registerAndLoad("member@blog.com", "OldPass1!", "블로거1");
        String accessToken = jwtTokenProvider.createAccessToken(member.getId());

        mockMvc.perform(
                        patch("/api/v1/members/me/password")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangePasswordRequest(
                                                        currentPassword, newPassword))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsUnauthenticatedWith401AndMissingMemberWith404() throws Exception {
        mockMvc.perform(
                        patch("/api/v1/members/me/password")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangePasswordRequest(
                                                        "OldPass1!", "NewPass2@"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        String missingMemberToken = jwtTokenProvider.createAccessToken(999999L);
        mockMvc.perform(
                        patch("/api/v1/members/me/password")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + missingMemberToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangePasswordRequest(
                                                        "OldPass1!", "NewPass2@"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    private Member registerAndLoad(String email, String rawPassword, String nickname)
            throws Exception {
        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RegisterMemberRequest(
                                                        email, rawPassword, nickname))))
                .andExpect(status().isCreated());
        return memberRepository.findByEmail(new Email(email)).orElseThrow();
    }

    private JsonNode login(String email, String rawPassword) throws Exception {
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
        return objectMapper.readTree(body);
    }
}
