package com.blog.member.infrastructure;

import com.blog.member.application.ProfileImageOrphanCleaner;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        prefix = "storage.profile-image.cleanup",
        name = "enabled",
        havingValue = "true")
public class ProfileImageOrphanCleanupScheduler {

    private final ProfileImageOrphanCleaner orphanCleaner;
    private final ProfileImageCleanupProperties properties;

    @Scheduled(cron = "${storage.profile-image.cleanup.cron:0 0 * * * *}")
    public void runCleanup() {
        orphanCleaner.cleanOrphans(properties.gracePeriod(), properties.batchSize());
    }
}
