package com.blog.member.domain;

import jakarta.persistence.Embeddable;
import java.util.regex.Pattern;

@Embeddable
public record Nickname(String value) {

    public static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 20;

    private static final Pattern NICKNAME_PATTERN = Pattern.compile("^[가-힣0-9]+$");

    public Nickname {
        if (value == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_NICKNAME, "닉네임은 비어 있을 수 없습니다.");
        }
        int length = value.length();
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            throw new MemberDomainException(
                    MemberErrorCode.INVALID_NICKNAME, "닉네임 길이는 2자 이상 20자 이하이어야 합니다.");
        }
        if (!NICKNAME_PATTERN.matcher(value).matches()) {
            throw new MemberDomainException(MemberErrorCode.INVALID_NICKNAME);
        }
    }
}
