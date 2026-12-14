package com.blog.comment.domain;

import com.blog.common.exception.BusinessException;
import lombok.Getter;

@Getter
public class CommentDomainException extends BusinessException {

    private final CommentErrorCode errorCode;

    public CommentDomainException(CommentErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage());
    }

    public CommentDomainException(CommentErrorCode errorCode, String message) {
        super(errorCode.name(), errorCode.getCategory(), message);
        this.errorCode = errorCode;
    }
}
