package com.blog.comment.domain;

import jakarta.persistence.Embeddable;

@Embeddable
public record CommentContent(String value) {

    public static final int MIN_LENGTH = 1;
    public static final int MAX_LENGTH = 1_000;

    public CommentContent {
        if (value == null) {
            throw new CommentDomainException(
                    CommentErrorCode.INVALID_COMMENT_CONTENT, "댓글 본문은 비어 있을 수 없습니다.");
        }
        String normalized = value.trim();
        if (normalized.length() < MIN_LENGTH || normalized.length() > MAX_LENGTH) {
            throw new CommentDomainException(CommentErrorCode.INVALID_COMMENT_CONTENT);
        }
        value = normalized;
    }
}
