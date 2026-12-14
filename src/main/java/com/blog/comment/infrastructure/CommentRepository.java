package com.blog.comment.infrastructure;

import com.blog.comment.domain.Comment;
import com.blog.comment.domain.CommentStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    Optional<Comment> findByIdAndStatus(Long id, CommentStatus status);

    Page<Comment> findAllByPostIdAndParentIdIsNullAndStatus(
            Long postId, CommentStatus status, Pageable pageable);

    List<Comment> findAllByParentIdInAndStatusOrderByCreatedAtAscIdAsc(
            Collection<Long> parentIds, CommentStatus status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "update Comment c set c.status = com.blog.comment.domain.CommentStatus.DELETED,"
                    + " c.deletedAt = :deletedAt"
                    + " where c.parentId = :parentId"
                    + " and c.status = com.blog.comment.domain.CommentStatus.ACTIVE")
    int softDeleteActiveRepliesByParentId(
            @Param("parentId") Long parentId, @Param("deletedAt") Instant deletedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "update Comment c set c.status = com.blog.comment.domain.CommentStatus.DELETED,"
                    + " c.deletedAt = :deletedAt"
                    + " where c.postId = :postId"
                    + " and c.status = com.blog.comment.domain.CommentStatus.ACTIVE")
    int softDeleteActiveByPostId(
            @Param("postId") Long postId, @Param("deletedAt") Instant deletedAt);
}
