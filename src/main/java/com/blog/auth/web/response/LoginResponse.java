package com.blog.auth.web.response;

import com.blog.auth.application.LoginResult;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        String refreshToken,
        long refreshTokenExpiresInSeconds) {

    public static LoginResponse from(LoginResult result) {
        return new LoginResponse(
                result.accessToken(),
                result.tokenType(),
                result.expiresInSeconds(),
                result.refreshToken(),
                result.refreshTokenExpiresInSeconds());
    }

    @Override
    public String toString() {
        return "LoginResponse[accessToken=****, tokenType="
                + tokenType
                + ", expiresInSeconds="
                + expiresInSeconds
                + ", refreshToken=****, refreshTokenExpiresInSeconds="
                + refreshTokenExpiresInSeconds
                + "]";
    }
}
