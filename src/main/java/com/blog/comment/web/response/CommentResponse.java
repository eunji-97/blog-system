package com.blog.comment.web.response;

import com.blog.comment.application.CommentResult;
import java.time.Instant;

public record CommentResponse(
        Long id,
        Long postId,
        Long parentId,
        Long authorId,
        String authorNickname,
        String authorProfileImageUrl,
        String content,
        Instant createdAt,
        Instant updatedAt) {

    public static CommentResponse from(CommentResult result) {
        return new CommentResponse(
                result.id(),
                result.postId(),
                result.parentId(),
                result.authorId(),
                result.authorNickname(),
                result.authorProfileImageUrl(),
                result.content(),
                result.createdAt(),
                result.updatedAt());
    }
}
