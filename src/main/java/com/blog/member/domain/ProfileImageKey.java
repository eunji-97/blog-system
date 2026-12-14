package com.blog.member.domain;

import jakarta.persistence.Embeddable;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Embeddable
public record ProfileImageKey(String value) {

    public static final int MAX_LENGTH = 64;

    private static final Pattern KEY_PATTERN =
            Pattern.compile(
                    "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)$");

    public ProfileImageKey {
        if (value == null || !KEY_PATTERN.matcher(value).matches()) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
    }

    public static ProfileImageKey generate(ProfileImageType type) {
        if (type == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
        return new ProfileImageKey(UUID.randomUUID() + "." + type.getExtension());
    }

    public static Optional<ProfileImageKey> tryParse(String raw) {
        if (raw == null || !KEY_PATTERN.matcher(raw).matches()) {
            return Optional.empty();
        }
        return Optional.of(new ProfileImageKey(raw));
    }

    public ProfileImageType imageType() {
        int dotIndex = value.lastIndexOf('.');
        return ProfileImageType.fromExtension(value.substring(dotIndex + 1));
    }
}
