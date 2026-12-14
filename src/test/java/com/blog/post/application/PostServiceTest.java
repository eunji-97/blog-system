package com.blog.post.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.blog.common.application.PageResult;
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
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-11T06:00:00Z");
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
                        Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void createsPublicDefaultAndPrivatePostsForActiveMember() {
        Member author = createActiveMember(10L, "author@blog.com", "작성자1");
        ProfileImageKey imageKey = ProfileImageKey.generate(ProfileImageType.PNG);
        author.changeProfileImage(imageKey);
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(author));
        given(postRepository.save(any(Post.class)))
                .willAnswer(invocation -> {
                    Post post = invocation.getArgument(0);
                    ReflectionTestUtils.setField(post, "id", 101L);
                    return post;
                });

        PostResult defaultPublic = postService.create(10L, "  첫 글  ", "본문 내용", null);
        PostResult explicitPrivate =
                postService.create(10L, "비밀 글", "비공개 본문", PostVisibility.PRIVATE);

        assertThat(defaultPublic.id()).isEqualTo(101L);
        assertThat(defaultPublic.title()).isEqualTo("첫 글");
        assertThat(defaultPublic.content()).isEqualTo("본문 내용");
        assertThat(defaultPublic.visibility()).isEqualTo(PostVisibility.PUBLIC);
        assertThat(defaultPublic.authorId()).isEqualTo(10L);
        assertThat(defaultPublic.authorNickname()).isEqualTo("작성자1");
        assertThat(defaultPublic.authorProfileImageUrl())
                .isEqualTo("/api/v1/profile-images/" + imageKey.value());
        assertThat(defaultPublic.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(defaultPublic.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(explicitPrivate.visibility()).isEqualTo(PostVisibility.PRIVATE);
    }

    @Test
    void rejectsCreateWhenMemberIsInvalidOrDomainValidationFails() {
        assertThatThrownBy(() -> postService.create(10L, "   ", "본문", PostVisibility.PUBLIC))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.INVALID_POST_TITLE));
        verify(memberRepository, never()).findByIdAndStatus(any(), any());

        assertThatThrownBy(() -> postService.create(null, "제목", "본문", PostVisibility.PUBLIC))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));

        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());
        assertThatThrownBy(() -> postService.create(999L, "제목", "본문", PostVisibility.PUBLIC))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));
        verify(postRepository, never()).save(any());
    }

    @Test
    void findsPublicPostAndResolvesWithdrawnAuthorLabel() {
        Post publicPost = createPost(5L, 10L, "공개 글", PostVisibility.PUBLIC);
        Member author = createActiveMember(10L, "author@blog.com", "작성자1");
        ProfileImageKey imageKey = ProfileImageKey.generate(ProfileImageType.JPEG);
        author.changeProfileImage(imageKey);
        given(postRepository.findByIdAndStatus(5L, PostStatus.ACTIVE))
                .willReturn(Optional.of(publicPost));
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(author))
                .willReturn(Optional.empty());

        PostResult activeResult = postService.findById(5L, null);
        PostResult withdrawnResult = postService.findById(5L, null);

        assertThat(activeResult.authorNickname()).isEqualTo("작성자1");
        assertThat(activeResult.authorProfileImageUrl())
                .isEqualTo("/api/v1/profile-images/" + imageKey.value());
        assertThat(withdrawnResult.authorNickname())
                .isEqualTo(PostService.WITHDRAWN_AUTHOR_NICKNAME);
        assertThat(withdrawnResult.authorProfileImageUrl()).isNull();

        assertThatThrownBy(() -> postService.findById(null, null))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));
        verify(postRepository, never()).findByIdAndStatus(eq(null), any());
    }

    @Test
    void allowsPrivatePostOnlyForActiveOwnerAndHidesFromOthers() {
        Post privatePost = createPost(7L, 10L, "비공개 글", PostVisibility.PRIVATE);
        Member owner = createActiveMember(10L, "owner@blog.com", "작성자1");
        given(postRepository.findByIdAndStatus(7L, PostStatus.ACTIVE))
                .willReturn(Optional.of(privatePost));
        given(memberRepository.existsByIdAndStatus(10L, MemberStatus.ACTIVE)).willReturn(true);
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(owner));

        PostResult ownerResult = postService.findById(7L, 10L);
        assertThat(ownerResult.id()).isEqualTo(7L);
        assertThat(ownerResult.visibility()).isEqualTo(PostVisibility.PRIVATE);

        assertThatThrownBy(() -> postService.findById(7L, null))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));
        assertThatThrownBy(() -> postService.findById(7L, 20L))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));

        given(memberRepository.existsByIdAndStatus(10L, MemberStatus.ACTIVE)).willReturn(false);
        assertThatThrownBy(() -> postService.findById(7L, 10L))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));
    }

    @Test
    void findsPublicPostsWithBatchAuthorLookupAndSkipsLookupWhenEmpty() {
        Page<Post> emptyPage = new PageImpl<>(List.of(), PageRequest.of(0, 1), 0L);
        given(
                        postRepository.findAllByStatusAndVisibility(
                                eq(PostStatus.ACTIVE),
                                eq(PostVisibility.PUBLIC),
                                any(Pageable.class)))
                .willReturn(emptyPage);

        PageResult<PostSummaryResult> emptyResult = postService.findPublicPosts(0, 1);

        assertThat(emptyResult.items()).isEmpty();
        assertThat(emptyResult.page()).isZero();
        assertThat(emptyResult.size()).isEqualTo(1);
        assertThat(emptyResult.totalElements()).isZero();
        assertThat(emptyResult.totalPages()).isZero();
        assertThat(emptyResult.hasNext()).isFalse();
        verify(memberRepository, never()).findAllById(any());

        Post postA = createPost(1L, 10L, "글A", PostVisibility.PUBLIC);
        Post postB = createPost(2L, 20L, "글B", PostVisibility.PUBLIC);
        Post postC = createPost(3L, 30L, "글C", PostVisibility.PUBLIC);
        Member activeAuthor = createActiveMember(10L, "a@blog.com", "활성회원1");
        ProfileImageKey activeKey = ProfileImageKey.generate(ProfileImageType.PNG);
        activeAuthor.changeProfileImage(activeKey);
        Member withdrawnAuthor = createActiveMember(20L, "b@blog.com", "탈퇴회원2");
        withdrawnAuthor.changeProfileImage(ProfileImageKey.generate(ProfileImageType.JPEG));
        withdrawnAuthor.withdraw(FIXED_NOW);
        Page<Post> populatedPage =
                new PageImpl<>(List.of(postA, postB, postC), PageRequest.of(0, 100), 101L);
        given(
                        postRepository.findAllByStatusAndVisibility(
                                eq(PostStatus.ACTIVE),
                                eq(PostVisibility.PUBLIC),
                                any(Pageable.class)))
                .willReturn(populatedPage);
        given(memberRepository.findAllById(Set.of(10L, 20L, 30L)))
                .willReturn(List.of(activeAuthor, withdrawnAuthor));

        PageResult<PostSummaryResult> result = postService.findPublicPosts(0, 100);

        assertThat(result.items())
                .extracting(PostSummaryResult::authorNickname)
                .containsExactly(
                        "활성회원1",
                        PostService.WITHDRAWN_AUTHOR_NICKNAME,
                        PostService.WITHDRAWN_AUTHOR_NICKNAME);
        assertThat(result.items())
                .extracting(PostSummaryResult::authorProfileImageUrl)
                .containsExactly("/api/v1/profile-images/" + activeKey.value(), null, null);
        assertThat(result.totalElements()).isEqualTo(101L);
        assertThat(result.totalPages()).isEqualTo(2);
        assertThat(result.hasNext()).isTrue();
    }

    @Test
    void findsMyPostsWithAndWithoutVisibilityFilterAndValidatesPageBounds() {
        Member author = createActiveMember(10L, "owner@blog.com", "작성자1");
        Post privatePost = createPost(2L, 10L, "비밀 글", PostVisibility.PRIVATE);
        Page<Post> page = new PageImpl<>(List.of(privatePost), PageRequest.of(0, 20), 1L);
        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(author));
        given(
                        postRepository.findAllByAuthorIdAndStatus(
                                eq(10L), eq(PostStatus.ACTIVE), any(Pageable.class)))
                .willReturn(page);
        given(
                        postRepository.findAllByAuthorIdAndStatusAndVisibility(
                                eq(10L),
                                eq(PostStatus.ACTIVE),
                                eq(PostVisibility.PRIVATE),
                                any(Pageable.class)))
                .willReturn(page);

        PageResult<PostSummaryResult> allMine = postService.findMyPosts(10L, 0, 20, null);
        PageResult<PostSummaryResult> filtered =
                postService.findMyPosts(10L, 0, 20, PostVisibility.PRIVATE);

        assertThat(allMine.items()).hasSize(1);
        assertThat(allMine.items().getFirst().authorNickname()).isEqualTo("작성자1");
        assertThat(allMine.items().getFirst().authorProfileImageUrl()).isNull();
        assertThat(filtered.items()).hasSize(1);
        assertThat(filtered.items().getFirst().visibility()).isEqualTo(PostVisibility.PRIVATE);

        assertThatThrownBy(() -> postService.findPublicPosts(-1, 20))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception -> {
                    PostDomainException domainException = (PostDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(PostErrorCode.INVALID_PAGE_REQUEST);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                });
        assertThatThrownBy(() -> postService.findPublicPosts(0, 0))
                .isInstanceOf(PostDomainException.class);
        assertThatThrownBy(() -> postService.findPublicPosts(0, PostService.MAX_PAGE_SIZE + 1))
                .isInstanceOf(PostDomainException.class);
    }

    private static Member createActiveMember(Long id, String email, String nickname) {
        Member member = Member.register(new Email(email), HASH, new Nickname(nickname));
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private static Post createPost(
            Long id, Long authorId, String title, PostVisibility visibility) {
        Post post =
                Post.create(
                        authorId,
                        new PostTitle(title),
                        new PostContent("본문"),
                        visibility,
                        FIXED_NOW);
        ReflectionTestUtils.setField(post, "id", id);
        return post;
    }
}
