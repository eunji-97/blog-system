package com.blog.comment.application;

import com.blog.comment.infrastructure.CommentRepository;
import com.blog.post.application.PostDeletedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CommentPostEventListener {

    private final CommentRepository commentRepository;

    @EventListener
    public void onPostDeleted(PostDeletedEvent event) {
        commentRepository.softDeleteActiveByPostId(event.postId(), event.deletedAt());
    }
}
