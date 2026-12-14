package com.blog.post.web.response;

import com.blog.post.application.PostSummaryResult;
import com.blog.post.domain.PostVisibility;
import java.time.Instant;

public record PostSummaryResponse(
        Long id,
        String title,
        PostVisibility visibility,
        Long authorId,
        String authorNickname,
        String authorProfileImageUrl,
        Instant createdAt,
        Instant updatedAt) {

    public static PostSummaryResponse from(PostSummaryResult result) {
        return new PostSummaryResponse(
                result.id(),
                result.title(),
                result.visibility(),
                result.authorId(),
                result.authorNickname(),
                result.authorProfileImageUrl(),
                result.createdAt(),
                result.updatedAt());
    }
}
