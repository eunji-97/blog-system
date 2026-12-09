package com.blog.common.exception;

import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {

    private final String code;
    private final ErrorCategory category;

    public BusinessException(String code, ErrorCategory category, String message) {
        super(message);
        this.code = code;
        this.category = category;
    }

    public BusinessException(String code, ErrorCategory category, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.category = category;
    }
}
