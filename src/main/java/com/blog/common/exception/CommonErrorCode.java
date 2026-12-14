package com.blog.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CommonErrorCode {
    INVALID_INPUT("입력값이 올바르지 않습니다."),
    INVALID_REQUEST_BODY("요청 본문을 읽을 수 없습니다."),
    PAYLOAD_TOO_LARGE("업로드 파일 크기가 허용 한도를 초과했습니다."),
    DATA_CONFLICT("이미 등록된 정보와 중복됩니다."),
    INTERNAL_SERVER_ERROR("서버 내부 오류가 발생했습니다.");

    private final String defaultMessage;
}
