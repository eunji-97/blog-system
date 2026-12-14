package com.blog.post.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import com.blog.member.web.request.WithdrawMemberRequest;
import com.blog.post.application.PostService;
import com.blog.post.domain.PostErrorCode;
import com.blog.post.domain.PostVisibility;
import com.blog.post.infrastructure.PostRepository;
import com.blog.post.web.request.CreatePostRequest;
import com.blog.support.TestImages;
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
class PostCreateAndReadApiTest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PostRepository postRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Autowired
    PostCreateAndReadApiTest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            MemberRepository memberRepository,
            RefreshTokenRepository refreshTokenRepository,
            PostRepository postRepository,
            JwtTokenProvider jwtTokenProvider) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.postRepository = postRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @BeforeEach
    void setUp() {
        postRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void createsPublicDefaultAndPrivatePostAndRejectsInvalidInputs() throws Exception {
        Member author = registerAndLoad("author@blog.com", "Strong1!", "작성자1");
        String token = jwtTokenProvider.createAccessToken(author.getId());

        mockMvc.perform(
                        post("/api/v1/posts")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CreatePostRequest("  첫 게시물  ", "본문 내용", null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value("첫 게시물"))
                .andExpect(jsonPath("$.content").value("본문 내용"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.authorId").value(author.getId()))
                .andExpect(jsonPath("$.authorNickname").value("작성자1"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(content().string(not(containsString("author@blog.com"))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/posts")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CreatePostRequest(
                                                        "비공개 글", "비밀 내용", PostVisibility.PRIVATE))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("PRIVATE"));

        mockMvc.perform(
                        post("/api/v1/posts")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"   \",\"content\":\"본문\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        post("/api/v1/posts")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\":\"제목\",\"content\":\"본문\",\"visibility\":\"SECRET\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnauthenticatedAndWithdrawnMemberWhenCreatingPost() throws Exception {
        mockMvc.perform(
                        post("/api/v1/posts")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CreatePostRequest("제목", "본문", null))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()));

        Member author = registerAndLoad("withdrawn@blog.com", "Strong1!", "탈퇴작성자1");
        String token = jwtTokenProvider.createAccessToken(author.getId());
        mockMvc.perform(
                        delete("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new WithdrawMemberRequest("Strong1!"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        post("/api/v1/posts")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CreatePostRequest("제목", "본문", null))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()));
    }

    @Test
    void readsPublicPostWithoutAuthAndDisplaysWithdrawnAuthorLabel() throws Exception {
        Member author = registerAndLoad("author@blog.com", "Strong1!", "작성자1");
        String token = jwtTokenProvider.createAccessToken(author.getId());
        byte[] pngBytes = TestImages.validPng();
        String profileImageUrl =
                objectMapper
                        .readTree(
                                mockMvc.perform(
                                                multipart(
                                                                HttpMethod.PUT,
                                                                "/api/v1/members/me/profile-image")
                                                        .file(
                                                                new MockMultipartFile(
                                                                        "file",
                                                                        "a.png",
                                                                        "image/png",
                                                                        pngBytes))
                                                        .header(
                                                                HttpHeaders.AUTHORIZATION,
                                                                "Bearer " + token))
                                        .andExpect(status().isOk())
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsString())
                        .get("profileImageUrl")
                        .asString();
        long postId = createPost(token, "공개 글", "상세 본문", PostVisibility.PUBLIC);

        mockMvc.perform(get("/api/v1/posts/{postId}", postId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(postId))
                .andExpect(jsonPath("$.title").value("공개 글"))
                .andExpect(jsonPath("$.content").value("상세 본문"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.authorNickname").value("작성자1"))
                .andExpect(jsonPath("$.authorProfileImageUrl").value(profileImageUrl))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        delete("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new WithdrawMemberRequest("Strong1!"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/posts/{postId}", postId))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.authorNickname").value(PostService.WITHDRAWN_AUTHOR_NICKNAME))
                .andExpect(jsonPath("$.authorProfileImageUrl").value(nullValue()));

        mockMvc.perform(get("/api/v1/posts/{postId}", 999999L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));
    }

    @Test
    void readsPrivatePostOnlyForActiveOwnerAndHidesFromGuestOtherAndWithdrawnOwner()
            throws Exception {
        Member owner = registerAndLoad("owner@blog.com", "Strong1!", "소유자1");
        Member other = registerAndLoad("other@blog.com", "Strong1!", "타인2");
        String ownerToken = jwtTokenProvider.createAccessToken(owner.getId());
        String otherToken = jwtTokenProvider.createAccessToken(other.getId());
        long privatePostId = createPost(ownerToken, "비밀 글", "비공개 본문", PostVisibility.PRIVATE);

        mockMvc.perform(
                        get("/api/v1/posts/{postId}", privatePostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(privatePostId))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.content").value("비공개 본문"));

        mockMvc.perform(get("/api/v1/posts/{postId}", privatePostId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));

        mockMvc.perform(
                        get("/api/v1/posts/{postId}", privatePostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));

        mockMvc.perform(
                        delete("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new WithdrawMemberRequest("Strong1!"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        get("/api/v1/posts/{postId}", privatePostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));
    }

    @Test
    void listsOnlyActivePublicPostsWithPaginationAndValidatesQueryParameters() throws Exception {
        Member author = registerAndLoad("author@blog.com", "Strong1!", "작성자1");
        String token = jwtTokenProvider.createAccessToken(author.getId());
        long firstPublicId = createPost(token, "공개 글 1", "본문 1", PostVisibility.PUBLIC);
        createPost(token, "비공개 글", "비밀 본문", PostVisibility.PRIVATE);
        long secondPublicId = createPost(token, "공개 글 2", "본문 2", PostVisibility.PUBLIC);

        mockMvc.perform(get("/api/v1/posts").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(secondPublicId))
                .andExpect(jsonPath("$.items[0].title").value("공개 글 2"))
                .andExpect(jsonPath("$.items[0].visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.items[0].content").doesNotExist())
                .andExpect(jsonPath("$.items[0].authorNickname").value("작성자1"))
                .andExpect(jsonPath("$.items[0].authorProfileImageUrl").value(nullValue()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get("/api/v1/posts").param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(firstPublicId))
                .andExpect(jsonPath("$.hasNext").value(false));

        mockMvc.perform(get("/api/v1/posts").param("page", "-1").param("size", "20"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(PostErrorCode.INVALID_PAGE_REQUEST.name()));

        mockMvc.perform(get("/api/v1/posts").param("page", "0").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(PostErrorCode.INVALID_PAGE_REQUEST.name()));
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

    private long createPost(
            String accessToken, String title, String content, PostVisibility visibility)
            throws Exception {
        String body =
                mockMvc.perform(
                                post("/api/v1/posts")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreatePostRequest(
                                                                title, content, visibility))))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }
}
