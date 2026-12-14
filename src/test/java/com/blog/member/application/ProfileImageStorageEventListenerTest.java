package com.blog.member.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import com.blog.member.domain.ProfileImageKey;
import com.blog.member.domain.ProfileImageType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProfileImageStorageEventListenerTest {

    @Mock private ProfileImageStorage profileImageStorage;

    @Test
    void deletesStoredImageOnDeletedEventAndRollbackEventAndSwallowsErrors() {
        ProfileImageStorageEventListener listener =
                new ProfileImageStorageEventListener(profileImageStorage);
        ProfileImageKey deletedKey = ProfileImageKey.generate(ProfileImageType.PNG);
        ProfileImageKey rollbackKey = ProfileImageKey.generate(ProfileImageType.JPEG);

        listener.onProfileImageDeleted(new ProfileImageDeletedEvent(deletedKey));
        verify(profileImageStorage).delete(deletedKey);

        doThrow(new ProfileImageStorageException("disk error", new RuntimeException("io")))
                .when(profileImageStorage)
                .delete(rollbackKey);
        listener.onProfileImageRollback(new ProfileImageStoredEvent(rollbackKey));
        verify(profileImageStorage).delete(rollbackKey);
    }

    @Test
    void rejectsNullKeyInProfileImageEvents() {
        assertThatThrownBy(() -> new ProfileImageDeletedEvent(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProfileImageStoredEvent(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
