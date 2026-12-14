package com.blog.post.domain;

import jakarta.persistence.Embeddable;

@Embeddable
public record PostTitle(String value) {

    public static final int MIN_LENGTH = 1;
    public static final int MAX_LENGTH = 100;

    public PostTitle {
        if (value == null) {
            throw new PostDomainException(
                    PostErrorCode.INVALID_POST_TITLE, "게시물 제목은 비어 있을 수 없습니다.");
        }
        String normalized = value.trim();
        if (normalized.length() < MIN_LENGTH || normalized.length() > MAX_LENGTH) {
            throw new PostDomainException(PostErrorCode.INVALID_POST_TITLE);
        }
        value = normalized;
    }
}
