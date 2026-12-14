package com.blog.post.application;

import com.blog.post.domain.Post;
import com.blog.post.domain.PostVisibility;
import java.time.Instant;

public record PostResult(
        Long id,
        String title,
        String content,
        PostVisibility visibility,
        Long authorId,
        String authorNickname,
        Instant createdAt,
        Instant updatedAt) {

    public static PostResult from(Post post, String authorNickname) {
        return new PostResult(
                post.getId(),
                post.getTitle().value(),
                post.getContent().value(),
                post.getVisibility(),
                post.getAuthorId(),
                authorNickname,
                post.getCreatedAt(),
                post.getUpdatedAt());
    }
}
