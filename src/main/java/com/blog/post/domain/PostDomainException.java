package com.blog.post.domain;

import com.blog.common.exception.BusinessException;
import lombok.Getter;

@Getter
public class PostDomainException extends BusinessException {

    private final PostErrorCode errorCode;

    public PostDomainException(PostErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage());
    }

    public PostDomainException(PostErrorCode errorCode, String message) {
        super(errorCode.name(), errorCode.getCategory(), message);
        this.errorCode = errorCode;
    }
}
