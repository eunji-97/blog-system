package com.blog.member.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.member.application.ProfileImageStorageException;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.ProfileImageKey;
import com.blog.member.domain.ProfileImageType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalProfileImageStorageTest {

    @Test
    void storesLoadsAndDeletesProfileImageInConfiguredDirectory(@TempDir Path tempDir) {
        LocalProfileImageStorage storage =
                new LocalProfileImageStorage(
                        new ProfileImageStorageProperties(tempDir.resolve("nested").toString()));
        ProfileImageKey key = ProfileImageKey.generate(ProfileImageType.PNG);
        byte[] content = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

        storage.store(key, content);

        assertThat(storage.load(key)).isPresent();
        assertThat(storage.load(key).orElseThrow()).isEqualTo(content);

        storage.delete(key);

        assertThat(storage.load(key)).isEmpty();
        storage.delete(key);
    }

    @Test
    void rejectsNullKeyAndBlankRootDirProperty(@TempDir Path tempDir) {
        LocalProfileImageStorage storage =
                new LocalProfileImageStorage(new ProfileImageStorageProperties(tempDir.toString()));

        assertThatThrownBy(() -> storage.load(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception ->
                        assertThat(((MemberDomainException) exception).getErrorCode())
                                .isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));
        assertThatThrownBy(() -> new ProfileImageStorageProperties(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProfileImageStorageProperties("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void wrapsIoFailuresWithoutExposingFilesystemPaths(@TempDir Path tempDir) throws IOException {
        Path blockingFile = tempDir.resolve("not-a-directory");
        Files.writeString(blockingFile, "block");
        LocalProfileImageStorage brokenStorage =
                new LocalProfileImageStorage(
                        new ProfileImageStorageProperties(blockingFile.toString()));
        ProfileImageKey key = ProfileImageKey.generate(ProfileImageType.JPEG);

        assertThatThrownBy(() -> brokenStorage.store(key, new byte[] {1, 2, 3}))
                .isInstanceOf(ProfileImageStorageException.class)
                .hasMessage("프로필 이미지를 저장할 수 없습니다.")
                .message()
                .doesNotContain(tempDir.toString());

        Path keyAsNonEmptyDir = tempDir.resolve(key.value());
        Files.createDirectories(keyAsNonEmptyDir);
        Files.writeString(keyAsNonEmptyDir.resolve("child"), "data");
        LocalProfileImageStorage dirConflictStorage =
                new LocalProfileImageStorage(new ProfileImageStorageProperties(tempDir.toString()));

        assertThatThrownBy(() -> dirConflictStorage.load(key))
                .isInstanceOf(ProfileImageStorageException.class)
                .hasMessage("프로필 이미지를 읽을 수 없습니다.");
        assertThatThrownBy(() -> dirConflictStorage.delete(key))
                .isInstanceOf(ProfileImageStorageException.class)
                .hasMessage("프로필 이미지를 삭제할 수 없습니다.");
        assertThatThrownBy(() -> brokenStorage.listKeysOlderThan(Instant.now()))
                .isInstanceOf(ProfileImageStorageException.class)
                .hasMessage("프로필 이미지 목록을 조회할 수 없습니다.");
    }

    @Test
    void listsOnlyValidProfileImageKeysStrictlyOlderThanCutoff(@TempDir Path tempDir)
            throws IOException {
        Path storageDir = tempDir.resolve("images");
        LocalProfileImageStorage storage =
                new LocalProfileImageStorage(
                        new ProfileImageStorageProperties(storageDir.toString()));
        Instant cutoff = Instant.parse("2026-12-14T10:00:00Z");

        assertThat(storage.listKeysOlderThan(cutoff)).isEmpty();
        assertThatThrownBy(() -> storage.listKeysOlderThan(null))
                .isInstanceOf(IllegalArgumentException.class);

        ProfileImageKey oldKey = ProfileImageKey.generate(ProfileImageType.PNG);
        ProfileImageKey boundaryKey = ProfileImageKey.generate(ProfileImageType.JPEG);
        ProfileImageKey recentKey = ProfileImageKey.generate(ProfileImageType.WEBP);
        storage.store(oldKey, new byte[] {1});
        storage.store(boundaryKey, new byte[] {2});
        storage.store(recentKey, new byte[] {3});

        Files.setLastModifiedTime(
                storageDir.resolve(oldKey.value()), FileTime.from(cutoff.minusSeconds(1)));
        Files.setLastModifiedTime(storageDir.resolve(boundaryKey.value()), FileTime.from(cutoff));
        Files.setLastModifiedTime(
                storageDir.resolve(recentKey.value()), FileTime.from(cutoff.plusSeconds(1)));

        // Non-key system file and subdirectory must be ignored safely
        Path systemFile = storageDir.resolve(".DS_Store");
        Files.writeString(systemFile, "ignore");
        Files.setLastModifiedTime(systemFile, FileTime.from(cutoff.minusSeconds(60)));
        Files.createDirectories(storageDir.resolve("nested-dir"));

        List<ProfileImageKey> candidates = storage.listKeysOlderThan(cutoff);

        assertThat(candidates).containsExactly(oldKey);
    }
}
