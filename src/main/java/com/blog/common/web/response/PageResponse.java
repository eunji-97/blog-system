package com.blog.common.web.response;

import com.blog.common.application.PageResult;
import java.util.List;
import java.util.function.Function;

public record PageResponse<T>(
        List<T> items, int page, int size, long totalElements, int totalPages, boolean hasNext) {

    public PageResponse {
        items = List.copyOf(items);
    }

    public static <S, T> PageResponse<T> from(PageResult<S> result, Function<S, T> mapper) {
        List<T> mapped = result.items().stream().map(mapper).toList();
        return new PageResponse<>(
                mapped,
                result.page(),
                result.size(),
                result.totalElements(),
                result.totalPages(),
                result.hasNext());
    }
}
