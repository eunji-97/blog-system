package com.blog.comment.domain;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Entity
@Table(
        name = "comments",
        indexes = {
            @Index(
                    name = "idx_comments_post_parent_status_created_at_id",
                    columnList = "post_id, parent_id, status, created_at, id"),
            @Index(
                    name = "idx_comments_parent_status_created_at_id",
                    columnList = "parent_id, status, created_at, id")
        })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@ToString(
        of = {
            "id",
            "postId",
            "authorId",
            "parentId",
            "status",
            "createdAt",
            "updatedAt",
            "deletedAt"
        })
public class Comment {

    private static final int ENUM_MAX_LENGTH = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "post_id", nullable = false)
    private Long postId;

    @Column(name = "author_id", nullable = false)
    private Long authorId;

    @Column(name = "parent_id", nullable = true)
    private Long parentId;

    @Embedded
    @AttributeOverride(
            name = "value",
            column =
                    @Column(name = "content", nullable = false, length = CommentContent.MAX_LENGTH))
    private CommentContent content;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = ENUM_MAX_LENGTH)
    private CommentStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at", nullable = true)
    private Instant deletedAt;

    private Comment(
            Long postId, Long authorId, Long parentId, CommentContent content, Instant now) {
        this.postId = postId;
        this.authorId = authorId;
        this.parentId = parentId;
        this.content = content;
        this.status = CommentStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Comment create(Long postId, Long authorId, CommentContent content, Instant now) {
        validateCreationArgs(postId, authorId, content, now);
        return new Comment(postId, authorId, null, content, now);
    }

    public static Comment createReply(
            Long postId, Long authorId, Comment parent, CommentContent content, Instant now) {
        validateCreationArgs(postId, authorId, content, now);
        if (parent == null) {
            throw new IllegalArgumentException("부모 댓글은 비어 있을 수 없습니다.");
        }
        if (parent.getId() == null) {
            throw new IllegalArgumentException("부모 댓글 식별자는 비어 있을 수 없습니다.");
        }
        if (parent.isDeleted() || !parent.belongsToPost(postId)) {
            throw new CommentDomainException(CommentErrorCode.COMMENT_NOT_FOUND);
        }
        parent.ensureCanHaveReply();
        return new Comment(postId, authorId, parent.getId(), content, now);
    }

    public boolean isParent() {
        return this.parentId == null;
    }

    public boolean isReply() {
        return this.parentId != null;
    }

    public boolean isOwnedBy(Long memberId) {
        return this.authorId.equals(memberId);
    }

    public boolean belongsToPost(Long targetPostId) {
        return this.postId.equals(targetPostId);
    }

    public boolean isDeleted() {
        return this.status == CommentStatus.DELETED;
    }

    public void ensureCanHaveReply() {
        if (isReply()) {
            throw new CommentDomainException(CommentErrorCode.COMMENT_DEPTH_EXCEEDED);
        }
    }

    public void update(CommentContent newContent, Instant now) {
        ensureActive();
        if (newContent == null) {
            throw new CommentDomainException(
                    CommentErrorCode.INVALID_COMMENT_CONTENT, "댓글 본문은 비어 있을 수 없습니다.");
        }
        if (now == null) {
            throw new IllegalArgumentException("수정 시각은 비어 있을 수 없습니다.");
        }
        this.content = newContent;
        this.updatedAt = now;
    }

    public void delete(Instant deletedAt) {
        ensureActive();
        if (deletedAt == null) {
            throw new IllegalArgumentException("삭제 시각은 비어 있을 수 없습니다.");
        }
        this.status = CommentStatus.DELETED;
        this.deletedAt = deletedAt;
    }

    private static void validateCreationArgs(
            Long postId, Long authorId, CommentContent content, Instant now) {
        if (postId == null) {
            throw new IllegalArgumentException("게시물 식별자는 비어 있을 수 없습니다.");
        }
        if (authorId == null) {
            throw new IllegalArgumentException("작성자 식별자는 비어 있을 수 없습니다.");
        }
        if (content == null) {
            throw new CommentDomainException(
                    CommentErrorCode.INVALID_COMMENT_CONTENT, "댓글 본문은 비어 있을 수 없습니다.");
        }
        if (now == null) {
            throw new IllegalArgumentException("작성 시각은 비어 있을 수 없습니다.");
        }
    }

    private void ensureActive() {
        if (isDeleted()) {
            throw new CommentDomainException(CommentErrorCode.ALREADY_DELETED);
        }
    }
}
