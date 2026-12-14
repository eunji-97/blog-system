package com.blog.post.web.request;

import com.blog.post.domain.PostContent;
import com.blog.post.domain.PostTitle;
import com.blog.post.domain.PostVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdatePostRequest(
        @NotBlank(message = "게시물 제목은 비어 있을 수 없습니다.")
                @Size(max = PostTitle.MAX_LENGTH, message = "게시물 제목은 100자를 초과할 수 없습니다.")
                String title,
        @NotBlank(message = "게시물 본문은 비어 있을 수 없습니다.")
                @Size(max = PostContent.MAX_LENGTH, message = "게시물 본문은 10,000자를 초과할 수 없습니다.")
                String content,
        @NotNull(message = "게시물 공개 범위는 비어 있을 수 없습니다.") PostVisibility visibility) {}
