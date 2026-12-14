package com.blog.member.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.ProfileImageKey;
import com.blog.member.domain.ProfileImageType;
import com.blog.member.domain.ProfileImageValidator;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import com.blog.member.web.request.WithdrawMemberRequest;
import com.blog.support.TestImages;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ProfileImageApiTest {

    private static final byte[] PNG_BYTES = TestImages.validPng();
    private static final byte[] JPEG_BYTES = TestImages.validJpeg();
    private static final byte[] WEBP_BYTES = TestImages.validWebp();

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Autowired
    ProfileImageApiTest(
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
    void uploadsServesReplacesAndDeletesProfileImageWithImmutableCacheHeaders() throws Exception {
        Member member = registerAndLoad("photo@blog.com", "Strong1!", "사진회원1");
        String token = jwtTokenProvider.createAccessToken(member.getId());

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value(nullValue()));

        String firstUrl = uploadProfileImage(token, "avatar.png", "image/png", PNG_BYTES);
        assertThat(firstUrl).startsWith("/api/v1/profile-images/").endsWith(".png");

        mockMvc.perform(get(firstUrl))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("public")))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("immutable")))
                .andExpect(
                        header().string(
                                        HttpHeaders.CACHE_CONTROL,
                                        containsString("max-age=31536000")))
                .andExpect(content().bytes(PNG_BYTES))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        String secondUrl = uploadProfileImage(token, "new.jpg", "image/jpeg", JPEG_BYTES);
        assertThat(secondUrl).isNotEqualTo(firstUrl).endsWith(".jpg");

        mockMvc.perform(get(firstUrl))
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.code").value(MemberErrorCode.PROFILE_IMAGE_NOT_FOUND.name()));
        mockMvc.perform(get(secondUrl))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(JPEG_BYTES));

        mockMvc.perform(
                        delete("/api/v1/members/me/profile-image")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get(secondUrl)).andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value(nullValue()));

        mockMvc.perform(
                        delete("/api/v1/members/me/profile-image")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void deletesStoredProfileImageAfterMemberWithdrawal() throws Exception {
        Member member = registerAndLoad("withdraw.photo@blog.com", "Strong1!", "탈퇴사진1");
        String token = jwtTokenProvider.createAccessToken(member.getId());
        String webpUrl = uploadProfileImage(token, "pic.webp", "image/webp", WEBP_BYTES);

        mockMvc.perform(get(webpUrl))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/webp"))
                .andExpect(content().bytes(WEBP_BYTES));

        mockMvc.perform(
                        delete("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new WithdrawMemberRequest("Strong1!"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(webpUrl))
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.code").value(MemberErrorCode.PROFILE_IMAGE_NOT_FOUND.name()));
    }

    @Test
    void rejectsForgedEmptyMissingPartOversizedAndInvalidImageRequests() throws Exception {
        Member member = registerAndLoad("validate.photo@blog.com", "Strong1!", "검증사진1");
        String token = jwtTokenProvider.createAccessToken(member.getId());

        MockMultipartFile forged =
                new MockMultipartFile(
                        "file",
                        "evil.png",
                        "image/png",
                        "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(
                        multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                .file(forged)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.INVALID_PROFILE_IMAGE.name()));

        MockMultipartFile mismatched =
                new MockMultipartFile("file", "a.jpg", "image/jpeg", PNG_BYTES);
        mockMvc.perform(
                        multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                .file(mismatched)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.INVALID_PROFILE_IMAGE.name()));

        MockMultipartFile corruptedPng =
                new MockMultipartFile(
                        "file",
                        "corrupt.png",
                        "image/png",
                        new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01});
        mockMvc.perform(
                        multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                .file(corruptedPng)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.INVALID_PROFILE_IMAGE.name()));

        MockMultipartFile pixelBomb =
                new MockMultipartFile(
                        "file",
                        "bomb.png",
                        "image/png",
                        TestImages.pngWithPatchedDimensions(50_000, 50_000));
        mockMvc.perform(
                        multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                .file(pixelBomb)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.INVALID_PROFILE_IMAGE.name()));

        MockMultipartFile empty =
                new MockMultipartFile("file", "empty.png", "image/png", new byte[0]);
        mockMvc.perform(
                        multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                .file(empty)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());

        byte[] oversized = new byte[ProfileImageValidator.MAX_SIZE_BYTES + 1];
        System.arraycopy(PNG_BYTES, 0, oversized, 0, PNG_BYTES.length);
        MockMultipartFile tooBig = new MockMultipartFile("file", "big.png", "image/png", oversized);
        mockMvc.perform(
                        multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                .file(tooBig)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isContentTooLarge())
                .andExpect(
                        jsonPath("$.code").value(MemberErrorCode.PROFILE_IMAGE_TOO_LARGE.name()));

        mockMvc.perform(get("/api/v1/profile-images/not-a-valid-key.png"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.INVALID_PROFILE_IMAGE.name()));

        String missingFileName = ProfileImageKey.generate(ProfileImageType.PNG).value();
        mockMvc.perform(get("/api/v1/profile-images/{fileName}", missingFileName))
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.code").value(MemberErrorCode.PROFILE_IMAGE_NOT_FOUND.name()));
    }

    @Test
    void rejectsUnauthenticatedAndMissingMemberOnUploadAndDelete() throws Exception {
        MockMultipartFile validPng =
                new MockMultipartFile("file", "avatar.png", "image/png", PNG_BYTES);
        mockMvc.perform(
                        multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                .file(validPng))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()));

        mockMvc.perform(delete("/api/v1/members/me/profile-image"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()));

        String missingToken = jwtTokenProvider.createAccessToken(999999L);
        mockMvc.perform(
                        multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                .file(validPng)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + missingToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()));

        mockMvc.perform(
                        delete("/api/v1/members/me/profile-image")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + missingToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()));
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
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.profileImageUrl").value(nullValue()));
        return memberRepository.findByEmail(new Email(email)).orElseThrow();
    }

    private String uploadProfileImage(
            String token, String filename, String contentType, byte[] bytes) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", filename, contentType, bytes);
        String body =
                mockMvc.perform(
                                multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                        .file(file)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.profileImageUrl").isNotEmpty())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return objectMapper.readTree(body).get("profileImageUrl").asString();
    }
}
