package com.blog.auth.domain;

import com.blog.common.exception.BusinessException;
import lombok.Getter;

@Getter
public class AuthException extends BusinessException {

    private final AuthErrorCode errorCode;

    public AuthException(AuthErrorCode errorCode) {
        super(errorCode.name(), errorCode.getCategory(), errorCode.getDefaultMessage());
        this.errorCode = errorCode;
    }

    public AuthException(AuthErrorCode errorCode, Throwable cause) {
        super(errorCode.name(), errorCode.getCategory(), errorCode.getDefaultMessage(), cause);
        this.errorCode = errorCode;
    }
}
