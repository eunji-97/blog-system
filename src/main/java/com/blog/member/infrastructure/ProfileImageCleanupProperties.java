package com.blog.member.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "storage.profile-image.cleanup")
public record ProfileImageCleanupProperties(
        boolean enabled, Duration gracePeriod, int batchSize, String cron) {

    public static final int MIN_BATCH_SIZE = 1;

    public ProfileImageCleanupProperties {
        if (gracePeriod == null || gracePeriod.isZero() || gracePeriod.isNegative()) {
            throw new IllegalArgumentException("프로필 이미지 정리 유예 기간은 0보다 커야 합니다.");
        }
        if (batchSize < MIN_BATCH_SIZE) {
            throw new IllegalArgumentException("프로필 이미지 정리 배치 크기는 1 이상이어야 합니다.");
        }
        if (cron == null || cron.isBlank()) {
            throw new IllegalArgumentException("프로필 이미지 정리 크론 표현식은 비어 있을 수 없습니다.");
        }
    }
}
