package com.blog.member.domain;

import java.awt.color.CMMException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

public final class ProfileImageValidator {

    public static final int MAX_SIZE_BYTES = 5 * 1024 * 1024;
    public static final int MIN_DIMENSION = 1;
    public static final int MAX_DIMENSION = 4_096;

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
        validateDimensionsAndDecode(bytes, detectedType);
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

    private static void validateDimensionsAndDecode(byte[] bytes, ProfileImageType detectedType) {
        Iterator<ImageReader> readers =
                ImageIO.getImageReadersByMIMEType(detectedType.getMediaType());
        if (!readers.hasNext()) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
        ImageReader reader = readers.next();
        try (ImageInputStream inputStream =
                ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (inputStream == null) {
                throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
            }
            reader.setInput(inputStream, true, true);
            validateDimensions(reader.getWidth(0), reader.getHeight(0));
            BufferedImage decoded = reader.read(0);
            if (decoded == null) {
                throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
            }
        } catch (IOException
                | IllegalArgumentException
                | IndexOutOfBoundsException
                | CMMException exception) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE, exception);
        } finally {
            reader.dispose();
        }
    }

    private static void validateDimensions(int width, int height) {
        if (width < MIN_DIMENSION
                || width > MAX_DIMENSION
                || height < MIN_DIMENSION
                || height > MAX_DIMENSION) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
    }
}
