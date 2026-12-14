package com.blog.comment.web.response;

import com.blog.comment.application.CommentThreadResult;
import java.time.Instant;
import java.util.List;

public record CommentThreadResponse(
        Long id,
        Long postId,
        Long authorId,
        String authorNickname,
        String authorProfileImageUrl,
        String content,
        Instant createdAt,
        Instant updatedAt,
        List<CommentResponse> replies) {

    public CommentThreadResponse {
        replies = List.copyOf(replies);
    }

    public static CommentThreadResponse from(CommentThreadResult result) {
        List<CommentResponse> replyResponses =
                result.replies().stream().map(CommentResponse::from).toList();
        return new CommentThreadResponse(
                result.id(),
                result.postId(),
                result.authorId(),
                result.authorNickname(),
                result.authorProfileImageUrl(),
                result.content(),
                result.createdAt(),
                result.updatedAt(),
                replyResponses);
    }
}
