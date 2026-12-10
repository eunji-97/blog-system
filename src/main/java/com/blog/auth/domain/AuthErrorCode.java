package com.blog.auth.domain;

import com.blog.common.exception.ErrorCategory;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AuthErrorCode {
    AUTHENTICATION_REQUIRED(ErrorCategory.UNAUTHORIZED, "인증이 필요합니다."),
    INVALID_CREDENTIALS(ErrorCategory.UNAUTHORIZED, "이메일 또는 비밀번호가 일치하지 않습니다."),
    INVALID_TOKEN(ErrorCategory.UNAUTHORIZED, "유효하지 않은 액세스 토큰입니다."),
    EXPIRED_TOKEN(ErrorCategory.UNAUTHORIZED, "만료된 액세스 토큰입니다.");

    private final ErrorCategory category;
    private final String defaultMessage;
}
