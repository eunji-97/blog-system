package com.blog.comment.application;

import com.blog.comment.domain.Comment;
import java.time.Instant;

public record CommentResult(
        Long id,
        Long postId,
        Long parentId,
        Long authorId,
        String authorNickname,
        String authorProfileImageUrl,
        String content,
        Instant createdAt,
        Instant updatedAt) {

    public static CommentResult from(
            Comment comment, String authorNickname, String authorProfileImageUrl) {
        return new CommentResult(
                comment.getId(),
                comment.getPostId(),
                comment.getParentId(),
                comment.getAuthorId(),
                authorNickname,
                authorProfileImageUrl,
                comment.getContent().value(),
                comment.getCreatedAt(),
                comment.getUpdatedAt());
    }
}
