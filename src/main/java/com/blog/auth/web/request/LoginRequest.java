package com.blog.auth.web.request;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "이메일은 비어 있을 수 없습니다.") String email,
        @NotBlank(message = "원문 비밀번호는 비어 있을 수 없습니다.") String rawPassword) {

    @Override
    public String toString() {
        return "LoginRequest[email=" + email + ", rawPassword=****]";
    }
}
