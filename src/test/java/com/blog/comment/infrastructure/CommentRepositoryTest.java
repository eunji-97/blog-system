package com.blog.comment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.blog.comment.domain.Comment;
import com.blog.comment.domain.CommentContent;
import com.blog.comment.domain.CommentStatus;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@DataJpaTest
class CommentRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-14T05:00:00Z");
    private static final Sort OLDEST_SORT =
            Sort.by(Sort.Direction.ASC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));

    private final CommentRepository commentRepository;
    private final EntityManager entityManager;

    @Autowired
    CommentRepositoryTest(CommentRepository commentRepository, EntityManager entityManager) {
        this.commentRepository = commentRepository;
        this.entityManager = entityManager;
    }

    @Test
    void findsActiveParentsPaginatedAndRepliesBatchOrderedByCreatedAtAndId() {
        Comment parent1 =
                commentRepository.saveAndFlush(
                        Comment.create(100L, 10L, new CommentContent("부모 1"), BASE_TIME));
        Comment parent2 =
                commentRepository.saveAndFlush(
                        Comment.create(
                                100L, 11L, new CommentContent("부모 2"), BASE_TIME.plusSeconds(10)));
        Comment deletedParent =
                Comment.create(100L, 12L, new CommentContent("삭제 부모"), BASE_TIME.plusSeconds(20));
        deletedParent.delete(BASE_TIME.plusSeconds(25));
        commentRepository.saveAndFlush(deletedParent);
        commentRepository.saveAndFlush(
                Comment.create(200L, 10L, new CommentContent("다른 게시물 부모"), BASE_TIME));

        Comment reply1b =
                commentRepository.saveAndFlush(
                        Comment.createReply(
                                100L,
                                20L,
                                parent1,
                                new CommentContent("대댓글 1-2"),
                                BASE_TIME.plusSeconds(30)));
        Comment reply1a =
                commentRepository.saveAndFlush(
                        Comment.createReply(
                                100L,
                                21L,
                                parent1,
                                new CommentContent("대댓글 1-1"),
                                BASE_TIME.plusSeconds(15)));
        Comment deletedReply =
                Comment.createReply(
                        100L,
                        22L,
                        parent1,
                        new CommentContent("삭제 대댓글"),
                        BASE_TIME.plusSeconds(18));
        deletedReply.delete(BASE_TIME.plusSeconds(19));
        commentRepository.saveAndFlush(deletedReply);
        Comment reply2a =
                commentRepository.saveAndFlush(
                        Comment.createReply(
                                100L,
                                23L,
                                parent2,
                                new CommentContent("대댓글 2-1"),
                                BASE_TIME.plusSeconds(40)));

        entityManager.clear();

        Page<Comment> page =
                commentRepository.findAllByPostIdAndParentIdIsNullAndStatus(
                        100L, CommentStatus.ACTIVE, PageRequest.of(0, 10, OLDEST_SORT));

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent())
                .extracting(Comment::getId)
                .containsExactly(parent1.getId(), parent2.getId());

        List<Comment> replies =
                commentRepository.findAllByParentIdInAndStatusOrderByCreatedAtAscIdAsc(
                        List.of(parent1.getId(), parent2.getId()), CommentStatus.ACTIVE);
        assertThat(replies)
                .extracting(Comment::getId)
                .containsExactly(reply1a.getId(), reply1b.getId(), reply2a.getId());
    }

    @Test
    void softDeletesActiveRepliesByParentIdWithoutAffectingOtherParentsOrAlreadyDeletedReplies() {
        Comment parent1 =
                commentRepository.saveAndFlush(
                        Comment.create(100L, 10L, new CommentContent("부모 1"), BASE_TIME));
        Comment parent2 =
                commentRepository.saveAndFlush(
                        Comment.create(
                                100L, 11L, new CommentContent("부모 2"), BASE_TIME.plusSeconds(1)));

        Comment activeReply1 =
                commentRepository.saveAndFlush(
                        Comment.createReply(
                                100L,
                                20L,
                                parent1,
                                new CommentContent("대댓글 1"),
                                BASE_TIME.plusSeconds(2)));
        Instant previousDeletedAt = BASE_TIME.plusSeconds(3);
        Comment alreadyDeletedReply =
                Comment.createReply(
                        100L,
                        21L,
                        parent1,
                        new CommentContent("이미 삭제된 대댓글"),
                        BASE_TIME.plusSeconds(2));
        alreadyDeletedReply.delete(previousDeletedAt);
        commentRepository.saveAndFlush(alreadyDeletedReply);
        Comment otherParentReply =
                commentRepository.saveAndFlush(
                        Comment.createReply(
                                100L,
                                22L,
                                parent2,
                                new CommentContent("다른 부모 대댓글"),
                                BASE_TIME.plusSeconds(4)));

        Instant cascadeDeletedAt = BASE_TIME.plusSeconds(100);
        int updatedCount =
                commentRepository.softDeleteActiveRepliesByParentId(
                        parent1.getId(), cascadeDeletedAt);

        assertThat(updatedCount).isEqualTo(1);
        assertThat(commentRepository.findByIdAndStatus(activeReply1.getId(), CommentStatus.ACTIVE))
                .isEmpty();
        Comment reloadedActiveReply =
                commentRepository.findById(activeReply1.getId()).orElseThrow();
        assertThat(reloadedActiveReply.getStatus()).isEqualTo(CommentStatus.DELETED);
        assertThat(reloadedActiveReply.getDeletedAt()).isEqualTo(cascadeDeletedAt);

        Comment reloadedAlreadyDeleted =
                commentRepository.findById(alreadyDeletedReply.getId()).orElseThrow();
        assertThat(reloadedAlreadyDeleted.getDeletedAt()).isEqualTo(previousDeletedAt);

        assertThat(
                        commentRepository.findByIdAndStatus(
                                otherParentReply.getId(), CommentStatus.ACTIVE))
                .isPresent();
    }

    @Test
    void softDeletesAllActiveCommentsByPostIdWithoutAffectingOtherPosts() {
        Comment post1Parent =
                commentRepository.saveAndFlush(
                        Comment.create(100L, 10L, new CommentContent("글1 부모"), BASE_TIME));
        Comment post1Reply =
                commentRepository.saveAndFlush(
                        Comment.createReply(
                                100L,
                                11L,
                                post1Parent,
                                new CommentContent("글1 대댓글"),
                                BASE_TIME.plusSeconds(5)));
        Comment post2Parent =
                commentRepository.saveAndFlush(
                        Comment.create(200L, 10L, new CommentContent("글2 부모"), BASE_TIME));

        Instant deletedAt = BASE_TIME.plusSeconds(50);
        int updatedCount = commentRepository.softDeleteActiveByPostId(100L, deletedAt);

        assertThat(updatedCount).isEqualTo(2);
        assertThat(commentRepository.findByIdAndStatus(post1Parent.getId(), CommentStatus.ACTIVE))
                .isEmpty();
        assertThat(commentRepository.findByIdAndStatus(post1Reply.getId(), CommentStatus.ACTIVE))
                .isEmpty();
        assertThat(commentRepository.findById(post1Reply.getId()).orElseThrow().getDeletedAt())
                .isEqualTo(deletedAt);
        assertThat(commentRepository.findByIdAndStatus(post2Parent.getId(), CommentStatus.ACTIVE))
                .isPresent();
    }
}
