package com.blog.post.infrastructure;

import com.blog.post.domain.Post;
import com.blog.post.domain.PostStatus;
import com.blog.post.domain.PostVisibility;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PostRepository extends JpaRepository<Post, Long> {

    Optional<Post> findByIdAndStatus(Long id, PostStatus status);

    Page<Post> findAllByStatusAndVisibility(
            PostStatus status, PostVisibility visibility, Pageable pageable);

    Page<Post> findAllByAuthorIdAndStatus(Long authorId, PostStatus status, Pageable pageable);

    Page<Post> findAllByAuthorIdAndStatusAndVisibility(
            Long authorId, PostStatus status, PostVisibility visibility, Pageable pageable);
}
