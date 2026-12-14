package com.blog.member.application;

import com.blog.member.domain.ProfileImageKey;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ProfileImageStorage {

    void store(ProfileImageKey key, byte[] bytes);

    Optional<byte[]> load(ProfileImageKey key);

    void delete(ProfileImageKey key);

    List<ProfileImageKey> listKeysOlderThan(Instant cutoff);
}
