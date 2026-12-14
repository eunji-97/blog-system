package com.blog.member.domain;

import com.blog.common.exception.ErrorCategory;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MemberErrorCode {
    INVALID_EMAIL(ErrorCategory.INVALID_INPUT, "이메일 형식이 올바르지 않습니다."),
    INVALID_RAW_PASSWORD(
            ErrorCategory.INVALID_INPUT,
            "원문 비밀번호는 영문 대문자, 영문 소문자, 숫자, 특수문자를 각각 최소 1자 이상 포함해야 합니다."),
    INVALID_PASSWORD_HASH(ErrorCategory.INVALID_INPUT, "비밀번호 해시는 비어 있을 수 없습니다."),
    INVALID_NICKNAME(ErrorCategory.INVALID_INPUT, "닉네임은 완성형 한글과 숫자만 포함해야 합니다."),
    DUPLICATE_EMAIL(ErrorCategory.CONFLICT, "이미 등록된 이메일입니다."),
    DUPLICATE_NICKNAME(ErrorCategory.CONFLICT, "이미 등록된 닉네임입니다."),
    MEMBER_NOT_FOUND(ErrorCategory.NOT_FOUND, "회원을 찾을 수 없습니다."),
    INVALID_CURRENT_PASSWORD(ErrorCategory.INVALID_INPUT, "현재 비밀번호가 일치하지 않습니다."),
    SAME_AS_CURRENT_PASSWORD(ErrorCategory.INVALID_INPUT, "신규 비밀번호는 현재 비밀번호와 달라야 합니다."),
    ALREADY_WITHDRAWN(ErrorCategory.CONFLICT, "이미 탈퇴한 회원입니다."),
    INVALID_PROFILE_IMAGE(ErrorCategory.INVALID_INPUT, "지원하지 않거나 손상된 프로필 이미지 파일입니다."),
    PROFILE_IMAGE_TOO_LARGE(ErrorCategory.PAYLOAD_TOO_LARGE, "프로필 이미지 크기는 5MB를 초과할 수 없습니다."),
    PROFILE_IMAGE_NOT_FOUND(ErrorCategory.NOT_FOUND, "프로필 이미지를 찾을 수 없습니다.");

    private final ErrorCategory category;
    private final String defaultMessage;
}
