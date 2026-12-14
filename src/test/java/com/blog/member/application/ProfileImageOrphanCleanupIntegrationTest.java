package com.blog.member.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.PasswordHash;
import com.blog.member.domain.ProfileImageKey;
import com.blog.member.domain.ProfileImageType;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.member.infrastructure.ProfileImageStorageProperties;
import com.blog.support.TestImages;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ProfileImageOrphanCleanupIntegrationTest {

    private static final PasswordHash HASH =
            new PasswordHash("$2a$10$exampleBcryptHashStringValue1234567890123456789012");

    private final ProfileImageOrphanCleaner orphanCleaner;
    private final ProfileImageStorage profileImageStorage;
    private final ProfileImageStorageProperties storageProperties;
    private final MemberRepository memberRepository;
    private final List<ProfileImageKey> createdKeys = new ArrayList<>();

    @Autowired
    ProfileImageOrphanCleanupIntegrationTest(
            ProfileImageOrphanCleaner orphanCleaner,
            ProfileImageStorage profileImageStorage,
            ProfileImageStorageProperties storageProperties,
            MemberRepository memberRepository) {
        this.orphanCleaner = orphanCleaner;
        this.profileImageStorage = profileImageStorage;
        this.storageProperties = storageProperties;
        this.memberRepository = memberRepository;
    }

    @BeforeEach
    void setUp() {
        memberRepository.deleteAll();
        createdKeys.clear();
    }

    @AfterEach
    void tearDown() {
        createdKeys.forEach(profileImageStorage::delete);
        createdKeys.clear();
    }

    @Test
    void deletesOnlyExpiredUnreferencedOrphanFilesWhilePreservingActiveAndInFlightUploads()
            throws IOException {
        Path rootDir = Path.of(storageProperties.rootDir()).toAbsolutePath().normalize();
        Instant twoHoursAgo = Instant.now().minus(Duration.ofHours(2));

        Member activeMember =
                memberRepository.saveAndFlush(
                        Member.register(
                                new Email("active.orphan@blog.com"), HASH, new Nickname("활성회원1")));
        ProfileImageKey referencedOldKey = ProfileImageKey.generate(ProfileImageType.PNG);
        activeMember.changeProfileImage(referencedOldKey);
        memberRepository.saveAndFlush(activeMember);
        storeTracked(referencedOldKey, TestImages.validPng());
        Files.setLastModifiedTime(
                rootDir.resolve(referencedOldKey.value()), FileTime.from(twoHoursAgo));

        ProfileImageKey recentUnreferencedKey = ProfileImageKey.generate(ProfileImageType.JPEG);
        storeTracked(recentUnreferencedKey, TestImages.validJpeg());

        ProfileImageKey expiredOrphanKey = ProfileImageKey.generate(ProfileImageType.WEBP);
        storeTracked(expiredOrphanKey, TestImages.validWebp());
        Files.setLastModifiedTime(
                rootDir.resolve(expiredOrphanKey.value()), FileTime.from(twoHoursAgo));

        ProfileImageCleanupResult result = orphanCleaner.cleanOrphans(Duration.ofHours(1), 50);

        assertThat(result.deletedCount()).isGreaterThanOrEqualTo(1);
        assertThat(result.failedCount()).isZero();
        assertThat(profileImageStorage.load(referencedOldKey)).isPresent();
        assertThat(profileImageStorage.load(recentUnreferencedKey)).isPresent();
        assertThat(profileImageStorage.load(expiredOrphanKey)).isEmpty();
    }

    private void storeTracked(ProfileImageKey key, byte[] bytes) {
        createdKeys.add(key);
        profileImageStorage.store(key, bytes);
    }
}
