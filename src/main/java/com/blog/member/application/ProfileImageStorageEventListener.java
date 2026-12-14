package com.blog.member.application;

import com.blog.member.domain.ProfileImageKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProfileImageStorageEventListener {

    private final ProfileImageStorage profileImageStorage;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onProfileImageDeleted(ProfileImageDeletedEvent event) {
        deleteQuietly(event.imageKey());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    public void onProfileImageRollback(ProfileImageStoredEvent event) {
        deleteQuietly(event.imageKey());
    }

    private void deleteQuietly(ProfileImageKey key) {
        try {
            profileImageStorage.delete(key);
        } catch (ProfileImageStorageException exception) {
            log.warn("Failed to delete profile image for key={}", key.value(), exception);
        }
    }
}
