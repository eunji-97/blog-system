package com.blog.auth.web.response;

import com.blog.auth.application.LoginResult;

public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds) {

    public static LoginResponse from(LoginResult result) {
        return new LoginResponse(
                result.accessToken(), result.tokenType(), result.expiresInSeconds());
    }

    @Override
    public String toString() {
        return "LoginResponse[accessToken=****, tokenType="
                + tokenType
                + ", expiresInSeconds="
                + expiresInSeconds
                + "]";
    }
}
