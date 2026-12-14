package com.blog.post.application;

import java.util.List;

public record PostPageResult(
        List<PostSummaryResult> posts,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext) {

    public PostPageResult {
        posts = List.copyOf(posts);
    }
}
