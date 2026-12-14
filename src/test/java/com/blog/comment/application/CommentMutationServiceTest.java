package com.blog.comment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.blog.comment.domain.Comment;
import com.blog.comment.domain.CommentContent;
import com.blog.comment.domain.CommentDomainException;
import com.blog.comment.domain.CommentErrorCode;
import com.blog.comment.domain.CommentStatus;
import com.blog.comment.infrastructure.CommentRepository;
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
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CommentMutationServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-14T05:00:00Z");
    private static final Instant MUTATED_AT = Instant.parse("2026-12-14T08:00:00Z");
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
                        Clock.fixed(MUTATED_AT, ZoneOffset.UTC));
    }

    @Test
    void updatesOwnedActiveCommentAndPreservesCreatedAt() {
        Member owner = createActiveMember(10L, "owner@blog.com", "소유자1");
        ProfileImageKey imageKey = ProfileImageKey.generate(ProfileImageType.WEBP);
        owner.changeProfileImage(imageKey);
        Comment parent = createParent(1L, 100L, 10L, "원래 댓글");
        Comment reply = createReply(2L, 100L, 10L, parent, "원래 대댓글");

        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(owner));
        given(commentRepository.findByIdAndStatus(2L, CommentStatus.ACTIVE))
                .willReturn(Optional.of(reply));

        CommentResult result = commentService.update(10L, 2L, "  수정된 대댓글  ");

        assertThat(result.id()).isEqualTo(2L);
        assertThat(result.postId()).isEqualTo(100L);
        assertThat(result.parentId()).isEqualTo(1L);
        assertThat(result.authorId()).isEqualTo(10L);
        assertThat(result.authorNickname()).isEqualTo("소유자1");
        assertThat(result.authorProfileImageUrl())
                .isEqualTo("/api/v1/profile-images/" + imageKey.value());
        assertThat(result.content()).isEqualTo("수정된 대댓글");
        assertThat(result.createdAt()).isEqualTo(CREATED_AT);
        assertThat(result.updatedAt()).isEqualTo(MUTATED_AT);
    }

    @Test
    void rejectsUpdateWhenInputInvalidMemberMissingCommentMissingOrNotOwner() {
        assertThatThrownBy(() -> commentService.update(10L, 1L, "   "))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.INVALID_COMMENT_CONTENT));
        verify(memberRepository, never()).findByIdAndStatus(any(), any());

        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());
        assertThatThrownBy(() -> commentService.update(999L, 1L, "수정"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));

        Member other = createActiveMember(20L, "other@blog.com", "타인2");
        Comment comment = createParent(1L, 100L, 10L, "원래 댓글");
        given(memberRepository.findByIdAndStatus(20L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(other));
        given(commentRepository.findByIdAndStatus(404L, CommentStatus.ACTIVE))
                .willReturn(Optional.empty());
        given(commentRepository.findByIdAndStatus(1L, CommentStatus.ACTIVE))
                .willReturn(Optional.of(comment));

        assertThatThrownBy(() -> commentService.update(20L, null, "수정"))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND));
        assertThatThrownBy(() -> commentService.update(20L, 404L, "수정"))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND));
        assertThatThrownBy(() -> commentService.update(20L, 1L, "타인 수정"))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception -> {
                    CommentDomainException domainException = (CommentDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(CommentErrorCode.COMMENT_ACCESS_DENIED);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.FORBIDDEN);
                });
        assertThat(comment.getContent()).isEqualTo(new CommentContent("원래 댓글"));
    }

    @Test
    void deletesParentAndCascadesToActiveRepliesWhileReplyDeleteDoesNotCascade() {
        Member owner = createActiveMember(10L, "owner@blog.com", "소유자1");
        Comment parent = createParent(1L, 100L, 10L, "부모 댓글");
        Comment reply = createReply(2L, 100L, 10L, parent, "대댓글");

        given(memberRepository.findByIdAndStatus(10L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(owner));
        given(commentRepository.findByIdAndStatus(2L, CommentStatus.ACTIVE))
                .willReturn(Optional.of(reply));
        given(commentRepository.findByIdAndStatus(1L, CommentStatus.ACTIVE))
                .willReturn(Optional.of(parent));

        commentService.delete(10L, 2L);

        assertThat(reply.isDeleted()).isTrue();
        assertThat(reply.getDeletedAt()).isEqualTo(MUTATED_AT);
        verify(commentRepository, never()).softDeleteActiveRepliesByParentId(any(), any());

        commentService.delete(10L, 1L);

        assertThat(parent.isDeleted()).isTrue();
        assertThat(parent.getDeletedAt()).isEqualTo(MUTATED_AT);
        verify(commentRepository).softDeleteActiveRepliesByParentId(1L, MUTATED_AT);
    }

    @Test
    void rejectsDeleteWhenMemberMissingCommentMissingOrNotOwner() {
        given(memberRepository.findByIdAndStatus(999L, MemberStatus.ACTIVE))
                .willReturn(Optional.empty());
        assertThatThrownBy(() -> commentService.delete(999L, 1L))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));

        Member other = createActiveMember(20L, "other@blog.com", "타인2");
        Comment comment = createParent(1L, 100L, 10L, "부모 댓글");
        given(memberRepository.findByIdAndStatus(20L, MemberStatus.ACTIVE))
                .willReturn(Optional.of(other));
        given(commentRepository.findByIdAndStatus(404L, CommentStatus.ACTIVE))
                .willReturn(Optional.empty());
        given(commentRepository.findByIdAndStatus(1L, CommentStatus.ACTIVE))
                .willReturn(Optional.of(comment));

        assertThatThrownBy(() -> commentService.delete(20L, null))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND));
        assertThatThrownBy(() -> commentService.delete(20L, 404L))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND));
        assertThatThrownBy(() -> commentService.delete(20L, 1L))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception -> {
                    CommentDomainException domainException = (CommentDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(CommentErrorCode.COMMENT_ACCESS_DENIED);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.FORBIDDEN);
                });
        assertThat(comment.isDeleted()).isFalse();
        verify(commentRepository, never()).softDeleteActiveRepliesByParentId(any(), any());
    }

    private static Member createActiveMember(Long id, String email, String nickname) {
        Member member = Member.register(new Email(email), HASH, new Nickname(nickname));
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private static Comment createParent(Long id, Long postId, Long authorId, String content) {
        Comment comment = Comment.create(postId, authorId, new CommentContent(content), CREATED_AT);
        ReflectionTestUtils.setField(comment, "id", id);
        return comment;
    }

    private static Comment createReply(
            Long id, Long postId, Long authorId, Comment parent, String content) {
        Comment reply =
                Comment.createReply(
                        postId, authorId, parent, new CommentContent(content), CREATED_AT);
        ReflectionTestUtils.setField(reply, "id", id);
        return reply;
    }
}
