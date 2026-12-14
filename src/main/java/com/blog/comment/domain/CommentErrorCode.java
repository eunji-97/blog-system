package com.blog.comment.domain;

import com.blog.common.exception.ErrorCategory;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CommentErrorCode {
    INVALID_COMMENT_CONTENT(ErrorCategory.INVALID_INPUT, "댓글 본문은 1자 이상 1,000자 이하이어야 합니다."),
    COMMENT_DEPTH_EXCEEDED(ErrorCategory.INVALID_INPUT, "대댓글에는 대댓글을 작성할 수 없습니다."),
    INVALID_PAGE_REQUEST(ErrorCategory.INVALID_INPUT, "페이지 번호는 0 이상, 페이지 크기는 1 이상 100 이하이어야 합니다."),
    COMMENT_ACCESS_DENIED(ErrorCategory.FORBIDDEN, "댓글에 대한 권한이 없습니다."),
    COMMENT_NOT_FOUND(ErrorCategory.NOT_FOUND, "댓글을 찾을 수 없습니다."),
    ALREADY_DELETED(ErrorCategory.CONFLICT, "이미 삭제된 댓글입니다.");

    private final ErrorCategory category;
    private final String defaultMessage;
}
