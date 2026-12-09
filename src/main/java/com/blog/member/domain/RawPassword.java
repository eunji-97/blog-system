package com.blog.member.domain;

import java.util.regex.Pattern;

public record RawPassword(String value) {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 72;

    private static final Pattern UPPERCASE_PATTERN = Pattern.compile("[A-Z]");
    private static final Pattern LOWERCASE_PATTERN = Pattern.compile("[a-z]");
    private static final Pattern DIGIT_PATTERN = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL_CHAR_PATTERN = Pattern.compile("\\p{Punct}");

    public RawPassword {
        if (value == null) {
            throw new MemberDomainException(
                    MemberErrorCode.INVALID_RAW_PASSWORD, "원문 비밀번호는 비어 있을 수 없습니다.");
        }
        int length = value.length();
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            throw new MemberDomainException(
                    MemberErrorCode.INVALID_RAW_PASSWORD, "원문 비밀번호 길이는 8자 이상 72자 이하이어야 합니다.");
        }
        if (!containsRequiredCharacterTypes(value)) {
            throw new MemberDomainException(MemberErrorCode.INVALID_RAW_PASSWORD);
        }
    }

    private static boolean containsRequiredCharacterTypes(String rawValue) {
        return UPPERCASE_PATTERN.matcher(rawValue).find()
                && LOWERCASE_PATTERN.matcher(rawValue).find()
                && DIGIT_PATTERN.matcher(rawValue).find()
                && SPECIAL_CHAR_PATTERN.matcher(rawValue).find();
    }

    @Override
    public String toString() {
        return "RawPassword[****]";
    }
}
