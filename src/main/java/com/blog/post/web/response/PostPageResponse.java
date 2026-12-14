package com.blog.post.web.response;

import com.blog.post.application.PostPageResult;
import java.util.List;

public record PostPageResponse(
        List<PostSummaryResponse> posts,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext) {

    public PostPageResponse {
        posts = List.copyOf(posts);
    }

    public static PostPageResponse from(PostPageResult result) {
        List<PostSummaryResponse> responses =
                result.posts().stream().map(PostSummaryResponse::from).toList();
        return new PostPageResponse(
                responses,
                result.page(),
                result.size(),
                result.totalElements(),
                result.totalPages(),
                result.hasNext());
    }
}
