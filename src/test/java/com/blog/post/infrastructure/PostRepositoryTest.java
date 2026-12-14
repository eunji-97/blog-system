package com.blog.post.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.blog.post.domain.Post;
import com.blog.post.domain.PostContent;
import com.blog.post.domain.PostStatus;
import com.blog.post.domain.PostTitle;
import com.blog.post.domain.PostVisibility;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@DataJpaTest
class PostRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-11T05:00:00Z");
    private static final Sort LATEST_SORT =
            Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));

    private final PostRepository postRepository;
    private final EntityManager entityManager;

    @Autowired
    PostRepositoryTest(PostRepository postRepository, EntityManager entityManager) {
        this.postRepository = postRepository;
        this.entityManager = entityManager;
    }

    @Test
    void savesAndFindsActivePostAndExcludesDeletedPost() {
        Post saved =
                postRepository.saveAndFlush(
                        Post.create(
                                1L,
                                new PostTitle("공개 게시물"),
                                new PostContent("본문 내용"),
                                PostVisibility.PUBLIC,
                                BASE_TIME));
        Long postId = saved.getId();
        entityManager.clear();

        Post found = postRepository.findByIdAndStatus(postId, PostStatus.ACTIVE).orElseThrow();
        assertThat(found.getAuthorId()).isEqualTo(1L);
        assertThat(found.getTitle()).isEqualTo(new PostTitle("공개 게시물"));
        assertThat(found.getContent()).isEqualTo(new PostContent("본문 내용"));
        assertThat(found.getVisibility()).isEqualTo(PostVisibility.PUBLIC);
        assertThat(found.getCreatedAt()).isEqualTo(BASE_TIME);
        assertThat(found.getUpdatedAt()).isEqualTo(BASE_TIME);
        assertThat(found.getDeletedAt()).isNull();

        Instant deletedAt = BASE_TIME.plusSeconds(60);
        found.delete(deletedAt);
        entityManager.flush();
        entityManager.clear();

        assertThat(postRepository.findByIdAndStatus(postId, PostStatus.ACTIVE)).isEmpty();
        Post deleted = postRepository.findById(postId).orElseThrow();
        assertThat(deleted.getStatus()).isEqualTo(PostStatus.DELETED);
        assertThat(deleted.getDeletedAt()).isEqualTo(deletedAt);
    }

    @Test
    void findsOnlyActivePublicPostsOrderedByCreatedAtDescAndIdDesc() {
        Post oldest =
                postRepository.saveAndFlush(
                        Post.create(
                                1L,
                                new PostTitle("가장 오래된 글"),
                                new PostContent("내용1"),
                                PostVisibility.PUBLIC,
                                BASE_TIME));
        Post sameTimeFirst =
                postRepository.saveAndFlush(
                        Post.create(
                                1L,
                                new PostTitle("동시각 첫 글"),
                                new PostContent("내용2"),
                                PostVisibility.PUBLIC,
                                BASE_TIME.plusSeconds(10)));
        Post sameTimeSecond =
                postRepository.saveAndFlush(
                        Post.create(
                                2L,
                                new PostTitle("동시각 둘째 글"),
                                new PostContent("내용3"),
                                PostVisibility.PUBLIC,
                                BASE_TIME.plusSeconds(10)));
        postRepository.saveAndFlush(
                Post.create(
                        1L,
                        new PostTitle("비공개 글"),
                        new PostContent("비공개 내용"),
                        PostVisibility.PRIVATE,
                        BASE_TIME.plusSeconds(20)));
        Post deletedPublic =
                postRepository.saveAndFlush(
                        Post.create(
                                1L,
                                new PostTitle("삭제된 공개 글"),
                                new PostContent("삭제 내용"),
                                PostVisibility.PUBLIC,
                                BASE_TIME.plusSeconds(30)));
        deletedPublic.delete(BASE_TIME.plusSeconds(40));
        entityManager.flush();
        entityManager.clear();

        Pageable firstPageRequest = PageRequest.of(0, 2, LATEST_SORT);
        Page<Post> firstPage =
                postRepository.findAllByStatusAndVisibility(
                        PostStatus.ACTIVE, PostVisibility.PUBLIC, firstPageRequest);

        assertThat(firstPage.getTotalElements()).isEqualTo(3L);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.hasNext()).isTrue();
        assertThat(firstPage.getContent())
                .extracting(Post::getId)
                .containsExactly(sameTimeSecond.getId(), sameTimeFirst.getId());

        Page<Post> secondPage =
                postRepository.findAllByStatusAndVisibility(
                        PostStatus.ACTIVE,
                        PostVisibility.PUBLIC,
                        PageRequest.of(1, 2, LATEST_SORT));
        assertThat(secondPage.hasNext()).isFalse();
        assertThat(secondPage.getContent()).extracting(Post::getId).containsExactly(oldest.getId());
    }

    @Test
    void findsAuthorActivePostsWithAndWithoutVisibilityFilter() {
        Post authorPublic =
                postRepository.saveAndFlush(
                        Post.create(
                                10L,
                                new PostTitle("내 공개 글"),
                                new PostContent("내용1"),
                                PostVisibility.PUBLIC,
                                BASE_TIME));
        Post authorPrivate =
                postRepository.saveAndFlush(
                        Post.create(
                                10L,
                                new PostTitle("내 비공개 글"),
                                new PostContent("내용2"),
                                PostVisibility.PRIVATE,
                                BASE_TIME.plusSeconds(10)));
        Post authorDeleted =
                postRepository.saveAndFlush(
                        Post.create(
                                10L,
                                new PostTitle("내 삭제 글"),
                                new PostContent("내용3"),
                                PostVisibility.PRIVATE,
                                BASE_TIME.plusSeconds(20)));
        authorDeleted.delete(BASE_TIME.plusSeconds(30));
        postRepository.saveAndFlush(
                Post.create(
                        20L,
                        new PostTitle("타인 공개 글"),
                        new PostContent("내용4"),
                        PostVisibility.PUBLIC,
                        BASE_TIME.plusSeconds(40)));
        entityManager.flush();
        entityManager.clear();

        Pageable pageable = PageRequest.of(0, 10, LATEST_SORT);
        Page<Post> allMine =
                postRepository.findAllByAuthorIdAndStatus(10L, PostStatus.ACTIVE, pageable);
        Page<Post> myPrivateOnly =
                postRepository.findAllByAuthorIdAndStatusAndVisibility(
                        10L, PostStatus.ACTIVE, PostVisibility.PRIVATE, pageable);

        assertThat(allMine.getTotalElements()).isEqualTo(2L);
        assertThat(allMine.getContent())
                .extracting(Post::getId)
                .containsExactly(authorPrivate.getId(), authorPublic.getId());
        assertThat(myPrivateOnly.getTotalElements()).isEqualTo(1L);
        assertThat(myPrivateOnly.getContent())
                .extracting(Post::getId)
                .containsExactly(authorPrivate.getId());
    }
}
