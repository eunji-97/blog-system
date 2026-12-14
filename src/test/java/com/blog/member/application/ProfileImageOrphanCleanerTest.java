package com.blog.member.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.blog.member.domain.ProfileImageKey;
import com.blog.member.domain.ProfileImageType;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.infrastructure.ProfileImageCleanupProperties;
import com.blog.member.infrastructure.ProfileImageOrphanCleanupScheduler;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProfileImageOrphanCleanerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T12:00:00Z");

    @Mock private ProfileImageStorage profileImageStorage;
    @Mock private MemberRepository memberRepository;

    private ProfileImageOrphanCleaner cleaner;

    @BeforeEach
    void setUp() {
        cleaner =
                new ProfileImageOrphanCleaner(
                        profileImageStorage,
                        memberRepository,
                        Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void returnsZeroResultWithoutQueryingDatabaseWhenNoCandidatesExist() {
        Duration gracePeriod = Duration.ofHours(1);
        given(profileImageStorage.listKeysOlderThan(FIXED_NOW.minus(gracePeriod)))
                .willReturn(List.of());

        ProfileImageCleanupResult result = cleaner.cleanOrphans(gracePeriod, 100);

        assertThat(result).isEqualTo(new ProfileImageCleanupResult(0, 0, 0));
        verify(memberRepository, never()).findReferencedProfileImageKeys(any());
        verify(profileImageStorage, never()).delete(any());
    }

    @Test
    void deletesOnlyUnreferencedKeysInBatchesAndContinuesAfterIndividualDeleteFailure() {
        Duration gracePeriod = Duration.ofMinutes(30);
        ProfileImageKey referencedKey = ProfileImageKey.generate(ProfileImageType.PNG);
        ProfileImageKey failingOrphanKey = ProfileImageKey.generate(ProfileImageType.JPEG);
        ProfileImageKey deletableOrphanKey = ProfileImageKey.generate(ProfileImageType.WEBP);

        given(profileImageStorage.listKeysOlderThan(FIXED_NOW.minus(gracePeriod)))
                .willReturn(List.of(referencedKey, failingOrphanKey, deletableOrphanKey));
        given(
                        memberRepository.findReferencedProfileImageKeys(
                                List.of(referencedKey, failingOrphanKey)))
                .willReturn(Set.of(referencedKey));
        given(memberRepository.findReferencedProfileImageKeys(List.of(deletableOrphanKey)))
                .willReturn(Set.of());
        willThrow(new ProfileImageStorageException("disk error", new RuntimeException("io")))
                .given(profileImageStorage)
                .delete(failingOrphanKey);

        ProfileImageCleanupResult result = cleaner.cleanOrphans(gracePeriod, 2);

        assertThat(result).isEqualTo(new ProfileImageCleanupResult(3, 1, 1));
        verify(memberRepository, times(2)).findReferencedProfileImageKeys(any());
        verify(profileImageStorage, never()).delete(referencedKey);
        verify(profileImageStorage).delete(failingOrphanKey);
        verify(profileImageStorage).delete(deletableOrphanKey);
    }

    @Test
    void doesNotQueryEmptyChunkWhenCandidateCountIsExactMultipleOfBatchSize() {
        Duration gracePeriod = Duration.ofHours(1);
        ProfileImageKey key1 = ProfileImageKey.generate(ProfileImageType.PNG);
        ProfileImageKey key2 = ProfileImageKey.generate(ProfileImageType.JPEG);
        given(profileImageStorage.listKeysOlderThan(FIXED_NOW.minus(gracePeriod)))
                .willReturn(List.of(key1, key2));
        given(memberRepository.findReferencedProfileImageKeys(List.of(key1, key2)))
                .willReturn(Set.of(key1, key2));

        ProfileImageCleanupResult result = cleaner.cleanOrphans(gracePeriod, 2);

        assertThat(result).isEqualTo(new ProfileImageCleanupResult(2, 0, 0));
        verify(memberRepository, times(1)).findReferencedProfileImageKeys(any());
    }

    @Test
    void rejectsInvalidArgumentsAndValidatesCleanupPropertiesAndSchedulerDelegation() {
        assertThatThrownBy(() -> cleaner.cleanOrphans(null, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cleaner.cleanOrphans(Duration.ZERO, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cleaner.cleanOrphans(Duration.ofSeconds(-1), 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cleaner.cleanOrphans(Duration.ofMinutes(10), 0))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new ProfileImageCleanupProperties(true, null, 100, "0 0 * * * *"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        new ProfileImageCleanupProperties(true, Duration.ZERO, 100, "0 0 * * * *"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        new ProfileImageCleanupProperties(
                                true, Duration.ofSeconds(-5), 100, "0 0 * * * *"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        new ProfileImageCleanupProperties(
                                true, Duration.ofHours(1), 0, "0 0 * * * *"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        new ProfileImageCleanupProperties(true, Duration.ofHours(1), 100, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        new ProfileImageCleanupProperties(true, Duration.ofHours(1), 100, "   "))
                .isInstanceOf(IllegalArgumentException.class);

        ProfileImageCleanupProperties validProperties =
                new ProfileImageCleanupProperties(true, Duration.ofHours(1), 1, "0 0 * * * *");
        given(profileImageStorage.listKeysOlderThan(FIXED_NOW.minus(Duration.ofHours(1))))
                .willReturn(List.of());
        ProfileImageOrphanCleanupScheduler scheduler =
                new ProfileImageOrphanCleanupScheduler(cleaner, validProperties);

        scheduler.runCleanup();

        verify(profileImageStorage).listKeysOlderThan(FIXED_NOW.minus(Duration.ofHours(1)));
    }
}
