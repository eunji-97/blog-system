package com.blog.post.application;

import com.blog.post.domain.Post;
import com.blog.post.domain.PostVisibility;
import java.time.Instant;

public record PostSummaryResult(
        Long id,
        String title,
        PostVisibility visibility,
        Long authorId,
        String authorNickname,
        Instant createdAt,
        Instant updatedAt) {

    public static PostSummaryResult from(Post post, String authorNickname) {
        return new PostSummaryResult(
                post.getId(),
                post.getTitle().value(),
                post.getVisibility(),
                post.getAuthorId(),
                authorNickname,
                post.getCreatedAt(),
                post.getUpdatedAt());
    }
}
