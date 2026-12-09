package com.blog.common.web.response;

import com.blog.common.exception.CommonErrorCode;
import java.time.Instant;

public record ErrorResponse(String code, String message, Instant timestamp) {

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(code, message, Instant.now());
    }

    public static ErrorResponse of(CommonErrorCode errorCode) {
        return of(errorCode.name(), errorCode.getDefaultMessage());
    }
}
