package com.flightlog.backend.model;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMin;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/models", produces = "application/json")
@Tag(name = "Models")
@ProtectedApi
public class ModelQueryController {
    private final ModelService modelService;

    public ModelQueryController(ModelService modelService) {
        this.modelService = modelService;
    }

    @GetMapping
    @Operation(summary = "List models")
    @SuccessfulResponse
    public PageResponse<ModelResponse> list(
            @Parameter(description = "Zero-based page index; must be non-negative.",
                    schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size from 1 through 100.",
                    schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100",
                            defaultValue = "20"))
            @RequestParam(defaultValue = "20") int size,
            @ParameterObject ModelListQuery query) {
        return modelService.list(page, size, query.toFilterValues());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a model")
    @SuccessfulResponse(errors = {404})
    public ModelResponse get(@PathVariable Long id) {
        return modelService.get(id);
    }

    public static class ModelListQuery {
        @Schema(description = "Optional pilot ID filter; returns models associated with this pilot. "
                + "An unknown numeric ID returns an empty page.")
        private Long pilotId;
        @Schema(description = "Optional model name filter; surrounding whitespace is trimmed and a case-insensitive "
                + "substring match is applied. Missing, empty, or whitespace-only values apply no filter.")
        private String name;
        @Schema(description = "Optional exact model type filter. Missing applies no filter, and any other value "
                + "returns 400.", allowableValues = {"PLANE", "HELICOPTER", "DRONE", "OTHER"})
        private String type;
        @Schema(description = "Optional exact model status filter. Missing applies no filter, and any other value "
                + "returns 400.", allowableValues = {"BUILDING", "READY", "MAINTENANCE_NEEDED", "CRASHED", "RETIRED"})
        private String status;
        @Schema(description = "Optional inclusive minimum wingspan or rotor diameter in whole millimetres, from 1 "
                + "through 2147483647. Surrounding whitespace is trimmed and a blank value applies no filter. Models "
                + "with a null wingspanMm are excluded when this bound or maxSizeMm is present; invalid values or a "
                + "minimum greater than the maximum return 400.", type = "integer", format = "int32", minimum = "1",
                maximum = "2147483647")
        private String minSizeMm;
        @Schema(description = "Optional inclusive maximum wingspan or rotor diameter in whole millimetres, from 1 "
                + "through 2147483647. Surrounding whitespace is trimmed and a blank value applies no filter. Models "
                + "with a null wingspanMm are excluded when this bound or minSizeMm is present; invalid values return "
                + "400.", type = "integer", format = "int32", minimum = "1", maximum = "2147483647")
        private String maxSizeMm;
        @DecimalMin(value = "0", inclusive = false)
        @Schema(description = "Optional inclusive minimum weight in grams, as a strictly positive decimal with no "
                + "maximum or fixed scale. Surrounding whitespace is trimmed and a blank value applies no filter. "
                + "Bounds compare by decimal numeric value, and models with a null weightGrams are excluded when this "
                + "bound or maxWeightGrams is present; invalid values or a minimum greater than the maximum return "
                + "400.", type = "number", minimum = "0")
        private String minWeightGrams;
        @DecimalMin(value = "0", inclusive = false)
        @Schema(description = "Optional inclusive maximum weight in grams, as a strictly positive decimal with no "
                + "maximum or fixed scale. Surrounding whitespace is trimmed and a blank value applies no filter. "
                + "Bounds compare by decimal numeric value, and models with a null weightGrams are excluded when this "
                + "bound or minWeightGrams is present; invalid values return 400.", type = "number", minimum = "0")
        private String maxWeightGrams;
        @Schema(description = "Optional model sort key. Missing, empty, or whitespace-only applies the existing "
                + "order; surrounding whitespace is trimmed; the value must be flightCount, totalDurationSeconds, "
                + "averageDurationSeconds, or usagePerPilot and any other value returns 400.",
                allowableValues = {"flightCount", "totalDurationSeconds", "averageDurationSeconds", "usagePerPilot"})
        private String sort;
        @Schema(description = "Optional sort direction, asc or desc. Missing, empty, or whitespace-only defaults to "
                + "desc when sort is present; surrounding whitespace is trimmed; an order without sort or any other "
                + "value returns 400.", allowableValues = {"asc", "desc"})
        private String order;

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

        public Long getPilotId() {
            return pilotId;
        }

        public void setPilotId(Long pilotId) {
            this.pilotId = pilotId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public String getMinSizeMm() {
            return minSizeMm;
        }

        public void setMinSizeMm(String minSizeMm) {
            this.minSizeMm = minSizeMm;
        }

        public String getMaxSizeMm() {
            return maxSizeMm;
        }

        public void setMaxSizeMm(String maxSizeMm) {
            this.maxSizeMm = maxSizeMm;
        }

        public String getMinWeightGrams() {
            return minWeightGrams;
        }

        public void setMinWeightGrams(String minWeightGrams) {
            this.minWeightGrams = minWeightGrams;
        }

        public String getMaxWeightGrams() {
            return maxWeightGrams;
        }

        public void setMaxWeightGrams(String maxWeightGrams) {
            this.maxWeightGrams = maxWeightGrams;
        }

        ModelService.ModelListFilterValues toFilterValues() {
            return new ModelService.ModelListFilterValues(pilotId, name, type, status, minSizeMm, maxSizeMm,
                    minWeightGrams, maxWeightGrams, sort, order);
        }
    }
}
