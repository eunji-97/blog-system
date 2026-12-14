package com.blog.post.domain;

import com.blog.common.exception.ErrorCategory;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PostErrorCode {
    INVALID_POST_TITLE(ErrorCategory.INVALID_INPUT, "게시물 제목은 1자 이상 100자 이하이어야 합니다."),
    INVALID_POST_CONTENT(ErrorCategory.INVALID_INPUT, "게시물 본문은 1자 이상 10,000자 이하이어야 합니다."),
    INVALID_POST_VISIBILITY(ErrorCategory.INVALID_INPUT, "게시물 공개 범위는 비어 있을 수 없습니다."),
    INVALID_PAGE_REQUEST(ErrorCategory.INVALID_INPUT, "페이지 번호는 0 이상, 페이지 크기는 1 이상 100 이하이어야 합니다."),
    POST_NOT_FOUND(ErrorCategory.NOT_FOUND, "게시물을 찾을 수 없습니다."),
    POST_ACCESS_DENIED(ErrorCategory.FORBIDDEN, "게시물에 대한 권한이 없습니다."),
    ALREADY_DELETED(ErrorCategory.CONFLICT, "이미 삭제된 게시물입니다.");

    private final ErrorCategory category;
    private final String defaultMessage;
}
