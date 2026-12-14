package com.blog.member.domain;

public final class ProfileImageValidator {

    public static final int MAX_SIZE_BYTES = 5 * 1024 * 1024;

    private ProfileImageValidator() {}

    public static ProfileImageType validate(byte[] bytes, String declaredContentType) {
        if (bytes == null || bytes.length == 0) {
            throw new MemberDomainException(
                    MemberErrorCode.INVALID_PROFILE_IMAGE, "프로필 이미지 파일은 비어 있을 수 없습니다.");
        }
        if (bytes.length > MAX_SIZE_BYTES) {
            throw new MemberDomainException(MemberErrorCode.PROFILE_IMAGE_TOO_LARGE);
        }
        ProfileImageType detectedType =
                ProfileImageType.detect(bytes)
                        .orElseThrow(() ->
                                new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE));
        validateDeclaredContentType(declaredContentType, detectedType);
        return detectedType;
    }

    private static void validateDeclaredContentType(
            String declaredContentType, ProfileImageType detectedType) {
        if (declaredContentType == null || declaredContentType.isBlank()) {
            return;
        }
        ProfileImageType declaredType =
                ProfileImageType.fromMediaType(declaredContentType)
                        .orElseThrow(() ->
                                new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE));
        if (declaredType != detectedType) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
    }
}
