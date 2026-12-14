package com.blog.member.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "storage.profile-image")
public record ProfileImageStorageProperties(String rootDir) {

    public ProfileImageStorageProperties {
        if (rootDir == null || rootDir.isBlank()) {
            throw new IllegalArgumentException("프로필 이미지 저장 디렉터리는 비어 있을 수 없습니다.");
        }
    }
}
