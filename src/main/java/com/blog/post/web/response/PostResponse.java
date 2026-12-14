package com.blog.post.web.response;

import com.blog.post.application.PostResult;
import com.blog.post.domain.PostVisibility;
import java.time.Instant;

public record PostResponse(
        Long id,
        String title,
        String content,
        PostVisibility visibility,
        Long authorId,
        String authorNickname,
        String authorProfileImageUrl,
        Instant createdAt,
        Instant updatedAt) {

    public static PostResponse from(PostResult result) {
        return new PostResponse(
                result.id(),
                result.title(),
                result.content(),
                result.visibility(),
                result.authorId(),
                result.authorNickname(),
                result.authorProfileImageUrl(),
                result.createdAt(),
                result.updatedAt());
    }
}
