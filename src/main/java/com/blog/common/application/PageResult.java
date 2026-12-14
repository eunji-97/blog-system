package com.blog.common.application;

import java.util.List;
import org.springframework.data.domain.Page;

public record PageResult<T>(
        List<T> items, int page, int size, long totalElements, int totalPages, boolean hasNext) {

    public PageResult {
        items = List.copyOf(items);
    }

    public static <T> PageResult<T> from(Page<?> page, List<T> items) {
        return new PageResult<>(
                items,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext());
    }
}
