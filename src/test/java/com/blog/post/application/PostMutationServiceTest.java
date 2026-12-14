package com.blog.post.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.blog.common.exception.ErrorCategory;
import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.MemberStatus;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.PasswordHash;
import com.blog.member.domain.ProfileImageKey;
import com.blog.member.domain.ProfileImageType;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.post.domain.Post;
import com.blog.post.domain.PostContent;
import com.blog.post.domain.PostDomainException;
import com.blog.post.domain.PostErrorCode;
import com.blog.post.domain.PostStatus;
import com.blog.post.domain.PostTitle;
import com.blog.post.domain.PostVisibility;
import com.blog.post.infrastructure.PostRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PostMutationServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T05:00:00Z");
    private static final Instant MUTATED_AT = Instant.parse("2026-12-11T08:00:00Z");
    private static final PasswordHash HASH =
            new PasswordHash("$2a$10$exampleBcryptHashStringValue1234567890123456789012");

    @Mock private PostRepository postRepository;
    @Mock private MemberRepository memberRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    private PostService postService;

    @BeforeEach
    void setUp() {
        postService =
                new PostService(
                        postRepository,
                        memberRepository,
                        eventPublisher,
                        Clock.fixed(MUTATED_AT, ZoneOffset.UTC));
    }

    @Test
    void updatesOwnedActivePostAndPreservesCreatedAt() {
        Member owner = createActiveMember(10L, "owner@blog.com", "소유자1");
        ProfileImageKey imageKey = ProfileImageKey.generate(ProfileImageType.WEBP);
        owner.changeProfileImage(imageKey);
        Post post = createPost(100L, 10L, "원래 제목", "원래 본문", PostVisibility.PUBLIC);
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(owner));
        given(postRepository.findByIdAndStatus(100L, PostStatus.ACTIVE))
                .willReturn(Optional.of(post));

        PostResult result =
                postService.update(10L, 100L, "  수정 제목  ", "수정 본문", PostVisibility.PRIVATE);

        assertThat(result.id()).isEqualTo(100L);
        assertThat(result.title()).isEqualTo("수정 제목");
        assertThat(result.content()).isEqualTo("수정 본문");
        assertThat(result.visibility()).isEqualTo(PostVisibility.PRIVATE);
        assertThat(result.authorId()).isEqualTo(10L);
        assertThat(result.authorNickname()).isEqualTo("소유자1");
        assertThat(result.authorProfileImageUrl())
                .isEqualTo("/api/v1/profile-images/" + imageKey.value());
        assertThat(result.createdAt()).isEqualTo(CREATED_AT);
        assertThat(result.updatedAt()).isEqualTo(MUTATED_AT);
    }

    @Test
    void rejectsUpdateWhenInputIsInvalidMemberMissingPostMissingOrNotOwner() {
        assertThatThrownBy(() -> postService.update(10L, 100L, "   ", "본문", PostVisibility.PUBLIC))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.INVALID_POST_TITLE));
        assertThatThrownBy(() -> postService.update(10L, 100L, "제목", "본문", null))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.INVALID_POST_VISIBILITY));
        verify(memberRepository, never()).findByIdAndStatus(any(), any());

        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());
        assertThatThrownBy(() -> postService.update(999L, 100L, "제목", "본문", PostVisibility.PUBLIC))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));

        Member other = createActiveMember(20L, "other@blog.com", "타인2");
        Post post = createPost(100L, 10L, "원래 제목", "원래 본문", PostVisibility.PUBLIC);
        given(memberRepository.findByIdAndStatus(20L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(other));
        given(postRepository.findByIdAndStatus(100L, PostStatus.ACTIVE))
                .willReturn(Optional.of(post));
        given(postRepository.findByIdAndStatus(404L, PostStatus.ACTIVE))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> postService.update(20L, 404L, "제목", "본문", PostVisibility.PUBLIC))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));

        assertThatThrownBy(
                        () -> postService.update(20L, 100L, "변경 시도", "본문", PostVisibility.PRIVATE))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception -> {
                    PostDomainException domainException = (PostDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(PostErrorCode.POST_ACCESS_DENIED);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.FORBIDDEN);
                });
        assertThat(post.getTitle()).isEqualTo(new PostTitle("원래 제목"));
        assertThat(post.getVisibility()).isEqualTo(PostVisibility.PUBLIC);
    }

    @Test
    void softDeletesOwnedActivePostWithCurrentTimestamp() {
        Member owner = createActiveMember(10L, "owner@blog.com", "소유자1");
        Post post = createPost(100L, 10L, "삭제할 글", "본문", PostVisibility.PUBLIC);
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(owner));
        given(postRepository.findByIdAndStatus(100L, PostStatus.ACTIVE))
                .willReturn(Optional.of(post));

        postService.delete(10L, 100L);

        assertThat(post.getStatus()).isEqualTo(PostStatus.DELETED);
        assertThat(post.isDeleted()).isTrue();
        assertThat(post.getDeletedAt()).isEqualTo(MUTATED_AT);
        verify(eventPublisher).publishEvent(new PostDeletedEvent(100L, MUTATED_AT));
    }

    @Test
    void rejectsDeleteWhenMemberMissingPostMissingOrNotOwner() {
        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());
        assertThatThrownBy(() -> postService.delete(999L, 100L))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));

        Member other = createActiveMember(20L, "other@blog.com", "타인2");
        Post post = createPost(100L, 10L, "원래 제목", "원래 본문", PostVisibility.PUBLIC);
        given(memberRepository.findByIdAndStatus(20L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(other));
        given(postRepository.findByIdAndStatus(404L, PostStatus.ACTIVE))
                .willReturn(Optional.empty());
        given(postRepository.findByIdAndStatus(100L, PostStatus.ACTIVE))
                .willReturn(Optional.of(post));

        assertThatThrownBy(() -> postService.delete(20L, null))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));

        assertThatThrownBy(() -> postService.delete(20L, 404L))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));

        assertThatThrownBy(() -> postService.delete(20L, 100L))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception -> {
                    PostDomainException domainException = (PostDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(PostErrorCode.POST_ACCESS_DENIED);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.FORBIDDEN);
                });
        assertThat(post.getStatus()).isEqualTo(PostStatus.ACTIVE);
        assertThat(post.getDeletedAt()).isNull();
        verify(eventPublisher, never()).publishEvent(any());
    }

    private static Member createActiveMember(Long id, String email, String nickname) {
        Member member = Member.register(new Email(email), HASH, new Nickname(nickname));
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private static Post createPost(
            Long id, Long authorId, String title, String content, PostVisibility visibility) {
        Post post =
                Post.create(
                        authorId,
                        new PostTitle(title),
                        new PostContent(content),
                        visibility,
                        CREATED_AT);
        ReflectionTestUtils.setField(post, "id", id);
        return post;
    }
}
