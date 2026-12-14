package com.blog.post.domain;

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
        name = "posts",
        indexes = {
            @Index(
                    name = "idx_posts_status_visibility_created_at_id",
                    columnList = "status, visibility, created_at, id"),
            @Index(
                    name = "idx_posts_author_status_created_at_id",
                    columnList = "author_id, status, created_at, id")
        })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@ToString(
        of = {
            "id",
            "authorId",
            "title",
            "visibility",
            "status",
            "createdAt",
            "updatedAt",
            "deletedAt"
        })
public class Post {

    private static final int ENUM_MAX_LENGTH = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "author_id", nullable = false)
    private Long authorId;

    @Embedded
    @AttributeOverride(
            name = "value",
            column = @Column(name = "title", nullable = false, length = PostTitle.MAX_LENGTH))
    private PostTitle title;

    @Embedded
    @AttributeOverride(
            name = "value",
            column = @Column(name = "content", nullable = false, length = PostContent.MAX_LENGTH))
    private PostContent content;

    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = ENUM_MAX_LENGTH)
    private PostVisibility visibility;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = ENUM_MAX_LENGTH)
    private PostStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at", nullable = true)
    private Instant deletedAt;

    private Post(
            Long authorId,
            PostTitle title,
            PostContent content,
            PostVisibility visibility,
            Instant now) {
        this.authorId = authorId;
        this.title = title;
        this.content = content;
        this.visibility = visibility;
        this.status = PostStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Post create(
            Long authorId,
            PostTitle title,
            PostContent content,
            PostVisibility visibility,
            Instant now) {
        if (authorId == null) {
            throw new IllegalArgumentException("작성자 식별자는 비어 있을 수 없습니다.");
        }
        validateContentFields(title, content, visibility);
        if (now == null) {
            throw new IllegalArgumentException("작성 시각은 비어 있을 수 없습니다.");
        }
        return new Post(authorId, title, content, visibility, now);
    }

    public boolean isOwnedBy(Long memberId) {
        return this.authorId.equals(memberId);
    }

    public boolean isPrivate() {
        return this.visibility == PostVisibility.PRIVATE;
    }

    public boolean isDeleted() {
        return this.status == PostStatus.DELETED;
    }

    public void update(
            PostTitle newTitle, PostContent newContent, PostVisibility newVisibility, Instant now) {
        ensureActive();
        validateContentFields(newTitle, newContent, newVisibility);
        if (now == null) {
            throw new IllegalArgumentException("수정 시각은 비어 있을 수 없습니다.");
        }
        this.title = newTitle;
        this.content = newContent;
        this.visibility = newVisibility;
        this.updatedAt = now;
    }

    public void delete(Instant deletedAt) {
        ensureActive();
        if (deletedAt == null) {
            throw new IllegalArgumentException("삭제 시각은 비어 있을 수 없습니다.");
        }
        this.status = PostStatus.DELETED;
        this.deletedAt = deletedAt;
    }

    private static void validateContentFields(
            PostTitle title, PostContent content, PostVisibility visibility) {
        if (title == null) {
            throw new PostDomainException(
                    PostErrorCode.INVALID_POST_TITLE, "게시물 제목은 비어 있을 수 없습니다.");
        }
        if (content == null) {
            throw new PostDomainException(
                    PostErrorCode.INVALID_POST_CONTENT, "게시물 본문은 비어 있을 수 없습니다.");
        }
        if (visibility == null) {
            throw new PostDomainException(PostErrorCode.INVALID_POST_VISIBILITY);
        }
    }

    private void ensureActive() {
        if (isDeleted()) {
            throw new PostDomainException(PostErrorCode.ALREADY_DELETED);
        }
    }
}
