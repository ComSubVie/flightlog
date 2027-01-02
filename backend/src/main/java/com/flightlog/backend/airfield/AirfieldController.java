package com.flightlog.backend.airfield;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import com.flightlog.backend.common.web.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.util.NumberUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/airfields", produces = "application/json")
@ProtectedApi
public class AirfieldController {
    private static final int CREATED_STATUS = 201;
    private static final int DEFAULT_SIZE = 20;
    private static final String SORT_DESCRIPTION = "Optional airfield sort key. Missing, empty, or whitespace-only "
            + "applies the existing default order; surrounding whitespace is trimmed; the value is case-sensitive "
            + "and must be name, latitude, longitude, elevationMeters, visibility, madbId, flightCount, or "
            + "lastFlightDate, and any other value returns 400.";
    private static final String ORDER_DESCRIPTION = "Optional sort direction, asc or desc. Missing, empty, or "
            + "whitespace-only defaults to desc when sort is present; surrounding whitespace is trimmed; the value "
            + "is case-sensitive; an order without sort or any other value returns 400.";
    private static final String SEARCH_DESCRIPTION = "Optional airfield search text. Missing, empty, or "
            + "whitespace-only values apply no filter; otherwise surrounding whitespace is trimmed and a "
            + "case-insensitive substring match is applied to the non-null name and madbId fields.";

    private final AirfieldService airfieldService;

    public AirfieldController(AirfieldService airfieldService) {
        this.airfieldService = airfieldService;
    }

    @PostMapping
    @Operation(summary = "Create an airfield for an administrator or a managed pilot profile",
            tags = {"Airfields"})
    @CreatedResponse(errors = {403})
    public ResponseEntity<AirfieldResponse> create(@Valid @RequestBody AirfieldRequest request) {
        return ResponseEntity.status(CREATED_STATUS).body(airfieldService.create(request));
    }

    @GetMapping
    @Operation(summary = "List airfields", tags = {"Airfields"})
    @SuccessfulResponse
    public PageResponse<AirfieldResponse> list(@ParameterObject AirfieldListQuery query) {
        return airfieldService.list(query.toServiceQuery());
    }

    public static class AirfieldListQuery {
        @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0")
        private String page;
        @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100", defaultValue = "20")
        private String size;
        @Parameter(description = "ADMIN receives all airfields and pilotId has no effect; VIEWER receives public "
                + "airfields and pilotId has no effect. A PILOT receives public airfields plus airfields visible "
                + "through the selected profile when the PILOT currently manages that profile, including "
                + "owner-visible and explicitly shared airfields. When pilotId is omitted, unknown, or unmanaged, "
                + "a PILOT receives public airfields plus airfields visible through all profiles the PILOT "
                + "currently manages, or public airfields only if no profiles are managed. This parameter does "
                + "not grant access.")
        @Schema(type = "integer", format = "int64")
        private String pilotId;
        @Schema(description = SEARCH_DESCRIPTION)
        private String search;
        @Schema(description = SORT_DESCRIPTION, allowableValues = {"name", "latitude", "longitude",
                "elevationMeters", "visibility", "madbId", "flightCount", "lastFlightDate"})
        private String sort;
        @Schema(description = ORDER_DESCRIPTION, allowableValues = {"asc", "desc"})
        private String order;

        public String getPage() {
            return page;
        }

        public void setPage(String page) {
            this.page = page;
        }

        public String getSize() {
            return size;
        }

        public void setSize(String size) {
            this.size = size;
        }

        public String getPilotId() {
            return pilotId;
        }

        public void setPilotId(String pilotId) {
            this.pilotId = pilotId;
        }

        public String getSearch() {
            return search;
        }

        public void setSearch(String search) {
            this.search = search;
        }

        public String getSort() {
            return sort;
        }

        public void setSort(String sort) {
            this.sort = sort;
        }

        public String getOrder() {
            return order;
        }

        public void setOrder(String order) {
            this.order = order;
        }

        public AirfieldService.ListQuery toServiceQuery() {
            Integer parsedPage = parseNumber(page, Integer.class);
            Integer parsedSize = parseNumber(size, Integer.class);
            return new AirfieldService.ListQuery(parsedPage == null ? 0 : parsedPage,
                    parsedSize == null ? DEFAULT_SIZE : parsedSize,
                    parseNumber(pilotId, Long.class), search, sort, order);
        }

        private static <T extends Number> T parseNumber(String raw, Class<T> type) {
            if (raw == null || raw.isEmpty()) {
                return null;
            }
            try {
                return NumberUtils.parseNumber(raw, type);
            } catch (IllegalArgumentException exception) {
                throw ApiException.badRequest("Request could not be parsed");
            }
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an airfield", tags = {"Airfields"})
    @SuccessfulResponse(errors = {404})
    public AirfieldResponse get(@PathVariable Long id) {
        return airfieldService.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an airfield as an administrator or owner-profile manager",
            tags = {"Airfields"})
    @SuccessfulResponse(errors = {403, 404})
    public AirfieldResponse update(@PathVariable Long id, @Valid @RequestBody AirfieldRequest request) {
        return airfieldService.update(id, request);
    }

}