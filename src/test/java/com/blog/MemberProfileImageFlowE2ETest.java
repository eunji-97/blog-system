package com.blog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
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

import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.auth.web.request.LoginRequest;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import com.blog.member.web.request.WithdrawMemberRequest;
import com.blog.post.application.PostService;
import com.blog.post.domain.PostVisibility;
import com.blog.post.infrastructure.PostRepository;
import com.blog.post.web.request.CreatePostRequest;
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
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class MemberProfileImageFlowE2ETest {

    private static final byte[] PNG_BYTES = {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x11, 0x22
    };
    private static final byte[] JPEG_BYTES = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x33};

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PostRepository postRepository;

    @Autowired
    MemberProfileImageFlowE2ETest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            MemberRepository memberRepository,
            RefreshTokenRepository refreshTokenRepository,
            PostRepository postRepository) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.postRepository = postRepository;
    }

    @BeforeEach
    void setUp() {
        postRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void completesProfileImageUploadPostDisplayReplacementAndWithdrawalCleanupWithoutSession()
            throws Exception {
        String email = "photo.e2e@blog.com";
        String password = "PhotoPassword1!";

        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RegisterMemberRequest(
                                                        email, password, "포토이투이1"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.profileImageUrl").value(nullValue()))
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        String accessToken = loginAndGetAccessToken(email, password);
        String firstImageUrl =
                uploadProfileImageStateless(accessToken, "first.png", "image/png", PNG_BYTES);

        assertPublicImageStateless(firstImageUrl, MediaType.IMAGE_PNG, PNG_BYTES);

        long postId = createPublicPostStateless(accessToken, "사진 있는 글", "본문 내용", firstImageUrl);
        assertPublicPostAuthorImageStateless(postId, "포토이투이1", firstImageUrl, email);

        String secondImageUrl =
                uploadProfileImageStateless(accessToken, "second.jpg", "image/jpeg", JPEG_BYTES);
        assertThat(secondImageUrl).isNotEqualTo(firstImageUrl).endsWith(".jpg");

        mockMvc.perform(get(firstImageUrl))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.PROFILE_IMAGE_NOT_FOUND.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
        assertPublicImageStateless(secondImageUrl, MediaType.IMAGE_JPEG, JPEG_BYTES);
        assertPublicPostAuthorImageStateless(postId, "포토이투이1", secondImageUrl, email);

        MvcResult withdrawResult =
                mockMvc.perform(
                                delete("/api/v1/members/me")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new WithdrawMemberRequest(password))))
                        .andExpect(status().isNoContent())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(withdrawResult.getRequest().getSession(false)).isNull();

        mockMvc.perform(get(secondImageUrl))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.PROFILE_IMAGE_NOT_FOUND.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
        assertPublicPostAuthorImageStateless(
                postId, PostService.WITHDRAWN_AUTHOR_NICKNAME, null, email);
    }

    private String loginAndGetAccessToken(String email, String password) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new LoginRequest(email, password))))
                        .andExpect(status().isOk())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asString();
    }

    private String uploadProfileImageStateless(
            String token, String filename, String contentType, byte[] bytes) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", filename, contentType, bytes);
        MvcResult result =
                mockMvc.perform(
                                multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                        .file(file)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.profileImageUrl").isNotEmpty())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("profileImageUrl")
                .asString();
    }

    private void assertPublicImageStateless(
            String imageUrl, MediaType expectedMediaType, byte[] expectedBytes) throws Exception {
        MvcResult result =
                mockMvc.perform(get(imageUrl))
                        .andExpect(status().isOk())
                        .andExpect(content().contentType(expectedMediaType))
                        .andExpect(
                                header().string(
                                                HttpHeaders.CACHE_CONTROL,
                                                containsString("public")))
                        .andExpect(
                                header().string(
                                                HttpHeaders.CACHE_CONTROL,
                                                containsString("immutable")))
                        .andExpect(
                                header().string(
                                                HttpHeaders.CACHE_CONTROL,
                                                containsString("max-age=31536000")))
                        .andExpect(content().bytes(expectedBytes))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    private long createPublicPostStateless(
            String token, String title, String content, String expectedImageUrl) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/posts")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreatePostRequest(
                                                                title,
                                                                content,
                                                                PostVisibility.PUBLIC))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.authorProfileImageUrl").value(expectedImageUrl))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void assertPublicPostAuthorImageStateless(
            long postId, String expectedNickname, String expectedImageUrl, String forbiddenEmail)
            throws Exception {
        var imageMatcher =
                expectedImageUrl == null ? nullValue() : containsString(expectedImageUrl);
        MvcResult detailResult =
                mockMvc.perform(get("/api/v1/posts/{postId}", postId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.authorNickname").value(expectedNickname))
                        .andExpect(jsonPath("$.authorProfileImageUrl").value(imageMatcher))
                        .andExpect(content().string(not(containsString(forbiddenEmail))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(detailResult.getRequest().getSession(false)).isNull();

        MvcResult listResult =
                mockMvc.perform(get("/api/v1/posts"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.items[0].id").value(postId))
                        .andExpect(jsonPath("$.items[0].authorNickname").value(expectedNickname))
                        .andExpect(jsonPath("$.items[0].authorProfileImageUrl").value(imageMatcher))
                        .andExpect(content().string(not(containsString(forbiddenEmail))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(listResult.getRequest().getSession(false)).isNull();
    }
}
