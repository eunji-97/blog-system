package com.blog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.blog.post.domain.PostErrorCode;
import com.blog.post.domain.PostVisibility;
import com.blog.post.infrastructure.PostRepository;
import com.blog.post.web.request.CreatePostRequest;
import com.blog.post.web.request.UpdatePostRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class BlogPostFlowE2ETest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PostRepository postRepository;

    @Autowired
    BlogPostFlowE2ETest(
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
    void completesPostCrudVisibilityOwnershipAndAuthorWithdrawalFlowWithoutSession()
            throws Exception {
        String authorEmail = "author.e2e@blog.com";
        String authorPassword = "AuthorPassword1!";
        String otherEmail = "other.e2e@blog.com";
        String otherPassword = "OtherPassword1!";

        registerAndLogin(authorEmail, authorPassword, "작성자1");
        String authorToken = loginAndGetAccessToken(authorEmail, authorPassword);
        registerAndLogin(otherEmail, otherPassword, "구독자2");
        String otherToken = loginAndGetAccessToken(otherEmail, otherPassword);

        long publicPostId =
                createPostStateless(
                        authorToken, "공개 게시물", "공개 본문", PostVisibility.PUBLIC, authorEmail);
        long privatePostId =
                createPostStateless(
                        authorToken, "비공개 게시물", "비밀 본문", PostVisibility.PRIVATE, authorEmail);

        assertPublicListStateless(1, publicPostId, "작성자1", authorEmail);
        assertPrivatePostBlockedStateless(privatePostId, null);
        assertPrivatePostBlockedStateless(privatePostId, otherToken);

        MvcResult ownerPrivateRead =
                mockMvc.perform(
                                get("/api/v1/posts/{postId}", privatePostId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(privatePostId))
                        .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                        .andExpect(content().string(not(containsString(authorEmail))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(ownerPrivateRead.getRequest().getSession(false)).isNull();

        MvcResult myPostsAll =
                mockMvc.perform(
                                get("/api/v1/posts/me")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(2))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(myPostsAll.getRequest().getSession(false)).isNull();

        mockMvc.perform(
                        get("/api/v1/posts/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                                .param("visibility", "PRIVATE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(privatePostId));

        assertForbiddenMutationStateless(otherToken, publicPostId);

        MvcResult promoted =
                mockMvc.perform(
                                put("/api/v1/posts/{postId}", privatePostId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new UpdatePostRequest(
                                                                "공개로 전환된 글",
                                                                "공개 전환 본문",
                                                                PostVisibility.PUBLIC))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                        .andExpect(jsonPath("$.title").value("공개로 전환된 글"))
                        .andExpect(content().string(not(containsString(authorEmail))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(promoted.getRequest().getSession(false)).isNull();

        MvcResult deleted =
                mockMvc.perform(
                                delete("/api/v1/posts/{postId}", publicPostId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                        .andExpect(status().isNoContent())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(deleted.getRequest().getSession(false)).isNull();

        assertPrivatePostBlockedStateless(publicPostId, null);
        assertPublicListStateless(1, privatePostId, "작성자1", authorEmail);

        mockMvc.perform(
                        delete("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new WithdrawMemberRequest(authorPassword))))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        assertPublicListStateless(
                1, privatePostId, PostService.WITHDRAWN_AUTHOR_NICKNAME, authorEmail);

        MvcResult withdrawnAuthorDetail =
                mockMvc.perform(get("/api/v1/posts/{postId}", privatePostId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(privatePostId))
                        .andExpect(
                                jsonPath("$.authorNickname")
                                        .value(PostService.WITHDRAWN_AUTHOR_NICKNAME))
                        .andExpect(content().string(not(containsString(authorEmail))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(withdrawnAuthorDetail.getRequest().getSession(false)).isNull();

        mockMvc.perform(
                        post("/api/v1/posts")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CreatePostRequest(
                                                        "탈퇴 후 작성", "불가", PostVisibility.PUBLIC))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()));

        mockMvc.perform(
                        get("/api/v1/posts/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()));
    }

    private void registerAndLogin(String email, String password, String nickname) throws Exception {
        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RegisterMemberRequest(
                                                        email, password, nickname))))
                .andExpect(status().isCreated())
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    private String loginAndGetAccessToken(String email, String password) throws Exception {
        String body =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new LoginRequest(email, password))))
                        .andExpect(status().isOk())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asString();
    }

    private long createPostStateless(
            String accessToken,
            String title,
            String content,
            PostVisibility visibility,
            String forbiddenEmail)
            throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/posts")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreatePostRequest(
                                                                title, content, visibility))))
                        .andExpect(status().isCreated())
                        .andExpect(content().string(not(containsString(forbiddenEmail))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void assertPublicListStateless(
            int expectedTotal,
            long expectedFirstId,
            String expectedAuthorNickname,
            String forbiddenEmail)
            throws Exception {
        MvcResult result =
                mockMvc.perform(get("/api/v1/posts"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(expectedTotal))
                        .andExpect(jsonPath("$.items[0].id").value(expectedFirstId))
                        .andExpect(
                                jsonPath("$.items[0].authorNickname").value(expectedAuthorNickname))
                        .andExpect(jsonPath("$.items[0].content").doesNotExist())
                        .andExpect(content().string(not(containsString(forbiddenEmail))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    private void assertPrivatePostBlockedStateless(long postId, String optionalAccessToken)
            throws Exception {
        var requestBuilder = get("/api/v1/posts/{postId}", postId);
        if (optionalAccessToken != null) {
            requestBuilder =
                    requestBuilder.header(
                            HttpHeaders.AUTHORIZATION, "Bearer " + optionalAccessToken);
        }
        MvcResult result =
                mockMvc.perform(requestBuilder)
                        .andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    private void assertForbiddenMutationStateless(String otherToken, long postId) throws Exception {
        mockMvc.perform(
                        put("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdatePostRequest(
                                                        "타인 수정", "불가", PostVisibility.PUBLIC))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_ACCESS_DENIED.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        mockMvc.perform(
                        delete("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_ACCESS_DENIED.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }
}
