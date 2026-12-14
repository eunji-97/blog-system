package com.blog.member.application;

import com.blog.member.domain.ProfileImageType;

public record ProfileImageContent(byte[] bytes, ProfileImageType imageType) {

    public ProfileImageContent {
        bytes = bytes.clone();
    }

    @Override
    public byte[] bytes() {
        return bytes.clone();
    }
}
