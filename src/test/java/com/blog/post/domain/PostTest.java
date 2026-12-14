package com.blog.post.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PostTest {

    private static final Long AUTHOR_ID = 10L;
    private static final PostTitle VALID_TITLE = new PostTitle("첫 번째 게시물");
    private static final PostContent VALID_CONTENT = new PostContent("게시물 본문 내용입니다.");
    private static final Instant CREATED_AT = Instant.parse("2026-12-11T05:00:00Z");

    @Test
    void createsActivePostWithValidatedFieldsOwnershipAndVisibility() {
        Post publicPost =
                Post.create(
                        AUTHOR_ID, VALID_TITLE, VALID_CONTENT, PostVisibility.PUBLIC, CREATED_AT);
        Post privatePost =
                Post.create(
                        AUTHOR_ID, VALID_TITLE, VALID_CONTENT, PostVisibility.PRIVATE, CREATED_AT);

        assertThat(publicPost.getId()).isNull();
        assertThat(publicPost.getAuthorId()).isEqualTo(AUTHOR_ID);
        assertThat(publicPost.getTitle()).isEqualTo(VALID_TITLE);
        assertThat(publicPost.getContent()).isEqualTo(VALID_CONTENT);
        assertThat(publicPost.getVisibility()).isEqualTo(PostVisibility.PUBLIC);
        assertThat(publicPost.isPrivate()).isFalse();
        assertThat(publicPost.getStatus()).isEqualTo(PostStatus.ACTIVE);
        assertThat(publicPost.isDeleted()).isFalse();
        assertThat(publicPost.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(publicPost.getUpdatedAt()).isEqualTo(CREATED_AT);
        assertThat(publicPost.getDeletedAt()).isNull();
        assertThat(publicPost.isOwnedBy(AUTHOR_ID)).isTrue();
        assertThat(publicPost.isOwnedBy(99L)).isFalse();
        assertThat(publicPost.isOwnedBy(null)).isFalse();
        assertThat(publicPost.toString())
                .contains("첫 번째 게시물")
                .contains("PUBLIC")
                .doesNotContain(VALID_CONTENT.value());

        assertThat(privatePost.getVisibility()).isEqualTo(PostVisibility.PRIVATE);
        assertThat(privatePost.isPrivate()).isTrue();
    }

    @Test
    void rejectsNullRequiredArgumentsWhenCreating() {
        assertThatThrownBy(() ->
                        Post.create(
                                null,
                                VALID_TITLE,
                                VALID_CONTENT,
                                PostVisibility.PUBLIC,
                                CREATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        Post.create(
                                AUTHOR_ID, null, VALID_CONTENT, PostVisibility.PUBLIC, CREATED_AT))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.INVALID_POST_TITLE));
        assertThatThrownBy(() ->
                        Post.create(
                                AUTHOR_ID, VALID_TITLE, null, PostVisibility.PUBLIC, CREATED_AT))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.INVALID_POST_CONTENT));
        assertThatThrownBy(
                        () -> Post.create(AUTHOR_ID, VALID_TITLE, VALID_CONTENT, null, CREATED_AT))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.INVALID_POST_VISIBILITY));
        assertThatThrownBy(() ->
                        Post.create(
                                AUTHOR_ID, VALID_TITLE, VALID_CONTENT, PostVisibility.PUBLIC, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updatesTitleContentVisibilityAndUpdatedAtWhilePreservingCreatedAt() {
        Post post =
                Post.create(
                        AUTHOR_ID, VALID_TITLE, VALID_CONTENT, PostVisibility.PUBLIC, CREATED_AT);
        PostTitle updatedTitle = new PostTitle("수정된 제목");
        PostContent updatedContent = new PostContent("수정된 본문입니다.");
        Instant updatedAt = CREATED_AT.plusSeconds(120);

        post.update(updatedTitle, updatedContent, PostVisibility.PRIVATE, updatedAt);

        assertThat(post.getTitle()).isEqualTo(updatedTitle);
        assertThat(post.getContent()).isEqualTo(updatedContent);
        assertThat(post.getVisibility()).isEqualTo(PostVisibility.PRIVATE);
        assertThat(post.isPrivate()).isTrue();
        assertThat(post.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(post.getUpdatedAt()).isEqualTo(updatedAt);
        assertThat(post.getAuthorId()).isEqualTo(AUTHOR_ID);
    }

    @Test
    void rejectsNullArgumentsWhenUpdatingWithoutMutatingState() {
        Post post =
                Post.create(
                        AUTHOR_ID, VALID_TITLE, VALID_CONTENT, PostVisibility.PUBLIC, CREATED_AT);
        Instant updatedAt = CREATED_AT.plusSeconds(60);

        assertThatThrownBy(
                        () -> post.update(null, VALID_CONTENT, PostVisibility.PRIVATE, updatedAt))
                .isInstanceOf(PostDomainException.class);
        assertThatThrownBy(() -> post.update(VALID_TITLE, null, PostVisibility.PRIVATE, updatedAt))
                .isInstanceOf(PostDomainException.class);
        assertThatThrownBy(() -> post.update(VALID_TITLE, VALID_CONTENT, null, updatedAt))
                .isInstanceOf(PostDomainException.class);
        assertThatThrownBy(
                        () -> post.update(VALID_TITLE, VALID_CONTENT, PostVisibility.PRIVATE, null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(post.getTitle()).isEqualTo(VALID_TITLE);
        assertThat(post.getContent()).isEqualTo(VALID_CONTENT);
        assertThat(post.getVisibility()).isEqualTo(PostVisibility.PUBLIC);
        assertThat(post.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    void softDeletesPostAndRecordsDeletedAt() {
        Post post =
                Post.create(
                        AUTHOR_ID, VALID_TITLE, VALID_CONTENT, PostVisibility.PRIVATE, CREATED_AT);
        Instant deletedAt = CREATED_AT.plusSeconds(300);

        post.delete(deletedAt);

        assertThat(post.getStatus()).isEqualTo(PostStatus.DELETED);
        assertThat(post.isDeleted()).isTrue();
        assertThat(post.getDeletedAt()).isEqualTo(deletedAt);
        assertThat(post.getVisibility()).isEqualTo(PostVisibility.PRIVATE);
    }

    @Test
    void rejectsNullDeletedAtWithoutChangingStatus() {
        Post post =
                Post.create(
                        AUTHOR_ID, VALID_TITLE, VALID_CONTENT, PostVisibility.PUBLIC, CREATED_AT);

        assertThatThrownBy(() -> post.delete(null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(post.getStatus()).isEqualTo(PostStatus.ACTIVE);
        assertThat(post.isDeleted()).isFalse();
        assertThat(post.getDeletedAt()).isNull();
    }

    @Test
    void rejectsUpdateAndReDeleteOnAlreadyDeletedPost() {
        Post post =
                Post.create(
                        AUTHOR_ID, VALID_TITLE, VALID_CONTENT, PostVisibility.PUBLIC, CREATED_AT);
        Instant deletedAt = CREATED_AT.plusSeconds(300);
        post.delete(deletedAt);

        assertThatThrownBy(() ->
                        post.update(
                                new PostTitle("변경 불가"),
                                new PostContent("본문"),
                                PostVisibility.PRIVATE,
                                deletedAt.plusSeconds(10)))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception -> {
                    PostDomainException domainException = (PostDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(PostErrorCode.ALREADY_DELETED);
                    assertThat(domainException.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                });

        assertThatThrownBy(() -> post.delete(deletedAt.plusSeconds(20)))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception ->
                        assertThat(((PostDomainException) exception).getErrorCode())
                                .isEqualTo(PostErrorCode.ALREADY_DELETED));

        assertThat(post.getDeletedAt()).isEqualTo(deletedAt);
        assertThat(post.getTitle()).isEqualTo(VALID_TITLE);
    }
}
