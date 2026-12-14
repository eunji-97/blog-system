package com.blog.member.infrastructure;

import com.blog.member.application.ProfileImageStorage;
import com.blog.member.application.ProfileImageStorageException;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.ProfileImageKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

@Component
public class LocalProfileImageStorage implements ProfileImageStorage {

    private final Path rootDir;

    public LocalProfileImageStorage(ProfileImageStorageProperties properties) {
        this.rootDir = Path.of(properties.rootDir()).toAbsolutePath().normalize();
    }

    @Override
    public void store(ProfileImageKey key, byte[] bytes) {
        Path target = resolveSafePath(key);
        try {
            Files.createDirectories(rootDir);
            Files.write(target, bytes);
        } catch (IOException exception) {
            throw new ProfileImageStorageException("프로필 이미지를 저장할 수 없습니다.", exception);
        }
    }

    @Override
    public Optional<byte[]> load(ProfileImageKey key) {
        Path target = resolveSafePath(key);
        if (!Files.exists(target)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(target));
        } catch (IOException exception) {
            throw new ProfileImageStorageException("프로필 이미지를 읽을 수 없습니다.", exception);
        }
    }

    @Override
    public void delete(ProfileImageKey key) {
        Path target = resolveSafePath(key);
        try {
            Files.deleteIfExists(target);
        } catch (IOException exception) {
            throw new ProfileImageStorageException("프로필 이미지를 삭제할 수 없습니다.", exception);
        }
    }

    @Override
    public List<ProfileImageKey> listKeysOlderThan(Instant cutoff) {
        if (cutoff == null) {
            throw new IllegalArgumentException("기준 시각은 비어 있을 수 없습니다.");
        }
        if (!Files.exists(rootDir)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(rootDir)) {
            List<ProfileImageKey> candidates = new ArrayList<>();
            for (Path entry : entries.toList()) {
                collectCandidateIfEligible(entry, cutoff, candidates);
            }
            return List.copyOf(candidates);
        } catch (IOException exception) {
            throw new ProfileImageStorageException("프로필 이미지 목록을 조회할 수 없습니다.", exception);
        }
    }

    private void collectCandidateIfEligible(
            Path entry, Instant cutoff, List<ProfileImageKey> candidates) throws IOException {
        if (!Files.isRegularFile(entry)) {
            return;
        }
        Path fileNamePath = entry.getFileName();
        if (fileNamePath == null) {
            return;
        }
        Optional<ProfileImageKey> parsedKey = ProfileImageKey.tryParse(fileNamePath.toString());
        if (parsedKey.isEmpty()) {
            return;
        }
        Instant lastModified = Files.getLastModifiedTime(entry).toInstant();
        if (lastModified.isBefore(cutoff)) {
            candidates.add(parsedKey.get());
        }
    }

    private Path resolveSafePath(ProfileImageKey key) {
        if (key == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
        Path resolved = rootDir.resolve(key.value()).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
        return resolved;
    }
}
