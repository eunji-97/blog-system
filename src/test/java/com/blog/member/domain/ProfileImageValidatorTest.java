package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ProfileImageValidatorTest {

    private static final byte[] JPEG_BYTES = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_BYTES = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] WEBP_BYTES = {
        'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'
    };

    @Test
    void acceptsValidJpegPngAndWebpIncludingExactMaxSizeBoundary() {
        assertThat(ProfileImageValidator.validate(JPEG_BYTES, "IMAGE/JPEG; charset=binary"))
                .isEqualTo(ProfileImageType.JPEG);
        assertThat(ProfileImageValidator.validate(PNG_BYTES, "image/png"))
                .isEqualTo(ProfileImageType.PNG);
        assertThat(ProfileImageValidator.validate(WEBP_BYTES, "image/webp"))
                .isEqualTo(ProfileImageType.WEBP);
        assertThat(ProfileImageValidator.validate(PNG_BYTES, null)).isEqualTo(ProfileImageType.PNG);
        assertThat(ProfileImageValidator.validate(WEBP_BYTES, "   "))
                .isEqualTo(ProfileImageType.WEBP);

        byte[] exactMaxPng = new byte[ProfileImageValidator.MAX_SIZE_BYTES];
        System.arraycopy(PNG_BYTES, 0, exactMaxPng, 0, PNG_BYTES.length);
        assertThat(ProfileImageValidator.validate(exactMaxPng, "image/png"))
                .isEqualTo(ProfileImageType.PNG);
    }

    @Test
    void rejectsNullEmptyAndOversizedFiles() {
        assertThatThrownBy(() -> ProfileImageValidator.validate(null, "image/png"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));
        assertThatThrownBy(() -> ProfileImageValidator.validate(new byte[0], "image/png"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));

        byte[] oversizedPng = new byte[ProfileImageValidator.MAX_SIZE_BYTES + 1];
        System.arraycopy(PNG_BYTES, 0, oversizedPng, 0, PNG_BYTES.length);
        assertThatThrownBy(() -> ProfileImageValidator.validate(oversizedPng, "image/png"))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.PROFILE_IMAGE_TOO_LARGE);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.PAYLOAD_TOO_LARGE);
                });
    }

    @Test
    void rejectsForgedSignaturesTruncatedHeadersAndMismatchedContentTypes() {
        byte[] forgedHtml = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        byte[] truncatedJpeg = {(byte) 0xFF, (byte) 0xD8};
        byte[] truncatedPng = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A};
        byte[] truncatedWebp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B'};
        byte[] riffAvi = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'A', 'V', 'I', ' '};

        assertThat(ProfileImageType.detect(null)).isEmpty();
        assertThat(ProfileImageType.fromMediaType(null)).isEmpty();
        assertThat(ProfileImageType.fromMediaType("   ")).isEmpty();

        assertInvalid(forgedHtml, "image/jpeg");
        assertInvalid(truncatedJpeg, "image/jpeg");
        assertInvalid(truncatedPng, "image/png");
        assertInvalid(truncatedWebp, "image/webp");
        assertInvalid(riffAvi, "image/webp");
        assertInvalid(PNG_BYTES, "image/jpeg");
        assertInvalid(JPEG_BYTES, "text/html");
    }

    private static void assertInvalid(byte[] bytes, String contentType) {
        assertThatThrownBy(() -> ProfileImageValidator.validate(bytes, contentType))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));
    }
}
