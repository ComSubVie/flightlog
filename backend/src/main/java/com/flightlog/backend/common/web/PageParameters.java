package com.flightlog.backend.common.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

public final class PageParameters {
    private PageParameters() {
    }

    public static Pageable pageable(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("page must be non-negative and size must be between 1 and 100");
        }
        return PageRequest.of(page, size);
    }
}