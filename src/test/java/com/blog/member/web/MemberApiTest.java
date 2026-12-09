package com.blog.member.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class MemberApiTest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    @Autowired
    MemberApiTest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            MemberRepository memberRepository,
            PasswordEncoder passwordEncoder) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @BeforeEach
    void setUp() {
        memberRepository.deleteAll();
    }

    @Test
    void masksRawPasswordInRegisterMemberRequestToString() {
        RegisterMemberRequest request =
                new RegisterMemberRequest("member@blog.com", "Strong1!", "블로거1");

        assertThat(request.toString())
                .contains("member@blog.com")
                .contains("rawPassword=****")
                .doesNotContain("Strong1!");
    }

    @Test
    void registersMemberAndReturns201WithNormalizedEmailWithoutExposingPassword() throws Exception {
        String rawPassword = "StrongPassword1!";
        RegisterMemberRequest request =
                new RegisterMemberRequest("  Member.One@Blog.COM  ", rawPassword, "블로거1");

        String responseBody =
                mockMvc.perform(
                                post("/api/v1/members")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.id").isNumber())
                        .andExpect(jsonPath("$.email").value("member.one@blog.com"))
                        .andExpect(jsonPath("$.nickname").value("블로거1"))
                        .andExpect(jsonPath("$.rawPassword").doesNotExist())
                        .andExpect(jsonPath("$.passwordHash").doesNotExist())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        Member stored =
                memberRepository.findByEmail(new Email("member.one@blog.com")).orElseThrow();
        String storedHash = stored.getPasswordHash().value();
        assertThat(storedHash).isNotEqualTo(rawPassword);
        assertThat(passwordEncoder.matches(rawPassword, storedHash)).isTrue();
        assertThat(responseBody).doesNotContain(rawPassword).doesNotContain(storedHash);
    }

    @Test
    void rejectsDuplicateNormalizedEmailWith409() throws Exception {
        registerMember("member@blog.com", "Strong1!", "블로거1");
        RegisterMemberRequest duplicate =
                new RegisterMemberRequest("  MEMBER@BLOG.COM  ", "Strong1!", "블로거2");

        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.DUPLICATE_EMAIL.name()))
                .andExpect(jsonPath("$.message").value("이미 등록된 이메일입니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void rejectsDuplicateNicknameWith409() throws Exception {
        registerMember("one@blog.com", "Strong1!", "블로거1");
        RegisterMemberRequest duplicate =
                new RegisterMemberRequest("two@blog.com", "Strong1!", "블로거1");

        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.DUPLICATE_NICKNAME.name()))
                .andExpect(jsonPath("$.message").value("이미 등록된 닉네임입니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "invalid-email", "member@localhost"})
    void rejectsInvalidEmailWith400(String invalidEmail) throws Exception {
        RegisterMemberRequest request = new RegisterMemberRequest(invalidEmail, "Strong1!", "블로거1");

        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void rejectsEmailExceeding254CharactersWith400() throws Exception {
        String tooLongEmail = "a".repeat(246) + "@blog.com";
        RegisterMemberRequest request = new RegisterMemberRequest(tooLongEmail, "Strong1!", "블로거1");

        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.INVALID_EMAIL.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Abcde1!", // 7 chars
                "abcdef1!", // missing uppercase
                "ABCDEF1!", // missing lowercase
                "Abcdefg!", // missing digit
                "Abcdef12" // missing special char
            })
    void rejectsInvalidRawPasswordWith400WithoutExposingIt(String invalidPassword)
            throws Exception {
        RegisterMemberRequest request =
                new RegisterMemberRequest("member@blog.com", invalidPassword, "블로거1");

        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString(invalidPassword))));
    }

    @Test
    void rejectsRawPasswordExceeding72CharactersWith400() throws Exception {
        String tooLongPassword = "Aa1!" + "a".repeat(69);
        RegisterMemberRequest request =
                new RegisterMemberRequest("member@blog.com", tooLongPassword, "블로거1");

        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString(tooLongPassword))));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "가",
                "가나다라마바사아자차카타파하1234567", // 21 chars
                "한글a",
                "한 글",
                "한글!",
                "ㅋㅋ12"
            })
    void rejectsInvalidNicknameWith400(String invalidNickname) throws Exception {
        RegisterMemberRequest request =
                new RegisterMemberRequest("member@blog.com", "Strong1!", invalidNickname);

        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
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
