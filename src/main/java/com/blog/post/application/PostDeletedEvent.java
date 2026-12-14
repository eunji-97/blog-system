package com.blog.post.application;

import java.time.Instant;

public record PostDeletedEvent(Long postId, Instant deletedAt) {

    public PostDeletedEvent {
        if (postId == null) {
            throw new IllegalArgumentException("게시물 식별자는 비어 있을 수 없습니다.");
        }
        if (deletedAt == null) {
            throw new IllegalArgumentException("삭제 시각은 비어 있을 수 없습니다.");
        }
    }
}
