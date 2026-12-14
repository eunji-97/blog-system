package com.blog.post.domain;

import jakarta.persistence.Embeddable;

@Embeddable
public record PostContent(String value) {

    public static final int MIN_LENGTH = 1;
    public static final int MAX_LENGTH = 10_000;

    public PostContent {
        if (value == null || value.isBlank()) {
            throw new PostDomainException(
                    PostErrorCode.INVALID_POST_CONTENT, "게시물 본문은 비어 있을 수 없습니다.");
        }
        if (value.length() > MAX_LENGTH) {
            throw new PostDomainException(PostErrorCode.INVALID_POST_CONTENT);
        }
    }
}
