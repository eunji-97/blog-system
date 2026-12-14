package com.blog;

import static org.assertj.core.api.Assertions.assertThat;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.auth.web.request.LoginRequest;
import com.blog.comment.application.CommentService;
import com.blog.comment.domain.CommentErrorCode;
import com.blog.comment.infrastructure.CommentRepository;
import com.blog.comment.web.request.CommentCreateRequest;
import com.blog.comment.web.request.CommentUpdateRequest;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.web.request.RegisterMemberRequest;
import com.blog.member.web.request.WithdrawMemberRequest;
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
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class CommentFlowE2ETest {

    private static final byte[] PNG_BYTES = TestImages.validPng();

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final MemberRepository memberRepository;

    @Autowired
    CommentFlowE2ETest(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            CommentRepository commentRepository,
            PostRepository postRepository,
            RefreshTokenRepository refreshTokenRepository,
            MemberRepository memberRepository) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.commentRepository = commentRepository;
        this.postRepository = postRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.memberRepository = memberRepository;
    }

    @BeforeEach
    void setUp() {
        commentRepository.deleteAll();
        postRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void completesCommentReplyCascadeDeleteWithdrawalAndPostDeleteFlowWithoutSession()
            throws Exception {
        String aliceEmail = "alice.comment@blog.com";
        String bobEmail = "bob.comment@blog.com";
        String password = "CommentPass1!";

        String aliceToken = registerAndLoginStateless(aliceEmail, password, "앨리스1");
        String bobToken = registerAndLoginStateless(bobEmail, password, "밥2");
        String aliceImageUrl = uploadProfileImageStateless(aliceToken);

        long postId = createPublicPostStateless(aliceToken, "댓글 테스트 글", "본문 내용");
        long parent1Id = createCommentStateless(aliceToken, postId, null, "앨리스 부모 댓글");
        long reply1Id = createCommentStateless(bobToken, postId, parent1Id, "밥 1뎁스 대댓글");

        mockMvc.perform(
                        post("/api/v1/posts/{postId}/comments", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentCreateRequest("2뎁스 시도", reply1Id))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_DEPTH_EXCEEDED.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        MvcResult listResult =
                mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(1))
                        .andExpect(jsonPath("$.items[0].id").value(parent1Id))
                        .andExpect(jsonPath("$.items[0].authorNickname").value("앨리스1"))
                        .andExpect(
                                jsonPath("$.items[0].authorProfileImageUrl").value(aliceImageUrl))
                        .andExpect(jsonPath("$.items[0].replies.length()").value(1))
                        .andExpect(jsonPath("$.items[0].replies[0].id").value(reply1Id))
                        .andExpect(jsonPath("$.items[0].replies[0].authorNickname").value("밥2"))
                        .andExpect(
                                jsonPath("$.items[0].replies[0].authorProfileImageUrl")
                                        .value(nullValue()))
                        .andExpect(content().string(not(containsString(aliceEmail))))
                        .andExpect(content().string(not(containsString(bobEmail))))
                        .andExpect(content().string(not(containsString(password))))
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                        .andReturn();
        assertThat(listResult.getRequest().getSession(false)).isNull();

        mockMvc.perform(
                        patch("/api/v1/comments/{commentId}", reply1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentUpdateRequest("밥 수정된 대댓글"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("밥 수정된 대댓글"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(
                        delete("/api/v1/comments/{commentId}", parent1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items").isEmpty());

        mockMvc.perform(
                        patch("/api/v1/comments/{commentId}", reply1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CommentUpdateRequest("연쇄 삭제된 대댓글"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_NOT_FOUND.name()));

        long parent2Id = createCommentStateless(bobToken, postId, null, "탈퇴 전 밥 댓글");
        long reply2Id = createCommentStateless(aliceToken, postId, parent2Id, "앨리스 답글");

        mockMvc.perform(
                        delete("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new WithdrawMemberRequest(password))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(parent2Id))
                .andExpect(
                        jsonPath("$.items[0].authorNickname")
                                .value(CommentService.WITHDRAWN_AUTHOR_NICKNAME))
                .andExpect(jsonPath("$.items[0].authorProfileImageUrl").value(nullValue()))
                .andExpect(jsonPath("$.items[0].replies[0].id").value(reply2Id))
                .andExpect(jsonPath("$.items[0].replies[0].authorNickname").value("앨리스1"))
                .andExpect(
                        jsonPath("$.items[0].replies[0].authorProfileImageUrl")
                                .value(aliceImageUrl))
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        mockMvc.perform(
                        delete("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));

        mockMvc.perform(
                        delete("/api/v1/comments/{commentId}", reply2Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommentErrorCode.COMMENT_NOT_FOUND.name()));
    }

    private String registerAndLoginStateless(String email, String password, String nickname)
            throws Exception {
        mockMvc.perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new RegisterMemberRequest(
                                                        email, password, nickname))))
                .andExpect(status().isCreated())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        MvcResult loginResult =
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
        assertThat(loginResult.getRequest().getSession(false)).isNull();
        return objectMapper
                .readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }

    private String uploadProfileImageStateless(String accessToken) throws Exception {
        MockMultipartFile file =
                new MockMultipartFile("file", "alice.png", MediaType.IMAGE_PNG_VALUE, PNG_BYTES);
        MvcResult result =
                mockMvc.perform(
                                multipart(HttpMethod.PUT, "/api/v1/members/me/profile-image")
                                        .file(file)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                        .andExpect(status().isOk())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andReturn();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("profileImageUrl")
                .asText();
    }

    private long createPublicPostStateless(String accessToken, String title, String content)
            throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/posts")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreatePostRequest(
                                                                title,
                                                                content,
                                                                PostVisibility.PUBLIC))))
                        .andExpect(status().isCreated())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private long createCommentStateless(
            String accessToken, long postId, Long parentId, String content) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/posts/{postId}/comments", postId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CommentCreateRequest(
                                                                content, parentId))))
                        .andExpect(status().isCreated())
                        .andExpect(cookie().doesNotExist("JSESSIONID"))
                        .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
}
