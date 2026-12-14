package com.blog.comment.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import com.blog.comment.infrastructure.CommentRepository;
import com.blog.post.application.PostDeletedEvent;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CommentPostEventListenerTest {

    @Mock private CommentRepository commentRepository;

    @Test
    void softDeletesAllActiveCommentsWhenPostDeletedEventArrives() {
        CommentPostEventListener listener = new CommentPostEventListener(commentRepository);
        Instant deletedAt = Instant.parse("2026-12-14T08:00:00Z");

        listener.onPostDeleted(new PostDeletedEvent(100L, deletedAt));

        verify(commentRepository).softDeleteActiveByPostId(100L, deletedAt);
    }

    @Test
    void rejectsNullArgumentsInPostDeletedEvent() {
        Instant deletedAt = Instant.parse("2026-12-14T08:00:00Z");

        assertThatThrownBy(() -> new PostDeletedEvent(null, deletedAt))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PostDeletedEvent(100L, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
