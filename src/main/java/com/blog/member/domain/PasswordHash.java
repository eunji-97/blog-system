package com.blog.member.domain;

import jakarta.persistence.Embeddable;

@Embeddable
public record PasswordHash(String value) {

    public PasswordHash {
        if (value == null || value.isBlank()) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PASSWORD_HASH);
        }
    }

    @Override
    public String toString() {
        return "PasswordHash[****]";
    }
}
