package com.platform.inventory.common.web;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Stable, minimal pagination envelope.
 * Returning Spring's internal PageImpl directly leaks implementation details and warns in Spring Data 3.3+.
 */
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
    public static <T> PageResponse<T> from(Page<T> springPage) {
        return new PageResponse<>(
                springPage.getContent(),
                springPage.getNumber(),
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages(),
                springPage.hasNext()
        );
    }
}
