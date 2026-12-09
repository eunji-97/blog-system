package com.blog.member.domain;

import jakarta.persistence.Embeddable;
import java.util.Locale;
import java.util.regex.Pattern;

@Embeddable
public record Email(String value) {

    public static final int MAX_LENGTH = 254;

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "^(?![.])(?!.*\\.\\.)[a-z0-9._%+-]+(?<![.])@(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,}$");

    public Email {
        if (value == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_EMAIL, "이메일은 비어 있을 수 없습니다.");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new MemberDomainException(MemberErrorCode.INVALID_EMAIL, "이메일은 비어 있을 수 없습니다.");
        }
        if (normalized.length() > MAX_LENGTH) {
            throw new MemberDomainException(
                    MemberErrorCode.INVALID_EMAIL, "이메일 길이는 254자를 초과할 수 없습니다.");
        }
        if (!EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new MemberDomainException(MemberErrorCode.INVALID_EMAIL);
        }
        value = normalized;
    }
}
