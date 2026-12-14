package com.blog.member.application;

import com.blog.member.domain.ProfileImageKey;
import com.blog.member.infrastructure.MemberRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileImageOrphanCleaner {

    public static final int MIN_BATCH_SIZE = 1;

    private final ProfileImageStorage profileImageStorage;
    private final MemberRepository memberRepository;
    private final Clock clock;

    public ProfileImageCleanupResult cleanOrphans(Duration gracePeriod, int batchSize) {
        validateArguments(gracePeriod, batchSize);
        Instant cutoff = clock.instant().minus(gracePeriod);
        List<ProfileImageKey> candidates = profileImageStorage.listKeysOlderThan(cutoff);
        if (candidates.isEmpty()) {
            return new ProfileImageCleanupResult(0, 0, 0);
        }

        int deletedCount = 0;
        int failedCount = 0;
        for (int start = 0; start < candidates.size(); start += batchSize) {
            int end = Math.min(start + batchSize, candidates.size());
            List<ProfileImageKey> chunk = candidates.subList(start, end);
            Set<ProfileImageKey> referenced =
                    memberRepository.findReferencedProfileImageKeys(chunk);
            for (ProfileImageKey key : chunk) {
                if (referenced.contains(key)) {
                    continue;
                }
                if (deleteSafely(key)) {
                    deletedCount++;
                } else {
                    failedCount++;
                }
            }
        }

        log.info(
                "Profile image orphan cleanup finished: scanned={}, deleted={}, failed={}",
                candidates.size(),
                deletedCount,
                failedCount);
        return new ProfileImageCleanupResult(candidates.size(), deletedCount, failedCount);
    }

    private void validateArguments(Duration gracePeriod, int batchSize) {
        if (gracePeriod == null || gracePeriod.isZero() || gracePeriod.isNegative()) {
            throw new IllegalArgumentException("유예 기간은 0보다 커야 합니다.");
        }
        if (batchSize < MIN_BATCH_SIZE) {
            throw new IllegalArgumentException("배치 크기는 1 이상이어야 합니다.");
        }
    }

    private boolean deleteSafely(ProfileImageKey key) {
        try {
            profileImageStorage.delete(key);
            return true;
        } catch (ProfileImageStorageException exception) {
            log.warn("Failed to delete orphan profile image for key={}", key.value(), exception);
            return false;
        }
    }
}
