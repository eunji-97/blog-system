package com.blog.comment.web.request;

import com.blog.comment.domain.CommentContent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentCreateRequest(
        @NotBlank(message = "댓글 본문은 비어 있을 수 없습니다.")
                @Size(max = CommentContent.MAX_LENGTH, message = "댓글 본문은 1,000자를 초과할 수 없습니다.")
                String content,
        Long parentId) {}
