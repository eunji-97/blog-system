package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import com.blog.support.TestImages;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ProfileImageValidatorTest {

    private static final byte[] JPEG_BYTES = TestImages.validJpeg();
    private static final byte[] PNG_BYTES = TestImages.validPng();
    private static final byte[] WEBP_BYTES = TestImages.validWebp();

    @Test
    void acceptsValidJpegPngAndWebpIncludingDimensionAndSizeBoundaries() {
        assertThat(ProfileImageValidator.validate(JPEG_BYTES, "IMAGE/JPEG; charset=binary"))
                .isEqualTo(ProfileImageType.JPEG);
        assertThat(ProfileImageValidator.validate(PNG_BYTES, "image/png"))
                .isEqualTo(ProfileImageType.PNG);
        assertThat(ProfileImageValidator.validate(WEBP_BYTES, "image/webp"))
                .isEqualTo(ProfileImageType.WEBP);
        assertThat(ProfileImageValidator.validate(PNG_BYTES, null)).isEqualTo(ProfileImageType.PNG);
        assertThat(ProfileImageValidator.validate(WEBP_BYTES, "   "))
                .isEqualTo(ProfileImageType.WEBP);

        byte[] maxWidthPng = TestImages.validPng(ProfileImageValidator.MAX_DIMENSION, 1);
        assertThat(ProfileImageValidator.validate(maxWidthPng, "image/png"))
                .isEqualTo(ProfileImageType.PNG);

        byte[] maxHeightPng = TestImages.validPng(1, ProfileImageValidator.MAX_DIMENSION);
        assertThat(ProfileImageValidator.validate(maxHeightPng, "image/png"))
                .isEqualTo(ProfileImageType.PNG);

        byte[] exactMaxPng =
                TestImages.pngWithExactByteLength(ProfileImageValidator.MAX_SIZE_BYTES);
        assertThat(ProfileImageValidator.validate(exactMaxPng, "image/png"))
                .isEqualTo(ProfileImageType.PNG);
    }

    @Test
    void rejectsNullEmptyAndOversizedFiles() {
        assertInvalid(null, "image/png");
        assertInvalid(new byte[0], "image/png");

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
    void rejectsForgedSignaturesUndecodableBodiesAndExcessiveDimensions() {
        byte[] exactMinJpegHeader = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
        byte[] exactMinPngHeader = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        byte[] exactMinWebpHeader = {
            'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'
        };

        assertThat(ProfileImageType.detect(exactMinJpegHeader)).contains(ProfileImageType.JPEG);
        assertThat(ProfileImageType.detect(exactMinPngHeader)).contains(ProfileImageType.PNG);
        assertThat(ProfileImageType.detect(exactMinWebpHeader)).contains(ProfileImageType.WEBP);

        byte[] forgedHtml = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        byte[] truncatedJpeg = {(byte) 0xFF, (byte) 0xD8};
        byte[] truncatedPng = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A};
        byte[] truncatedWebp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B'};
        byte[] riffAvi = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'A', 'V', 'I', ' '};

        assertThat(ProfileImageType.detect(null)).isEmpty();
        assertThat(ProfileImageType.detect(forgedHtml)).isEmpty();
        assertThat(ProfileImageType.detect(truncatedWebp)).isEmpty();
        assertThat(ProfileImageType.detect(riffAvi)).isEmpty();
        assertThat(ProfileImageType.fromMediaType(null)).isEmpty();
        assertThat(ProfileImageType.fromMediaType("   ")).isEmpty();

        assertInvalid(forgedHtml, "image/jpeg");
        assertInvalid(truncatedJpeg, "image/jpeg");
        assertInvalid(truncatedPng, "image/png");
        assertInvalid(truncatedWebp, "image/webp");
        assertInvalid(riffAvi, "image/webp");
        assertInvalid(PNG_BYTES, "image/jpeg");
        assertInvalid(JPEG_BYTES, "text/html");

        // Valid magic bytes but undecodable / corrupted payloads
        assertInvalid(exactMinJpegHeader, "image/jpeg");
        assertInvalid(exactMinPngHeader, "image/png");
        assertInvalid(exactMinWebpHeader, "image/webp");

        // Real decodable images exceeding MAX_DIMENSION prove dimension check runs explicitly
        assertInvalid(TestImages.validPng(ProfileImageValidator.MAX_DIMENSION + 1, 1), "image/png");
        assertInvalid(TestImages.validPng(1, ProfileImageValidator.MAX_DIMENSION + 1), "image/png");

        // Excessive header dimensions (pixel bomb) rejected before full decode (no OOM)
        assertInvalid(TestImages.pngWithPatchedDimensions(50_000, 50_000), "image/png");
        assertInvalid(TestImages.pngWithPatchedDimensions(0, 10), "image/png");
    }

    private static void assertInvalid(byte[] bytes, String contentType) {
        assertThatThrownBy(() -> ProfileImageValidator.validate(bytes, contentType))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));
    }
}
