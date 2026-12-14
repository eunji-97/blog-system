package com.blog.post.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.blog.post.domain.Post;
import com.blog.post.domain.PostErrorCode;
import com.blog.post.domain.PostStatus;
import com.blog.post.domain.PostTitle;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class PostMutationApiTest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PostRepository postRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Autowired
    PostMutationApiTest(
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
    void updatesOwnedPostTogglesVisibilityAndReflectsInPublicList() throws Exception {
        Member owner = registerAndLoad("owner@blog.com", "Strong1!", "소유자1");
        String ownerToken = jwtTokenProvider.createAccessToken(owner.getId());
        JsonNode created = createPost(ownerToken, "초기 제목", "초기 본문", PostVisibility.PRIVATE);
        long postId = created.get("id").asLong();
        String createdAt = created.get("createdAt").asString();

        mockMvc.perform(get("/api/v1/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(
                        put("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdatePostRequest(
                                                        "  공개 전환 제목  ",
                                                        "수정된 본문",
                                                        PostVisibility.PUBLIC))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(postId))
                .andExpect(jsonPath("$.title").value("공개 전환 제목"))
                .andExpect(jsonPath("$.content").value("수정된 본문"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.authorId").value(owner.getId()))
                .andExpect(jsonPath("$.authorNickname").value("소유자1"))
                .andExpect(jsonPath("$.authorProfileImageUrl").value(nullValue()))
                .andExpect(jsonPath("$.createdAt").value(createdAt))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(content().string(not(containsString("owner@blog.com"))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get("/api/v1/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.posts[0].id").value(postId));
    }

    @Test
    void rejectsUpdateByOtherMemberAndValidatesInputsAuthAndExistence() throws Exception {
        Member owner = registerAndLoad("owner@blog.com", "Strong1!", "소유자1");
        Member other = registerAndLoad("other@blog.com", "Strong1!", "타인2");
        String ownerToken = jwtTokenProvider.createAccessToken(owner.getId());
        String otherToken = jwtTokenProvider.createAccessToken(other.getId());
        long postId =
                createPost(ownerToken, "원래 제목", "원래 본문", PostVisibility.PUBLIC).get("id").asLong();

        mockMvc.perform(
                        put("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdatePostRequest(
                                                        "탈취 수정", "내용", PostVisibility.PRIVATE))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_ACCESS_DENIED.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        Post unchanged = postRepository.findById(postId).orElseThrow();
        assertThat(unchanged.getTitle()).isEqualTo(new PostTitle("원래 제목"));

        mockMvc.perform(
                        put("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"제목\",\"content\":\"본문\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        put("/api/v1/posts/{postId}", postId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdatePostRequest(
                                                        "제목", "본문", PostVisibility.PUBLIC))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()));

        mockMvc.perform(
                        put("/api/v1/posts/{postId}", 999999L)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdatePostRequest(
                                                        "제목", "본문", PostVisibility.PUBLIC))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));
    }

    @Test
    void softDeletesOwnedPostExcludesFromAllReadsAndRejectsReMutation() throws Exception {
        Member owner = registerAndLoad("owner@blog.com", "Strong1!", "소유자1");
        String ownerToken = jwtTokenProvider.createAccessToken(owner.getId());
        long postId =
                createPost(ownerToken, "삭제할 글", "본문", PostVisibility.PUBLIC).get("id").asLong();

        mockMvc.perform(
                        delete("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        Post deleted = postRepository.findById(postId).orElseThrow();
        assertThat(deleted.getStatus()).isEqualTo(PostStatus.DELETED);
        assertThat(deleted.getDeletedAt()).isNotNull();

        mockMvc.perform(get("/api/v1/posts/{postId}", postId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));

        mockMvc.perform(get("/api/v1/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(
                        get("/api/v1/posts/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(
                        put("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdatePostRequest(
                                                        "재수정", "본문", PostVisibility.PUBLIC))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));

        mockMvc.perform(
                        delete("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_NOT_FOUND.name()));
    }

    @Test
    void rejectsDeleteByOtherMemberUnauthenticatedWithdrawnAndMissingPost() throws Exception {
        Member owner = registerAndLoad("owner@blog.com", "Strong1!", "소유자1");
        Member other = registerAndLoad("other@blog.com", "Strong1!", "타인2");
        String ownerToken = jwtTokenProvider.createAccessToken(owner.getId());
        String otherToken = jwtTokenProvider.createAccessToken(other.getId());
        long postId =
                createPost(ownerToken, "보호된 글", "본문", PostVisibility.PUBLIC).get("id").asLong();

        mockMvc.perform(
                        delete("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(PostErrorCode.POST_ACCESS_DENIED.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        assertThat(postRepository.findById(postId).orElseThrow().getStatus())
                .isEqualTo(PostStatus.ACTIVE);

        mockMvc.perform(delete("/api/v1/posts/{postId}", postId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()));

        mockMvc.perform(
                        delete("/api/v1/posts/{postId}", 999999L)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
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
                        delete("/api/v1/posts/{postId}", postId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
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
                .andExpect(status().isCreated());
        return memberRepository.findByEmail(new Email(email)).orElseThrow();
    }

    private JsonNode createPost(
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
        return objectMapper.readTree(body);
    }
}
