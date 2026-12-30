package com.flightlog.backend.search;

import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/search", produces = "application/json")
@ProtectedApi
public class SearchController {
    private static final String OPERATION_DESCRIPTION = "Returns grouped readable pilots, models, airfields, "
            + "flights, and batteries matching the trimmed case-insensitive query, with at most 10 results per group "
            + "and no pagination. Airfields the caller cannot read are excluded, and flight results never reveal "
            + "hidden airfield identity. All authenticated roles can read it, and the read writes no row or audit "
            + "entry.";
    private static final String QUERY_DESCRIPTION = "Required search text. Surrounding whitespace is trimmed and "
            + "matching is a case-insensitive substring match. A missing parameter returns 400; a present blank "
            + "or whitespace-only value returns 400 with message 'q must not be blank' and field error q.";

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping
    @Operation(tags = {"Search"}, operationId = "search", summary = "Search readable records",
            description = OPERATION_DESCRIPTION)
    @SuccessfulResponse
    public SearchResponse search(
            @Parameter(description = QUERY_DESCRIPTION, required = true, schema = @Schema(type = "string"))
            @RequestParam String q) {
        return searchService.search(q);
    }
}
