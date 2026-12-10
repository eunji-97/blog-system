package com.blog.auth.web.request;

import jakarta.validation.constraints.NotBlank;

public record LogoutRequest(@NotBlank(message = "리프레시 토큰은 비어 있을 수 없습니다.") String refreshToken) {

    @Override
    public String toString() {
        return "LogoutRequest[refreshToken=****]";
    }
}
