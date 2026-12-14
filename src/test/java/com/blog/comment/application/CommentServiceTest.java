package com.blog.comment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.blog.comment.domain.Comment;
import com.blog.comment.domain.CommentContent;
import com.blog.comment.domain.CommentDomainException;
import com.blog.comment.domain.CommentErrorCode;
import com.blog.comment.domain.CommentStatus;
import com.blog.comment.infrastructure.CommentRepository;
import com.blog.common.application.PageResult;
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
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T06:00:00Z");
    private static final PasswordHash HASH =
            new PasswordHash("$2a$10$exampleBcryptHashStringValue1234567890123456789012");

    @Mock private CommentRepository commentRepository;
    @Mock private PostRepository postRepository;
    @Mock private MemberRepository memberRepository;

    private CommentService commentService;

    @BeforeEach
    void setUp() {
        commentService =
                new CommentService(
                        commentRepository,
                        postRepository,
                        memberRepository,
                        Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void createsParentCommentAndReplyWithAuthorProfileSummary() {
        Member author = createActiveMember(10L, "author@blog.com", "작성자1");
        ProfileImageKey imageKey = ProfileImageKey.generate(ProfileImageType.PNG);
        author.changeProfileImage(imageKey);
        Post privateOwnedPost = createPost(100L, 10L, PostVisibility.PRIVATE);

        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(author));
        given(postRepository.findByIdAndStatus(100L, PostStatus.ACTIVE))
                .willReturn(Optional.of(privateOwnedPost));
        AtomicLong nextId = new AtomicLong(1L);
        given(commentRepository.save(any(Comment.class)))
                .willAnswer(invocation -> {
                    Comment comment = invocation.getArgument(0);
                    ReflectionTestUtils.setField(comment, "id", nextId.getAndIncrement());
                    return comment;
                });

        CommentResult parentResult = commentService.create(10L, 100L, null, "  첫 부모 댓글  ");

        assertThat(parentResult.id()).isEqualTo(1L);
        assertThat(parentResult.postId()).isEqualTo(100L);
        assertThat(parentResult.parentId()).isNull();
        assertThat(parentResult.authorId()).isEqualTo(10L);
        assertThat(parentResult.authorNickname()).isEqualTo("작성자1");
        assertThat(parentResult.authorProfileImageUrl())
                .isEqualTo("/api/v1/profile-images/" + imageKey.value());
        assertThat(parentResult.content()).isEqualTo("첫 부모 댓글");
        assertThat(parentResult.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(parentResult.updatedAt()).isEqualTo(FIXED_NOW);

        Comment savedParent = createComment(1L, 100L, 10L, "첫 부모 댓글", FIXED_NOW);
        Member replier = createActiveMember(20L, "replier@blog.com", "답글러2");
        Post publicPost = createPost(100L, 10L, PostVisibility.PUBLIC);
        given(memberRepository.findByIdAndStatus(20L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(replier));
        given(postRepository.findByIdAndStatus(100L, PostStatus.ACTIVE))
                .willReturn(Optional.of(publicPost));
        given(commentRepository.findByIdAndStatus(1L, CommentStatus.ACTIVE))
                .willReturn(Optional.of(savedParent));

        CommentResult replyResult = commentService.create(20L, 100L, 1L, "첫 대댓글");

        assertThat(replyResult.id()).isEqualTo(2L);
        assertThat(replyResult.postId()).isEqualTo(100L);
        assertThat(replyResult.parentId()).isEqualTo(1L);
        assertThat(replyResult.authorId()).isEqualTo(20L);
        assertThat(replyResult.authorNickname()).isEqualTo("답글러2");
        assertThat(replyResult.authorProfileImageUrl()).isNull();
        assertThat(replyResult.content()).isEqualTo("첫 대댓글");
    }

    @Test
    void rejectsCreateWhenInputInvalidMemberMissingPostHiddenOrParentInvalid() {
        assertThatThrownBy(() -> commentService.create(10L, 100L, null, "   "))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.INVALID_COMMENT_CONTENT));
        verify(memberRepository, never()).findByIdAndStatus(any(), any());

        assertThatThrownBy(() -> commentService.create(null, 100L, null, "본문"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));

        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());
        assertThatThrownBy(() -> commentService.create(999L, 100L, null, "본문"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));

        Member other = createActiveMember(20L, "other@blog.com", "타인2");
        given(memberRepository.findByIdAndStatus(20L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(other));

        assertThatThrownBy(() -> commentService.create(20L, null, null, "본문"))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));

        given(postRepository.findByIdAndStatus(404L, PostStatus.ACTIVE))
                .willReturn(Optional.empty());
        assertThatThrownBy(() -> commentService.create(20L, 404L, null, "본문"))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));

        Post othersPrivatePost = createPost(101L, 10L, PostVisibility.PRIVATE);
        given(postRepository.findByIdAndStatus(101L, PostStatus.ACTIVE))
                .willReturn(Optional.of(othersPrivatePost));
        assertThatThrownBy(() -> commentService.create(20L, 101L, null, "본문"))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));

        Post publicPost = createPost(100L, 10L, PostVisibility.PUBLIC);
        given(postRepository.findByIdAndStatus(100L, PostStatus.ACTIVE))
                .willReturn(Optional.of(publicPost));
        given(commentRepository.findByIdAndStatus(777L, CommentStatus.ACTIVE))
                .willReturn(Optional.empty());
        assertThatThrownBy(() -> commentService.create(20L, 100L, 777L, "없는 부모"))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND));

        Comment parent = createComment(1L, 100L, 10L, "부모", FIXED_NOW);
        Comment existingReply = createReply(2L, 100L, 20L, parent, "1뎁스", FIXED_NOW);
        given(commentRepository.findByIdAndStatus(2L, CommentStatus.ACTIVE))
                .willReturn(Optional.of(existingReply));
        assertThatThrownBy(() -> commentService.create(20L, 100L, 2L, "2뎁스 시도"))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.COMMENT_DEPTH_EXCEEDED));

        Comment otherPostParent = createComment(3L, 200L, 10L, "타 게시물 부모", FIXED_NOW);
        given(commentRepository.findByIdAndStatus(3L, CommentStatus.ACTIVE))
                .willReturn(Optional.of(otherPostParent));
        assertThatThrownBy(() -> commentService.create(20L, 100L, 3L, "타 게시물 부모"))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND));
    }

    @Test
    void findsPublicPostCommentsWithNestedRepliesBatchAuthorsAndWithdrawnMasking() {
        Post publicPost = createPost(100L, 10L, PostVisibility.PUBLIC);
        Comment parent1 = createComment(1L, 100L, 10L, "첫 부모", FIXED_NOW);
        Comment parent2 = createComment(2L, 100L, 30L, "둘째 부모", FIXED_NOW.plusSeconds(10));
        Comment reply1 = createReply(3L, 100L, 20L, parent1, "첫 대댓글", FIXED_NOW.plusSeconds(5));
        Comment reply2 = createReply(4L, 100L, 40L, parent1, "탈퇴 대댓글", FIXED_NOW.plusSeconds(8));

        Member activeWithImage = createActiveMember(10L, "a@blog.com", "활성1");
        ProfileImageKey imageKey = ProfileImageKey.generate(ProfileImageType.JPEG);
        activeWithImage.changeProfileImage(imageKey);
        Member activeNoImage = createActiveMember(20L, "b@blog.com", "활성2");
        Member withdrawnMember = createActiveMember(30L, "c@blog.com", "탈퇴전");
        withdrawnMember.withdraw(FIXED_NOW);

        Pageable expectedPageable =
                PageRequest.of(
                        0,
                        20,
                        Sort.by(Sort.Direction.ASC, "createdAt")
                                .and(Sort.by(Sort.Direction.ASC, "id")));
        given(postRepository.findByIdAndStatus(100L, PostStatus.ACTIVE))
                .willReturn(Optional.of(publicPost));
        given(
                        commentRepository.findAllByPostIdAndParentIdIsNullAndStatus(
                                eq(100L), eq(CommentStatus.ACTIVE), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(parent1, parent2), expectedPageable, 2));
        given(
                        commentRepository.findAllByParentIdInAndStatusOrderByCreatedAtAscIdAsc(
                                List.of(1L, 2L), CommentStatus.ACTIVE))
                .willReturn(List.of(reply1, reply2));
        given(memberRepository.findAllById(Set.of(10L, 20L, 30L, 40L)))
                .willReturn(List.of(activeWithImage, activeNoImage, withdrawnMember));

        PageResult<CommentThreadResult> page = commentService.findByPost(100L, null, 0, 20);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(commentRepository)
                .findAllByPostIdAndParentIdIsNullAndStatus(
                        eq(100L), eq(CommentStatus.ACTIVE), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort())
                .isEqualTo(
                        Sort.by(Sort.Direction.ASC, "createdAt")
                                .and(Sort.by(Sort.Direction.ASC, "id")));
        verify(memberRepository, times(1)).findAllById(Set.of(10L, 20L, 30L, 40L));

        assertThat(page.page()).isZero();
        assertThat(page.size()).isEqualTo(20);
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.hasNext()).isFalse();
        assertThat(page.items()).hasSize(2);

        CommentThreadResult thread1 = page.items().getFirst();
        assertThat(thread1.id()).isEqualTo(1L);
        assertThat(thread1.authorNickname()).isEqualTo("활성1");
        assertThat(thread1.authorProfileImageUrl())
                .isEqualTo("/api/v1/profile-images/" + imageKey.value());
        assertThat(thread1.replies()).hasSize(2);
        assertThat(thread1.replies().get(0).authorNickname()).isEqualTo("활성2");
        assertThat(thread1.replies().get(0).authorProfileImageUrl()).isNull();
        assertThat(thread1.replies().get(1).authorNickname())
                .isEqualTo(CommentService.WITHDRAWN_AUTHOR_NICKNAME);
        assertThat(thread1.replies().get(1).authorProfileImageUrl()).isNull();

        CommentThreadResult thread2 = page.items().get(1);
        assertThat(thread2.id()).isEqualTo(2L);
        assertThat(thread2.authorNickname()).isEqualTo(CommentService.WITHDRAWN_AUTHOR_NICKNAME);
        assertThat(thread2.authorProfileImageUrl()).isNull();
        assertThat(thread2.replies()).isEmpty();
    }

    @Test
    void handlesEmptyCommentsPrivatePostVisibilityAndPageBoundaries() {
        Post privatePost = createPost(100L, 10L, PostVisibility.PRIVATE);
        given(postRepository.findByIdAndStatus(100L, PostStatus.ACTIVE))
                .willReturn(Optional.of(privatePost));
        given(memberRepository.existsByIdAndStatus(10L, MemberStatus.ACTIVE)).willReturn(true);
        given(
                        commentRepository.findAllByPostIdAndParentIdIsNullAndStatus(
                                eq(100L), eq(CommentStatus.ACTIVE), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 1), 0));

        PageResult<CommentThreadResult> emptyMin = commentService.findByPost(100L, 10L, 0, 1);
        assertThat(emptyMin.items()).isEmpty();
        assertThat(emptyMin.totalElements()).isZero();
        assertThat(emptyMin.totalPages()).isZero();
        assertThat(emptyMin.hasNext()).isFalse();
        verify(commentRepository, never())
                .findAllByParentIdInAndStatusOrderByCreatedAtAscIdAsc(any(), any());
        verify(memberRepository, never()).findAllById(any());

        given(
                        commentRepository.findAllByPostIdAndParentIdIsNullAndStatus(
                                eq(100L), eq(CommentStatus.ACTIVE), any(Pageable.class)))
                .willReturn(
                        new PageImpl<>(
                                List.of(), PageRequest.of(0, CommentService.MAX_PAGE_SIZE), 0));
        PageResult<CommentThreadResult> emptyMax =
                commentService.findByPost(100L, 10L, 0, CommentService.MAX_PAGE_SIZE);
        assertThat(emptyMax.size()).isEqualTo(CommentService.MAX_PAGE_SIZE);

        assertThatThrownBy(() -> commentService.findByPost(100L, null, 0, 20))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));
        assertThatThrownBy(() -> commentService.findByPost(100L, 20L, 0, 20))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));

        given(memberRepository.existsByIdAndStatus(10L, MemberStatus.ACTIVE)).willReturn(false);
        assertThatThrownBy(() -> commentService.findByPost(100L, 10L, 0, 20))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.POST_NOT_FOUND));

        assertInvalidPage(-1, 20);
        assertInvalidPage(0, 0);
        assertInvalidPage(0, CommentService.MAX_PAGE_SIZE + 1);
    }

    private void assertInvalidPage(int page, int size) {
        assertThatThrownBy(() -> commentService.findByPost(100L, null, page, size))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.INVALID_PAGE_REQUEST));
    }

    private static Member createActiveMember(Long id, String email, String nickname) {
        Member member = Member.register(new Email(email), HASH, new Nickname(nickname));
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private static Post createPost(Long id, Long authorId, PostVisibility visibility) {
        Post post =
                Post.create(
                        authorId,
                        new PostTitle("게시물 제목"),
                        new PostContent("게시물 본문"),
                        visibility,
                        FIXED_NOW);
        ReflectionTestUtils.setField(post, "id", id);
        return post;
    }

    private static Comment createComment(
            Long id, Long postId, Long authorId, String content, Instant now) {
        Comment comment = Comment.create(postId, authorId, new CommentContent(content), now);
        ReflectionTestUtils.setField(comment, "id", id);
        return comment;
    }

    private static Comment createReply(
            Long id, Long postId, Long authorId, Comment parent, String content, Instant now) {
        Comment reply =
                Comment.createReply(postId, authorId, parent, new CommentContent(content), now);
        ReflectionTestUtils.setField(reply, "id", id);
        return reply;
    }
}
