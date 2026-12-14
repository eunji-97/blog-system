package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ProfileImageKeyTest {

    @Test
    void generatesValidKeysForAllSupportedTypesAndResolvesImageType() {
        ProfileImageKey jpegKey = ProfileImageKey.generate(ProfileImageType.JPEG);
        ProfileImageKey pngKey = ProfileImageKey.generate(ProfileImageType.PNG);
        ProfileImageKey webpKey = ProfileImageKey.generate(ProfileImageType.WEBP);

        assertThat(jpegKey.value()).endsWith(".jpg");
        assertThat(jpegKey.imageType()).isEqualTo(ProfileImageType.JPEG);
        assertThat(pngKey.value()).endsWith(".png");
        assertThat(pngKey.imageType()).isEqualTo(ProfileImageType.PNG);
        assertThat(webpKey.value()).endsWith(".webp");
        assertThat(webpKey.imageType()).isEqualTo(ProfileImageType.WEBP);
        assertThat(jpegKey.value()).isNotEqualTo(pngKey.value());
        assertThat(ProfileImageKey.tryParse(pngKey.value())).contains(pngKey);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "   ",
                "../etc/passwd",
                "../../secret.png",
                "sub/550e8400-e29b-41d4-a716-446655440000.png",
                "550e8400-e29b-41d4-a716-446655440000.gif",
                "550E8400-E29B-41D4-A716-446655440000.png",
                "not-a-uuid.jpg",
                "550e8400-e29b-41d4-a716-446655440000.jpeg"
            })
    void rejectsInvalidAndTraversalKeys(String rawKey) {
        assertThat(ProfileImageKey.tryParse(rawKey)).isEmpty();
        assertThatThrownBy(() -> new ProfileImageKey(rawKey))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                });
    }

    @Test
    void rejectsNullTypeOnGenerateAndUnsupportedExtension() {
        assertThatThrownBy(() -> ProfileImageKey.generate(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));

        assertThatThrownBy(() -> ProfileImageType.fromExtension("gif"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));
    }
}
