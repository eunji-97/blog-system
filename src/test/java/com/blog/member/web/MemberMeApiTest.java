package com.blog.member.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.infrastructure.JwtProperties;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class MemberMeApiTest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;

    @Autowired
    MemberMeApiTest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            MemberRepository memberRepository,
            JwtTokenProvider jwtTokenProvider,
            JwtProperties jwtProperties) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.memberRepository = memberRepository;
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtProperties = jwtProperties;
    }

    @BeforeEach
    void setUp() {
        memberRepository.deleteAll();
    }

    @Test
    void returnsAuthenticatedMemberProfileWithoutPasswordOrSession() throws Exception {
        String rawPassword = "StrongPassword1!";
        Member member = registerAndLoad("member@blog.com", rawPassword, "블로거1");
        String accessToken = jwtTokenProvider.createAccessToken(member.getId());

        String responseBody =
                mockMvc.perform(
                                get("/api/v1/members/me")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(member.getId()))
                        .andExpect(jsonPath("$.email").value("member@blog.com"))
                        .andExpect(jsonPath("$.nickname").value("블로거1"))
                        .andExpect(jsonPath("$.rawPassword").doesNotExist())
                        .andExpect(jsonPath("$.passwordHash").doesNotExist())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        assertThat(responseBody)
                .doesNotContain(rawPassword)
                .doesNotContain(member.getPasswordHash().value());
    }

    @Test
    void rejectsRequestWhenAuthorizationHeaderIsMissing() throws Exception {
        mockMvc.perform(get("/api/v1/members/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()))
                .andExpect(
                        jsonPath("$.message")
                                .value(AuthErrorCode.AUTHENTICATION_REQUIRED.getDefaultMessage()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsRequestWhenAuthorizationHeaderIsNotBearer() throws Exception {
        mockMvc.perform(get("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Basic abc123"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.INVALID_TOKEN.name()))
                .andExpect(
                        jsonPath("$.message")
                                .value(AuthErrorCode.INVALID_TOKEN.getDefaultMessage()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsRequestWhenAccessTokenIsTampered() throws Exception {
        Member member = registerAndLoad("member@blog.com", "Strong1!", "블로거1");
        String accessToken = jwtTokenProvider.createAccessToken(member.getId());
        String tampered = accessToken.substring(0, accessToken.length() - 2) + "xx";

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.INVALID_TOKEN.name()))
                .andExpect(
                        jsonPath("$.message")
                                .value(AuthErrorCode.INVALID_TOKEN.getDefaultMessage()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsRequestWhenAccessTokenIsExpired() throws Exception {
        Member member = registerAndLoad("member@blog.com", "Strong1!", "블로거1");
        Instant expiredAt = Instant.now().minusSeconds(60);
        String expiredToken =
                Jwts.builder()
                        .subject(String.valueOf(member.getId()))
                        .issuedAt(Date.from(expiredAt.minusSeconds(1800)))
                        .expiration(Date.from(expiredAt))
                        .signWith(
                                Keys.hmacShaKeyFor(
                                        jwtProperties.secret().getBytes(StandardCharsets.UTF_8)),
                                Jwts.SIG.HS256)
                        .compact();

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.EXPIRED_TOKEN.name()))
                .andExpect(
                        jsonPath("$.message")
                                .value(AuthErrorCode.EXPIRED_TOKEN.getDefaultMessage()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void returns404WhenAuthenticatedMemberNoLongerExists() throws Exception {
        String accessToken = jwtTokenProvider.createAccessToken(999999L);

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()))
                .andExpect(
                        jsonPath("$.message")
                                .value(MemberErrorCode.MEMBER_NOT_FOUND.getDefaultMessage()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    private Member registerAndLoad(String email, String rawPassword, String nickname)
            throws Exception {
        RegisterMemberRequest request = new RegisterMemberRequest(email, rawPassword, nickname);
        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
        return memberRepository.findByEmail(new Email(email)).orElseThrow();
    }
}
