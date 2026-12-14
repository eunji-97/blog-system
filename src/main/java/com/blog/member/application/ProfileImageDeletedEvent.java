package com.blog.member.application;

import com.blog.member.domain.ProfileImageKey;

public record ProfileImageDeletedEvent(ProfileImageKey imageKey) {

    public ProfileImageDeletedEvent {
        if (imageKey == null) {
            throw new IllegalArgumentException("프로필 이미지 키는 비어 있을 수 없습니다.");
        }
    }
}
