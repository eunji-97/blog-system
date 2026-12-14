package com.blog.comment.web;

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
import com.blog.comment.application.CommentService;
import com.blog.comment.domain.CommentErrorCode;
import com.blog.comment.infrastructure.CommentRepository;
import com.blog.comment.web.request.CommentCreateRequest;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import com.blog.member.web.request.WithdrawMemberRequest;
import com.blog.post.domain.PostErrorCode;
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
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class CommentCreateAndReadApiTest {

    private static final byte[] PNG_BYTES =
            new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final MemberRepository memberRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Autowired
    CommentCreateAndReadApiTest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            CommentRepository commentRepository,
            PostRepository postRepository,
            RefreshTokenRepository refreshTokenRepository,
            MemberRepository memberRepository,
            JwtTokenProvider jwtTokenProvider) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.commentRepository = commentRepository;
        this.postRepository = postRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.memberRepository = memberRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @BeforeEach
    void setUp() {
        commentRepository.deleteAll();
        postRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void createsParentAndReplyRejectsDepthTwoAndListsThreadedCommentsWithProfileImages()
            throws Exception {
        Member author = registerAndLoad("author@blog.com", "Strong1!", "작성자1");
        Member commenter = registerAndLoad("commenter@blog.com", "Strong1!", "댓글러2");
        String authorToken = jwtTokenProvider.createAccessToken(author.getId());
        String commenterToken = jwtTokenProvider.createAccessToken(commenter.getId());
        String authorImageUrl = uploadProfileImage(authorToken);

        Long postId = createPost(authorToken, "공개 글", "본문", PostVisibility.PUBLIC);

        String parentBody =
                mockMvc.perform(
                                post("/api/v1/posts/{postId}/comments", postId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CommentCreateRequest(
                                                                "  첫 번째 부모 댓글  ", null))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.postId").value(postId))
                        .andExpect(jsonPath("$.parentId").value(nullValue()))
                        .andExpect(jsonPath("$.authorId").value(author.getId()))
                        .andExpect(jsonPath("$.authorNickname").value("작성자1"))
                        .andExpect(jsonPath("$.authorProfileImageUrl").value(authorImageUrl))
                        .andExpect(jsonPath("$.content").value("첫 번째 부모 댓글"))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        Long parentId = objectMapper.readTree(parentBody).get("id").asLong();

        String replyBody =
                mockMvc.perform(
                                post("/api/v1/posts/{postId}/comments", postId)
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + commenterToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CommentCreateRequest(
                                                                "첫 번째 대댓글", parentId))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.postId").value(postId))
                        .andExpect(jsonPath("$.parentId").value(parentId))
                        .andExpect(jsonPath("$.authorId").value(commenter.getId()))
                        .andExpect(jsonPath("$.authorNickname").value("댓글러2"))
                        .andExpect(jsonPath("$.authorProfileImageUrl").value(nullValue()))
                        .andExpect(jsonPath("$.content").value("첫 번째 대댓글"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        Long replyId = objectMapper.readTree(replyBody).get("id").asLong();

        mockMvc.perform(
                        post("/api/v1/posts/{postId}/comments", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentCreateRequest("2뎁스 시도", replyId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_DEPTH_EXCEEDED.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        post("/api/v1/posts/{postId}/comments", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + commenterToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentCreateRequest("두 번째 부모 댓글", null))))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/v1/posts/{postId}/comments", postId)
                                .param("page", "0")
                                .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(parentId))
                .andExpect(jsonPath("$.items[0].authorNickname").value("작성자1"))
                .andExpect(jsonPath("$.items[0].authorProfileImageUrl").value(authorImageUrl))
                .andExpect(jsonPath("$.items[0].replies.length()").value(1))
                .andExpect(jsonPath("$.items[0].replies[0].id").value(replyId))
                .andExpect(jsonPath("$.items[0].replies[0].parentId").value(parentId))
                .andExpect(jsonPath("$.items[0].replies[0].authorNickname").value("댓글러2"))
                .andExpect(
                        jsonPath("$.items[0].replies[0].authorProfileImageUrl").value(nullValue()))
                .andExpect(content().string(not(containsString("author@blog.com"))))
                .andExpect(content().string(not(containsString("commenter@blog.com"))))
                .andExpect(content().string(not(containsString("password"))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void enforcesPrivatePostVisibilityValidationErrorsAndWithdrawnAuthorMasking() throws Exception {
        Member owner = registerAndLoad("owner@blog.com", "Strong1!", "소유자1");
        Member other = registerAndLoad("other@blog.com", "Strong1!", "타인2");
        String ownerToken = jwtTokenProvider.createAccessToken(owner.getId());
        String otherToken = jwtTokenProvider.createAccessToken(other.getId());

        Long publicPostId = createPost(ownerToken, "공개 글", "본문", PostVisibility.PUBLIC);
        Long privatePostId = createPost(ownerToken, "비공개 글", "비밀", PostVisibility.PRIVATE);

        mockMvc.perform(
                        post("/api/v1/posts/{postId}/comments", privatePostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentCreateRequest("타인 댓글", null))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));

        mockMvc.perform(
                        post("/api/v1/posts/{postId}/comments", privatePostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentCreateRequest("소유자 메모", null))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/posts/{postId}/comments", privatePostId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));

        mockMvc.perform(
                        get("/api/v1/posts/{postId}/comments", privatePostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));

        mockMvc.perform(
                        get("/api/v1/posts/{postId}/comments", privatePostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].content").value("소유자 메모"));

        mockMvc.perform(
                        post("/api/v1/posts/{postId}/comments", publicPostId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentCreateRequest("비로그인", null))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()));

        mockMvc.perform(
                        post("/api/v1/posts/{postId}/comments", publicPostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentCreateRequest("   ", null))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        get("/api/v1/posts/{postId}/comments", publicPostId)
                                .param("page", "-1")
                                .param("size", "20"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.INVALID_PAGE_REQUEST.name()));

        String otherCommentBody =
                mockMvc.perform(
                                post("/api/v1/posts/{postId}/comments", publicPostId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CommentCreateRequest("탈퇴 전 댓글", null))))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        Long otherCommentId = objectMapper.readTree(otherCommentBody).get("id").asLong();

        mockMvc.perform(
                        post("/api/v1/posts/{postId}/comments", privatePostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentCreateRequest(
                                                        "타 게시물 부모", otherCommentId))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_NOT_FOUND.name()));

        mockMvc.perform(
                        delete("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new WithdrawMemberRequest("Strong1!"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        post("/api/v1/posts/{postId}/comments", publicPostId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentCreateRequest("탈퇴 후 시도", null))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()));

        mockMvc.perform(get("/api/v1/posts/{postId}/comments", publicPostId))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.items[0].authorNickname")
                                .value(CommentService.WITHDRAWN_AUTHOR_NICKNAME))
                .andExpect(jsonPath("$.items[0].authorProfileImageUrl").value(nullValue()));
    }

    private Member registerAndLoad(String email, String password, String nickname)
            throws Exception {
        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RegisterMemberRequest(
                                                        email, password, nickname))))
                .andExpect(status().isCreated());
        return memberRepository.findByEmail(new Email(email)).orElseThrow();
    }

    private String uploadProfileImage(String token) throws Exception {
        MockMultipartFile file =
                new MockMultipartFile("file", "avatar.png", MediaType.IMAGE_PNG_VALUE, PNG_BYTES);
        String body =
                mockMvc.perform(
                                multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                        .file(file)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return objectMapper.readTree(body).get("profileImageUrl").asText();
    }

    private Long createPost(String token, String title, String content, PostVisibility visibility)
            throws Exception {
        String body =
                mockMvc.perform(
                                post("/api/v1/posts")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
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
