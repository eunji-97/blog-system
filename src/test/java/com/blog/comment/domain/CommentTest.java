package com.blog.comment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class CommentTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-14T05:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-14T06:00:00Z");
    private static final Instant DELETED_AT = Instant.parse("2026-12-14T07:00:00Z");

    @Test
    void createsParentCommentAndReplyWithinOneDepth() {
        Comment parent = Comment.create(100L, 10L, new CommentContent("부모 댓글"), CREATED_AT);
        ReflectionTestUtils.setField(parent, "id", 1L);

        assertThat(parent.getPostId()).isEqualTo(100L);
        assertThat(parent.getAuthorId()).isEqualTo(10L);
        assertThat(parent.getParentId()).isNull();
        assertThat(parent.isParent()).isTrue();
        assertThat(parent.isReply()).isFalse();
        assertThat(parent.isOwnedBy(10L)).isTrue();
        assertThat(parent.isOwnedBy(20L)).isFalse();
        assertThat(parent.belongsToPost(100L)).isTrue();
        assertThat(parent.belongsToPost(200L)).isFalse();
        assertThat(parent.getStatus()).isEqualTo(CommentStatus.ACTIVE);
        assertThat(parent.isDeleted()).isFalse();
        assertThat(parent.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(parent.getUpdatedAt()).isEqualTo(CREATED_AT);
        assertThat(parent.getDeletedAt()).isNull();

        Comment reply =
                Comment.createReply(100L, 20L, parent, new CommentContent("대댓글"), UPDATED_AT);
        ReflectionTestUtils.setField(reply, "id", 2L);

        assertThat(reply.getPostId()).isEqualTo(100L);
        assertThat(reply.getAuthorId()).isEqualTo(20L);
        assertThat(reply.getParentId()).isEqualTo(1L);
        assertThat(reply.isParent()).isFalse();
        assertThat(reply.isReply()).isTrue();
        assertThat(reply.getStatus()).isEqualTo(CommentStatus.ACTIVE);
        assertThat(reply.getCreatedAt()).isEqualTo(UPDATED_AT);
        assertThat(reply.getUpdatedAt()).isEqualTo(UPDATED_AT);
    }

    @Test
    void rejectsDepthTwoReplyAndInvalidParentConditions() {
        Comment parent = Comment.create(100L, 10L, new CommentContent("부모 댓글"), CREATED_AT);
        ReflectionTestUtils.setField(parent, "id", 1L);
        Comment reply =
                Comment.createReply(100L, 20L, parent, new CommentContent("1뎁스 대댓글"), UPDATED_AT);
        ReflectionTestUtils.setField(reply, "id", 2L);

        assertThatThrownBy(() ->
                        Comment.createReply(
                                100L, 30L, reply, new CommentContent("2뎁스 시도"), DELETED_AT))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception -> {
                    CommentDomainException domainException = (CommentDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(CommentErrorCode.COMMENT_DEPTH_EXCEEDED);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                });

        assertThatThrownBy(() ->
                        Comment.createReply(
                                999L, 20L, parent, new CommentContent("다른 게시물 부모"), UPDATED_AT))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND));

        parent.delete(DELETED_AT);
        assertThatThrownBy(() ->
                        Comment.createReply(
                                100L, 20L, parent, new CommentContent("삭제된 부모"), DELETED_AT))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND));

        Comment unsavedParent = Comment.create(100L, 10L, new CommentContent("미저장 부모"), CREATED_AT);
        assertThatThrownBy(() ->
                        Comment.createReply(
                                100L, 20L, unsavedParent, new CommentContent("대댓글"), UPDATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        Comment.createReply(100L, 20L, null, new CommentContent("대댓글"), UPDATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNullCreationArguments() {
        CommentContent content = new CommentContent("유효 본문");
        Comment parent = Comment.create(100L, 10L, new CommentContent("부모 댓글"), CREATED_AT);
        ReflectionTestUtils.setField(parent, "id", 1L);

        assertThatThrownBy(() -> Comment.create(null, 10L, content, CREATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Comment.create(100L, null, content, CREATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Comment.create(100L, 10L, null, CREATED_AT))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.INVALID_COMMENT_CONTENT));
        assertThatThrownBy(() -> Comment.create(100L, 10L, content, null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> Comment.createReply(null, 20L, parent, content, UPDATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Comment.createReply(100L, null, parent, content, UPDATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Comment.createReply(100L, 20L, parent, null, UPDATED_AT))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.INVALID_COMMENT_CONTENT));
        assertThatThrownBy(() -> Comment.createReply(100L, 20L, parent, content, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updatesAndSoftDeletesActiveCommentAndRejectsMutationsAfterDeletion() {
        Comment comment = Comment.create(100L, 10L, new CommentContent("초기 본문"), CREATED_AT);

        comment.update(new CommentContent("수정 본문"), UPDATED_AT);
        assertThat(comment.getContent()).isEqualTo(new CommentContent("수정 본문"));
        assertThat(comment.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(comment.getUpdatedAt()).isEqualTo(UPDATED_AT);

        assertThatThrownBy(() -> comment.update(null, UPDATED_AT))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.INVALID_COMMENT_CONTENT));
        assertThatThrownBy(() -> comment.update(new CommentContent("재수정"), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> comment.delete(null)).isInstanceOf(IllegalArgumentException.class);

        comment.delete(DELETED_AT);
        assertThat(comment.getStatus()).isEqualTo(CommentStatus.DELETED);
        assertThat(comment.isDeleted()).isTrue();
        assertThat(comment.getDeletedAt()).isEqualTo(DELETED_AT);

        assertThatThrownBy(() -> comment.update(new CommentContent("삭제 후 수정"), DELETED_AT))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception -> {
                    CommentDomainException domainException = (CommentDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(CommentErrorCode.ALREADY_DELETED);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                });
        assertThatThrownBy(() -> comment.delete(DELETED_AT))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception ->
                        assertThat(((CommentDomainException) exception).getErrorCode())
                                .isEqualTo(CommentErrorCode.ALREADY_DELETED));
    }
}
