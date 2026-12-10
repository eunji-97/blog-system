package com.blog.auth.application;

public record LoginResult(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        String refreshToken,
        long refreshTokenExpiresInSeconds) {

    public static final String BEARER_TOKEN_TYPE = "Bearer";

    public static LoginResult bearer(
            String accessToken,
            long expiresInSeconds,
            String refreshToken,
            long refreshTokenExpiresInSeconds) {
        return new LoginResult(
                accessToken,
                BEARER_TOKEN_TYPE,
                expiresInSeconds,
                refreshToken,
                refreshTokenExpiresInSeconds);
    }

    @Override
    public String toString() {
        return "LoginResult[accessToken=****, tokenType="
                + tokenType
                + ", expiresInSeconds="
                + expiresInSeconds
                + ", refreshToken=****, refreshTokenExpiresInSeconds="
                + refreshTokenExpiresInSeconds
                + "]";
    }
}
