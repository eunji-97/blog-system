package com.blog.comment.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.infrastructure.JwtTokenProvider;
import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.comment.domain.CommentErrorCode;
import com.blog.comment.infrastructure.CommentRepository;
import com.blog.comment.web.request.CommentCreateRequest;
import com.blog.comment.web.request.CommentUpdateRequest;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import com.blog.member.web.request.WithdrawMemberRequest;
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
class CommentMutationApiTest {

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
    CommentMutationApiTest(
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
    void updatesOwnedCommentAndReplyAndRejectsUnauthorizedInvalidOrOtherMemberRequests()
            throws Exception {
        Member owner = registerAndLoad("owner@blog.com", "Strong1!", "소유자1");
        Member other = registerAndLoad("other@blog.com", "Strong1!", "타인2");
        String ownerToken = jwtTokenProvider.createAccessToken(owner.getId());
        String otherToken = jwtTokenProvider.createAccessToken(other.getId());
        String ownerImageUrl = uploadProfileImage(ownerToken);

        Long postId = createPost(ownerToken, "공개 글", "본문");
        Long parentId = createComment(ownerToken, postId, null, "원래 부모 댓글");
        Long replyId = createComment(otherToken, postId, parentId, "원래 대댓글");

        mockMvc.perform(
                        patch("/api/v1/comments/{commentId}", parentId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentUpdateRequest("  수정된 부모 댓글  "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(parentId))
                .andExpect(jsonPath("$.parentId").value(nullValue()))
                .andExpect(jsonPath("$.authorNickname").value("소유자1"))
                .andExpect(jsonPath("$.authorProfileImageUrl").value(ownerImageUrl))
                .andExpect(jsonPath("$.content").value("수정된 부모 댓글"))
                .andExpect(content().string(not(containsString("owner@blog.com"))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        patch("/api/v1/comments/{commentId}", replyId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentUpdateRequest("수정된 대댓글"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(replyId))
                .andExpect(jsonPath("$.parentId").value(parentId))
                .andExpect(jsonPath("$.content").value("수정된 대댓글"));

        mockMvc.perform(
                        patch("/api/v1/comments/{commentId}", parentId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentUpdateRequest("타인 수정"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_ACCESS_DENIED.name()));

        mockMvc.perform(
                        patch("/api/v1/comments/{commentId}", parentId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentUpdateRequest("   "))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        patch("/api/v1/comments/{commentId}", 999_999L)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentUpdateRequest("없는 댓글"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_NOT_FOUND.name()));

        mockMvc.perform(
                        patch("/api/v1/comments/{commentId}", parentId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentUpdateRequest("비인증"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()));
    }

    @Test
    void deletesSingleReplyAndCascadesParentDeletionAndPostDeletionToRemainingReplies()
            throws Exception {
        Member postOwner = registerAndLoad("owner@blog.com", "Strong1!", "소유자1");
        Member commenter = registerAndLoad("commenter@blog.com", "Strong1!", "댓글러2");
        String ownerToken = jwtTokenProvider.createAccessToken(postOwner.getId());
        String commenterToken = jwtTokenProvider.createAccessToken(commenter.getId());

        Long postId = createPost(ownerToken, "공개 글", "본문");
        Long parent1Id = createComment(ownerToken, postId, null, "부모 1");
        Long reply1aId = createComment(commenterToken, postId, parent1Id, "대댓글 1-1");
        Long reply1bId = createComment(commenterToken, postId, parent1Id, "대댓글 1-2");
        Long parent2Id = createComment(commenterToken, postId, null, "부모 2");

        mockMvc.perform(
                        delete("/api/v1/comments/{commentId}", reply1aId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_ACCESS_DENIED.name()));

        mockMvc.perform(
                        delete("/api/v1/comments/{commentId}", reply1aId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + commenterToken))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].id").value(parent1Id))
                .andExpect(jsonPath("$.items[0].replies.length()").value(1))
                .andExpect(jsonPath("$.items[0].replies[0].id").value(reply1bId));

        mockMvc.perform(
                        delete("/api/v1/comments/{commentId}", parent1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(parent2Id));

        mockMvc.perform(
                        patch("/api/v1/comments/{commentId}", reply1bId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + commenterToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentUpdateRequest("이미 삭제된 대댓글"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_NOT_FOUND.name()));

        mockMvc.perform(
                        delete("/api/v1/comments/{commentId}", reply1bId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + commenterToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_NOT_FOUND.name()));

        mockMvc.perform(
                        delete("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        delete("/api/v1/comments/{commentId}", parent2Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + commenterToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_NOT_FOUND.name()));

        mockMvc.perform(delete("/api/v1/comments/{commentId}", parent2Id))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()));

        mockMvc.perform(
                        delete("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + commenterToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new WithdrawMemberRequest("Strong1!"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        delete("/api/v1/comments/{commentId}", parent2Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + commenterToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MemberErrorCode.MEMBER_NOT_FOUND.name()));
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

    private Long createPost(String token, String title, String content) throws Exception {
        String body =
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
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    private Long createComment(String token, Long postId, Long parentId, String content)
            throws Exception {
        String body =
                mockMvc.perform(
                                post("/api/v1/posts/{postId}/comments", postId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CommentCreateRequest(
                                                                content, parentId))))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }
}
