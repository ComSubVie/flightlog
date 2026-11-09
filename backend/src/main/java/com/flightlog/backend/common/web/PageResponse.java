package com.flightlog.backend.common.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

@Schema(requiredProperties = {"content", "page", "size", "totalElements", "totalPages"})
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    public static <T, R> PageResponse<R> from(Page<T> result, java.util.function.Function<T, R> mapper) {
        return new PageResponse<>(result.map(mapper).getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }
}