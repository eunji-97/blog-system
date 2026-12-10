package com.blog.member.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.Nickname;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.ChangeNicknameRequest;
import com.blog.member.web.request.RegisterMemberRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class MemberProfileApiTest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Autowired
    MemberProfileApiTest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            MemberRepository memberRepository,
            JwtTokenProvider jwtTokenProvider) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.memberRepository = memberRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @BeforeEach
    void setUp() {
        memberRepository.deleteAll();
    }

    @Test
    void changesNicknameAndPersistsUpdatedValueWithoutSessionOrPasswordExposure() throws Exception {
        String rawPassword = "StrongPassword1!";
        Member member = registerAndLoad("member@blog.com", rawPassword, "기존닉네임1");
        String accessToken = jwtTokenProvider.createAccessToken(member.getId());

        String responseBody =
                mockMvc.perform(
                                patch("/api/v1/members/me/nickname")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new ChangeNicknameRequest("새닉네임2"))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(member.getId()))
                        .andExpect(jsonPath("$.email").value("member@blog.com"))
                        .andExpect(jsonPath("$.nickname").value("새닉네임2"))
                        .andExpect(jsonPath("$.rawPassword").doesNotExist())
                        .andExpect(jsonPath("$.passwordHash").doesNotExist())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        Member reloaded = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(reloaded.getNickname()).isEqualTo(new Nickname("새닉네임2"));
        assertThat(responseBody)
                .doesNotContain(rawPassword)
                .doesNotContain(reloaded.getPasswordHash().value());
    }

    @Test
    void allowsIdempotentNicknameUpdateWhenRequestedNicknameEqualsCurrentNickname()
            throws Exception {
        Member member = registerAndLoad("member@blog.com", "Strong1!", "그대로1");
        String accessToken = jwtTokenProvider.createAccessToken(member.getId());

        mockMvc.perform(
                        patch("/api/v1/members/me/nickname")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangeNicknameRequest("그대로1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(member.getId()))
                .andExpect(jsonPath("$.nickname").value("그대로1"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsDuplicateNicknameUsedByAnotherMemberWith409() throws Exception {
        Member first = registerAndLoad("one@blog.com", "Strong1!", "블로거1");
        registerAndLoad("two@blog.com", "Strong1!", "블로거2");
        String accessToken = jwtTokenProvider.createAccessToken(first.getId());

        mockMvc.perform(
                        patch("/api/v1/members/me/nickname")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangeNicknameRequest("블로거2"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.DUPLICATE_NICKNAME.name()))
                .andExpect(
                        jsonPath("$.message")
                                .value(MemberErrorCode.DUPLICATE_NICKNAME.getDefaultMessage()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        Member reloaded = memberRepository.findById(first.getId()).orElseThrow();
        assertThat(reloaded.getNickname()).isEqualTo(new Nickname("블로거1"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "   ",
                "가",
                "가나다라마바사아자차카타파하1234567", // 21 chars
                "한글a",
                "한 글",
                "한글!",
                "ㅋㅋ12"
            })
    void rejectsInvalidNicknameWith400(String invalidNickname) throws Exception {
        Member member = registerAndLoad("member@blog.com", "Strong1!", "블로거1");
        String accessToken = jwtTokenProvider.createAccessToken(member.getId());

        mockMvc.perform(
                        patch("/api/v1/members/me/nickname")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangeNicknameRequest(invalidNickname))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsUnauthenticatedNicknameChangeWith401AndMissingMemberWith404() throws Exception {
        mockMvc.perform(
                        patch("/api/v1/members/me/nickname")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangeNicknameRequest("새닉네임2"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        String missingMemberToken = jwtTokenProvider.createAccessToken(999999L);
        mockMvc.perform(
                        patch("/api/v1/members/me/nickname")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + missingMemberToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new ChangeNicknameRequest("새닉네임2"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()))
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
