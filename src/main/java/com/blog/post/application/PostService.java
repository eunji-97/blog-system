package com.blog.post.application;

import com.blog.member.application.ProfileImageUrlResolver;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.MemberStatus;
import com.blog.member.infrastructure.MemberRepository;
import com.blog.post.domain.Post;
import com.blog.post.domain.PostContent;
import com.blog.post.domain.PostDomainException;
import com.blog.post.domain.PostErrorCode;
import com.blog.post.domain.PostStatus;
import com.blog.post.domain.PostTitle;
import com.blog.post.domain.PostVisibility;
import com.blog.post.infrastructure.PostRepository;
import java.time.Clock;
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
public class PostService {

    public static final String WITHDRAWN_AUTHOR_NICKNAME = "탈퇴한 회원";
    public static final int MAX_PAGE_SIZE = 100;

    private static final Sort LATEST_SORT =
            Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));

    private final PostRepository postRepository;
    private final MemberRepository memberRepository;
    private final Clock clock;

    @Transactional
    public PostResult create(
            Long authorId, String rawTitle, String rawContent, PostVisibility visibility) {
        PostTitle title = new PostTitle(rawTitle);
        PostContent content = new PostContent(rawContent);
        PostVisibility resolvedVisibility = visibility == null ? PostVisibility.PUBLIC : visibility;
        Member author = findActiveMemberOrThrow(authorId);
        Post saved =
                postRepository.save(
                        Post.create(
                                author.getId(),
                                title,
                                content,
                                resolvedVisibility,
                                clock.instant()));
        AuthorSummary authorSummary = AuthorSummary.from(author);
        return PostResult.from(saved, authorSummary.nickname(), authorSummary.profileImageUrl());
    }

    @Transactional(readOnly = true)
    public PostResult findById(Long postId, Long requesterMemberId) {
        Post post = findActivePostOrThrow(postId);
        if (post.isPrivate()
                && (!post.isOwnedBy(requesterMemberId)
                        || !memberRepository.existsByIdAndStatus(
                                requesterMemberId, MemberStatus.ACTIVE))) {
            throw new PostDomainException(PostErrorCode.POST_NOT_FOUND);
        }
        AuthorSummary authorSummary =
                memberRepository
                        .findByIdAndStatus(post.getAuthorId(), MemberStatus.ACTIVE)
                        .map(AuthorSummary::from)
                        .orElse(AuthorSummary.WITHDRAWN);
        return PostResult.from(post, authorSummary.nickname(), authorSummary.profileImageUrl());
    }

    @Transactional(readOnly = true)
    public PostPageResult findPublicPosts(int page, int size) {
        Pageable pageable = createPageable(page, size);
        Page<Post> postPage =
                postRepository.findAllByStatusAndVisibility(
                        PostStatus.ACTIVE, PostVisibility.PUBLIC, pageable);
        return toPublicPageResult(postPage);
    }

    @Transactional(readOnly = true)
    public PostPageResult findMyPosts(
            Long memberId, int page, int size, PostVisibility visibility) {
        Pageable pageable = createPageable(page, size);
        Member author = findActiveMemberOrThrow(memberId);
        Page<Post> postPage =
                visibility == null
                        ? postRepository.findAllByAuthorIdAndStatus(
                                author.getId(), PostStatus.ACTIVE, pageable)
                        : postRepository.findAllByAuthorIdAndStatusAndVisibility(
                                author.getId(), PostStatus.ACTIVE, visibility, pageable);
        AuthorSummary authorSummary = AuthorSummary.from(author);
        List<PostSummaryResult> summaries =
                postPage.getContent().stream()
                        .map(post ->
                                PostSummaryResult.from(
                                        post,
                                        authorSummary.nickname(),
                                        authorSummary.profileImageUrl()))
                        .toList();
        return new PostPageResult(
                summaries,
                postPage.getNumber(),
                postPage.getSize(),
                postPage.getTotalElements(),
                postPage.getTotalPages(),
                postPage.hasNext());
    }

    @Transactional
    public PostResult update(
            Long memberId,
            Long postId,
            String rawTitle,
            String rawContent,
            PostVisibility visibility) {
        PostTitle newTitle = new PostTitle(rawTitle);
        PostContent newContent = new PostContent(rawContent);
        if (visibility == null) {
            throw new PostDomainException(PostErrorCode.INVALID_POST_VISIBILITY);
        }
        Member author = findActiveMemberOrThrow(memberId);
        Post post = findActivePostOrThrow(postId);
        if (!post.isOwnedBy(author.getId())) {
            throw new PostDomainException(PostErrorCode.POST_ACCESS_DENIED);
        }
        post.update(newTitle, newContent, visibility, clock.instant());
        AuthorSummary authorSummary = AuthorSummary.from(author);
        return PostResult.from(post, authorSummary.nickname(), authorSummary.profileImageUrl());
    }

    @Transactional
    public void delete(Long memberId, Long postId) {
        Member author = findActiveMemberOrThrow(memberId);
        Post post = findActivePostOrThrow(postId);
        if (!post.isOwnedBy(author.getId())) {
            throw new PostDomainException(PostErrorCode.POST_ACCESS_DENIED);
        }
        post.delete(clock.instant());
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
            throw new PostDomainException(PostErrorCode.INVALID_PAGE_REQUEST);
        }
        return PageRequest.of(page, size, LATEST_SORT);
    }

    private PostPageResult toPublicPageResult(Page<Post> postPage) {
        List<Post> posts = postPage.getContent();
        if (posts.isEmpty()) {
            return new PostPageResult(
                    List.of(),
                    postPage.getNumber(),
                    postPage.getSize(),
                    postPage.getTotalElements(),
                    postPage.getTotalPages(),
                    postPage.hasNext());
        }
        Set<Long> authorIds = posts.stream().map(Post::getAuthorId).collect(Collectors.toSet());
        Map<Long, AuthorSummary> authorsById =
                memberRepository.findAllById(authorIds).stream()
                        .collect(Collectors.toMap(Member::getId, AuthorSummary::from));
        List<PostSummaryResult> summaries =
                posts.stream()
                        .map(post -> {
                            AuthorSummary summary =
                                    authorsById.getOrDefault(
                                            post.getAuthorId(), AuthorSummary.WITHDRAWN);
                            return PostSummaryResult.from(
                                    post, summary.nickname(), summary.profileImageUrl());
                        })
                        .toList();
        return new PostPageResult(
                summaries,
                postPage.getNumber(),
                postPage.getSize(),
                postPage.getTotalElements(),
                postPage.getTotalPages(),
                postPage.hasNext());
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
