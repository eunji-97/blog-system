package com.blog.member.application;

import static com.blog.common.config.WebMvcConfig.API_V1_PREFIX;

import com.blog.member.domain.ProfileImageKey;

public final class ProfileImageUrlResolver {

    public static final String PROFILE_IMAGES_PATH = API_V1_PREFIX + "/profile-images";

    private ProfileImageUrlResolver() {}

    public static String toUrl(ProfileImageKey key) {
        if (key == null) {
            return null;
        }
        return PROFILE_IMAGES_PATH + "/" + key.value();
    }
}
