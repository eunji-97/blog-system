package com.blog.member.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ProfileImageType {
    JPEG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    WEBP("webp", "image/webp");

    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };
    private static final byte[] RIFF_SIGNATURE = {'R', 'I', 'F', 'F'};
    private static final byte[] WEBP_SIGNATURE = {'W', 'E', 'B', 'P'};
    private static final int WEBP_MIN_BYTES = 12;
    private static final int WEBP_MARKER_OFFSET = 8;

    private final String extension;
    private final String mediaType;

    public static Optional<ProfileImageType> detect(byte[] bytes) {
        if (bytes == null) {
            return Optional.empty();
        }
        if (hasPrefix(bytes, JPEG_SIGNATURE)) {
            return Optional.of(JPEG);
        }
        if (hasPrefix(bytes, PNG_SIGNATURE)) {
            return Optional.of(PNG);
        }
        if (isWebp(bytes)) {
            return Optional.of(WEBP);
        }
        return Optional.empty();
    }

    public static Optional<ProfileImageType> fromMediaType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return Optional.empty();
        }
        String normalized = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "image/jpeg" -> Optional.of(JPEG);
            case "image/png" -> Optional.of(PNG);
            case "image/webp" -> Optional.of(WEBP);
            default -> Optional.empty();
        };
    }

    public static ProfileImageType fromExtension(String extension) {
        return switch (extension) {
            case "jpg" -> JPEG;
            case "png" -> PNG;
            case "webp" -> WEBP;
            default -> throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        };
    }

    private static boolean hasPrefix(byte[] bytes, byte[] signature) {
        return bytes.length >= signature.length
                && Arrays.equals(bytes, 0, signature.length, signature, 0, signature.length);
    }

    private static boolean isWebp(byte[] bytes) {
        return bytes.length >= WEBP_MIN_BYTES
                && Arrays.equals(
                        bytes, 0, RIFF_SIGNATURE.length, RIFF_SIGNATURE, 0, RIFF_SIGNATURE.length)
                && Arrays.equals(
                        bytes,
                        WEBP_MARKER_OFFSET,
                        WEBP_MARKER_OFFSET + WEBP_SIGNATURE.length,
                        WEBP_SIGNATURE,
                        0,
                        WEBP_SIGNATURE.length);
    }
}
