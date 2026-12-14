package com.blog.member.domain;

import com.blog.common.exception.BusinessException;
import lombok.Getter;

@Getter
public class MemberDomainException extends BusinessException {

    private final MemberErrorCode errorCode;

    public MemberDomainException(MemberErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage());
    }

    public MemberDomainException(MemberErrorCode errorCode, String message) {
        super(errorCode.name(), errorCode.getCategory(), message);
        this.errorCode = errorCode;
    }

    public MemberDomainException(MemberErrorCode errorCode, Throwable cause) {
        super(errorCode.name(), errorCode.getCategory(), errorCode.getDefaultMessage(), cause);
        this.errorCode = errorCode;
    }
}
