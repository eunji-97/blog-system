package com.blog.post.web;

import com.blog.common.application.PageResult;
import com.blog.common.web.response.PageResponse;
import com.blog.post.application.PostResult;
import com.blog.post.application.PostService;
import com.blog.post.application.PostSummaryResult;
import com.blog.post.domain.PostVisibility;
import com.blog.post.web.request.CreatePostRequest;
import com.blog.post.web.request.UpdatePostRequest;
import com.blog.post.web.response.PostResponse;
import com.blog.post.web.response.PostSummaryResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/posts")
@RequiredArgsConstructor
public class PostController {

    private final PostService postService;

    @PostMapping
    public ResponseEntity<PostResponse> create(
            @AuthenticationPrincipal Long memberId, @Valid @RequestBody CreatePostRequest request) {
        PostResult result =
                postService.create(
                        memberId, request.title(), request.content(), request.visibility());
        return ResponseEntity.status(HttpStatus.CREATED).body(PostResponse.from(result));
    }

    @GetMapping
    public ResponseEntity<PageResponse<PostSummaryResponse>> getPublicPosts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResult<PostSummaryResult> result = postService.findPublicPosts(page, size);
        return ResponseEntity.ok(PageResponse.from(result, PostSummaryResponse::from));
    }

    @GetMapping("/me")
    public ResponseEntity<PageResponse<PostSummaryResponse>> getMyPosts(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) PostVisibility visibility) {
        PageResult<PostSummaryResult> result =
                postService.findMyPosts(memberId, page, size, visibility);
        return ResponseEntity.ok(PageResponse.from(result, PostSummaryResponse::from));
    }

    @GetMapping("/{postId}")
    public ResponseEntity<PostResponse> getPost(
            @PathVariable Long postId, @AuthenticationPrincipal Long memberId) {
        PostResult result = postService.findById(postId, memberId);
        return ResponseEntity.ok(PostResponse.from(result));
    }

    @PutMapping("/{postId}")
    public ResponseEntity<PostResponse> update(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long postId,
            @Valid @RequestBody UpdatePostRequest request) {
        PostResult result =
                postService.update(
                        memberId, postId, request.title(), request.content(), request.visibility());
        return ResponseEntity.ok(PostResponse.from(result));
    }

    @DeleteMapping("/{postId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal Long memberId, @PathVariable Long postId) {
        postService.delete(memberId, postId);
        return ResponseEntity.noContent().build();
    }
}
