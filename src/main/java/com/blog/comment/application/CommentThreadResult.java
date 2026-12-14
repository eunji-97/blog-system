package com.blog.comment.application;

import com.blog.comment.domain.Comment;
import java.time.Instant;
import java.util.List;

public record CommentThreadResult(
        Long id,
        Long postId,
        Long authorId,
        String authorNickname,
        String authorProfileImageUrl,
        String content,
        Instant createdAt,
        Instant updatedAt,
        List<CommentResult> replies) {

    public CommentThreadResult {
        replies = List.copyOf(replies);
    }

    public static CommentThreadResult from(
            Comment parent,
            String authorNickname,
            String authorProfileImageUrl,
            List<CommentResult> replies) {
        return new CommentThreadResult(
                parent.getId(),
                parent.getPostId(),
                parent.getAuthorId(),
                authorNickname,
                authorProfileImageUrl,
                parent.getContent().value(),
                parent.getCreatedAt(),
                parent.getUpdatedAt(),
                replies);
    }
}
