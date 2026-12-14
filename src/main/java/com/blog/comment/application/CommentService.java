package com.blog.comment.application;

import com.blog.comment.domain.Comment;
import com.blog.comment.domain.CommentContent;
import com.blog.comment.domain.CommentDomainException;
import com.blog.comment.domain.CommentErrorCode;
import com.blog.comment.domain.CommentStatus;
import com.blog.comment.infrastructure.CommentRepository;
import com.blog.common.application.PageResult;
import com.blog.member.application.ProfileImageUrlResolver;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.MemberStatus;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.post.domain.Post;
import com.blog.post.domain.PostDomainException;
import com.blog.post.domain.PostErrorCode;
import com.blog.post.domain.PostStatus;
import com.blog.post.infrastructure.PostRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CommentService {

    public static final String WITHDRAWN_AUTHOR_NICKNAME = "탈퇴한 회원";
    public static final int MAX_PAGE_SIZE = 100;

    private static final Sort OLDEST_SORT =
            Sort.by(Sort.Direction.ASC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));

    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final MemberRepository memberRepository;
    private final Clock clock;

    @Transactional
    public CommentResult create(Long authorId, Long postId, Long parentId, String rawContent) {
        CommentContent content = new CommentContent(rawContent);
        Member author = findActiveMemberOrThrow(authorId);
        Post post = findActivePostOrThrow(postId);
        if (post.isPrivate() && !post.isOwnedBy(author.getId())) {
            throw new PostDomainException(PostErrorCode.POST_NOT_FOUND);
        }

        Comment commentToSave =
                parentId == null
                        ? Comment.create(post.getId(), author.getId(), content, clock.instant())
                        : Comment.createReply(
                                post.getId(),
                                author.getId(),
                                findActiveCommentOrThrow(parentId),
                                content,
                                clock.instant());
        Comment saved = commentRepository.save(commentToSave);
        AuthorSummary authorSummary = AuthorSummary.from(author);
        return CommentResult.from(saved, authorSummary.nickname(), authorSummary.profileImageUrl());
    }

    @Transactional(readOnly = true)
    public PageResult<CommentThreadResult> findByPost(
            Long postId, Long requesterMemberId, int page, int size) {
        Pageable pageable = createPageable(page, size);
        Post post = findActivePostOrThrow(postId);
        if (post.isPrivate()
                && (!post.isOwnedBy(requesterMemberId)
                        || !memberRepository.existsByIdAndStatus(
                                requesterMemberId, MemberStatus.ACTIVE))) {
            throw new PostDomainException(PostErrorCode.POST_NOT_FOUND);
        }

        Page<Comment> parentPage =
                commentRepository.findAllByPostIdAndParentIdIsNullAndStatus(
                        post.getId(), CommentStatus.ACTIVE, pageable);
        List<Comment> parents = parentPage.getContent();
        if (parents.isEmpty()) {
            return PageResult.from(parentPage, List.of());
        }

        List<Long> parentIds = parents.stream().map(Comment::getId).toList();
        List<Comment> replies =
                commentRepository.findAllByParentIdInAndStatusOrderByCreatedAtAscIdAsc(
                        parentIds, CommentStatus.ACTIVE);
        return PageResult.from(parentPage, toThreadResults(parents, replies));
    }

    @Transactional
    public CommentResult update(Long memberId, Long commentId, String rawContent) {
        CommentContent newContent = new CommentContent(rawContent);
        Member author = findActiveMemberOrThrow(memberId);
        Comment comment = findActiveCommentOrThrow(commentId);
        if (!comment.isOwnedBy(author.getId())) {
            throw new CommentDomainException(CommentErrorCode.COMMENT_ACCESS_DENIED);
        }
        comment.update(newContent, clock.instant());
        AuthorSummary authorSummary = AuthorSummary.from(author);
        return CommentResult.from(
                comment, authorSummary.nickname(), authorSummary.profileImageUrl());
    }

    @Transactional
    public void delete(Long memberId, Long commentId) {
        Member author = findActiveMemberOrThrow(memberId);
        Comment comment = findActiveCommentOrThrow(commentId);
        if (!comment.isOwnedBy(author.getId())) {
            throw new CommentDomainException(CommentErrorCode.COMMENT_ACCESS_DENIED);
        }
        Instant deletedAt = clock.instant();
        comment.delete(deletedAt);
        if (comment.isParent()) {
            commentRepository.softDeleteActiveRepliesByParentId(comment.getId(), deletedAt);
        }
    }

    private List<CommentThreadResult> toThreadResults(
            List<Comment> parents, List<Comment> replies) {
        Map<Long, List<Comment>> repliesByParentId =
                replies.stream()
                        .collect(
                                Collectors.groupingBy(
                                        Comment::getParentId,
                                        LinkedHashMap::new,
                                        Collectors.toList()));
        Set<Long> authorIds = new HashSet<>();
        parents.forEach(parent -> authorIds.add(parent.getAuthorId()));
        replies.forEach(reply -> authorIds.add(reply.getAuthorId()));
        Map<Long, AuthorSummary> authorsById =
                memberRepository.findAllById(authorIds).stream()
                        .collect(Collectors.toMap(Member::getId, AuthorSummary::from));

        return parents.stream()
                .map(parent -> {
                    AuthorSummary parentAuthor =
                            authorsById.getOrDefault(parent.getAuthorId(), AuthorSummary.WITHDRAWN);
                    List<CommentResult> replyResults =
                            repliesByParentId.getOrDefault(parent.getId(), List.of()).stream()
                                    .map(reply -> {
                                        AuthorSummary replyAuthor =
                                                authorsById.getOrDefault(
                                                        reply.getAuthorId(),
                                                        AuthorSummary.WITHDRAWN);
                                        return CommentResult.from(
                                                reply,
                                                replyAuthor.nickname(),
                                                replyAuthor.profileImageUrl());
                                    })
                                    .toList();
                    return CommentThreadResult.from(
                            parent,
                            parentAuthor.nickname(),
                            parentAuthor.profileImageUrl(),
                            replyResults);
                })
                .toList();
    }

    private Comment findActiveCommentOrThrow(Long commentId) {
        if (commentId == null) {
            throw new CommentDomainException(CommentErrorCode.COMMENT_NOT_FOUND);
        }
        return commentRepository
                .findByIdAndStatus(commentId, CommentStatus.ACTIVE)
                .orElseThrow(() -> new CommentDomainException(CommentErrorCode.COMMENT_NOT_FOUND));
    }

    private Post findActivePostOrThrow(Long postId) {
        if (postId == null) {
            throw new PostDomainException(PostErrorCode.POST_NOT_FOUND);
        }
        return postRepository
                .findByIdAndStatus(postId, PostStatus.ACTIVE)
                .orElseThrow(() -> new PostDomainException(PostErrorCode.POST_NOT_FOUND));
    }

    private Member findActiveMemberOrThrow(Long memberId) {
        if (memberId == null) {
            throw new MemberDomainException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        return memberRepository
                .findByIdAndStatus(memberId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new MemberDomainException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    private Pageable createPageable(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new CommentDomainException(CommentErrorCode.INVALID_PAGE_REQUEST);
        }
        return PageRequest.of(page, size, OLDEST_SORT);
    }

    private record AuthorSummary(String nickname, String profileImageUrl) {

        private static final AuthorSummary WITHDRAWN =
                new AuthorSummary(WITHDRAWN_AUTHOR_NICKNAME, null);

        private static AuthorSummary from(Member member) {
            if (member.isWithdrawn()) {
                return WITHDRAWN;
            }
            return new AuthorSummary(
                    member.getNickname().value(),
                    ProfileImageUrlResolver.toUrl(member.getProfileImageKey()));
        }
    }
}
