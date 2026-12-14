package com.blog.comment.web;

import com.blog.comment.application.CommentResult;
import com.blog.comment.application.CommentService;
import com.blog.comment.application.CommentThreadResult;
import com.blog.comment.web.request.CommentCreateRequest;
import com.blog.comment.web.request.CommentUpdateRequest;
import com.blog.comment.web.response.CommentResponse;
import com.blog.comment.web.response.CommentThreadResponse;
import com.blog.common.application.PageResult;
import com.blog.common.web.response.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;

    @PostMapping("/posts/{postId}/comments")
    public ResponseEntity<CommentResponse> create(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long postId,
            @Valid @RequestBody CommentCreateRequest request) {
        CommentResult result =
                commentService.create(memberId, postId, request.parentId(), request.content());
        return ResponseEntity.status(HttpStatus.CREATED).body(CommentResponse.from(result));
    }

    @GetMapping("/posts/{postId}/comments")
    public ResponseEntity<PageResponse<CommentThreadResponse>> getComments(
            @PathVariable Long postId,
            @AuthenticationPrincipal Long memberId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResult<CommentThreadResult> result =
                commentService.findByPost(postId, memberId, page, size);
        return ResponseEntity.ok(PageResponse.from(result, CommentThreadResponse::from));
    }

    @PatchMapping("/comments/{commentId}")
    public ResponseEntity<CommentResponse> update(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long commentId,
            @Valid @RequestBody CommentUpdateRequest request) {
        CommentResult result = commentService.update(memberId, commentId, request.content());
        return ResponseEntity.ok(CommentResponse.from(result));
    }

    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal Long memberId, @PathVariable Long commentId) {
        commentService.delete(memberId, commentId);
        return ResponseEntity.noContent().build();
    }
}
