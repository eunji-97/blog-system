package com.blog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.web.request.LoginRequest;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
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

    @Autowired
    MemberAuthFlowE2ETest(
            MockMvc mockMvc, ObjectMapper objectMapper, MemberRepository memberRepository) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.memberRepository = memberRepository;
    }

    @BeforeEach
    void setUp() {
        memberRepository.deleteAll();
    }

    @Test
    void completesRegisterLoginAndProfileLookupWithoutCreatingHttpSession() throws Exception {
        String rawPassword = "StrongPassword1!";
        RegisterMemberRequest registerRequest =
                new RegisterMemberRequest("  E2E.Member@Blog.COM  ", rawPassword, "이투이1");

        MvcResult registerResult =
                mockMvc.perform(
                                post("/api/v1/members")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(registerRequest)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.id").isNumber())
                        .andExpect(jsonPath("$.email").value("e2e.member@blog.com"))
                        .andExpect(jsonPath("$.nickname").value("이투이1"))
                        .andExpect(jsonPath("$.rawPassword").doesNotExist())
                        .andExpect(jsonPath("$.passwordHash").doesNotExist())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();

        JsonNode registerJson =
                objectMapper.readTree(registerResult.getResponse().getContentAsString());
        long memberId = registerJson.get("id").asLong();

        LoginRequest loginRequest = new LoginRequest("  e2e.member@BLOG.com ", rawPassword);
        MvcResult loginResult =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(loginRequest)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andExpect(jsonPath("$.expiresInSeconds").value(1800))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();

        String loginBody = loginResult.getResponse().getContentAsString();
        assertThat(loginBody).doesNotContain(rawPassword);
        JsonNode loginJson = objectMapper.readTree(loginBody);
        String accessToken = loginJson.get("accessToken").asString();
        String tokenType = loginJson.get("tokenType").asString();

        MvcResult meResult =
                mockMvc.perform(
                                get("/api/v1/members/me")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                tokenType + " " + accessToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(memberId))
                        .andExpect(jsonPath("$.email").value("e2e.member@blog.com"))
                        .andExpect(jsonPath("$.nickname").value("이투이1"))
                        .andExpect(jsonPath("$.rawPassword").doesNotExist())
                        .andExpect(jsonPath("$.passwordHash").doesNotExist())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();

        assertThat(meResult.getResponse().getContentAsString()).doesNotContain(rawPassword);
        assertThat(registerResult.getRequest().getSession(false)).isNull();
        assertThat(loginResult.getRequest().getSession(false)).isNull();
        assertThat(meResult.getRequest().getSession(false)).isNull();
    }
}
