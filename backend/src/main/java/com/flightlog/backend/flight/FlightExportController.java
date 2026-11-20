package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/flight-transfers")
@Tag(name = "Flight transfers")
@ProtectedApi
public class FlightExportController {
    private static final String CSV_MEDIA_TYPE = "text/csv; charset=UTF-8";
    private static final String XLSX_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final int EXACT_TYPE_SPECIFICITY = 4;
    private static final int EXACT_SUBTYPE_SPECIFICITY = 2;
    private final FlightTransferService flightTransferService;

    public FlightExportController(FlightTransferService flightTransferService) {
        this.flightTransferService = flightTransferService;
    }

    @GetMapping("/export")
    @Operation(summary = "Export all readable flights as CSV or XLSX",
            description = "The ordered headers are key, pilotKey, airfieldKey, modelKey, batteryKeys, takeoffAt, "
                    + "durationSeconds, takeoffLandingCount, event, eventIsNull, batteryConnectionMode, pilotName, "
                    + "airfieldName, modelName, batteryNames. Battery columns are JSON string arrays. CSV BOM defaults "
                    + "to false.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Complete flight file",
                    content = {
                            @Content(mediaType = CSV_MEDIA_TYPE,
                                    schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = XLSX_MEDIA_TYPE,
                                    schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "400", description = "Invalid format, filters, or export limit",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = com.flightlog.backend.common.web.ApiErrorResponse.class))),
            @ApiResponse(responseCode = "406", description = "The selected format is not acceptable",
                    content = @Content)
    })
    public ResponseEntity<byte[]> export(@ParameterObject FlightTransferQuery query,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String accept) {
        String format = query.getFormat();
        if (!"csv".equals(format) && !"xlsx".equals(format)) {
            throw ApiException.badRequest("format must be csv or xlsx");
        }
        if (query.isBom() && !"csv".equals(format)) {
            throw ApiException.badRequest("bom is supported only for csv");
        }
        if (!accepts(format, accept)) {
            return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).build();
        }
        FlightTransferService.Download download = flightTransferService.export(
                query.filters(), format, query.isBom());
        return new ResponseEntity<>(download.content(), downloadHeaders(download), HttpStatus.OK);
    }

    private boolean accepts(String format, String accept) {
        if (accept == null || accept.isBlank()) {
            return true;
        }
        MediaType representation = MediaType.parseMediaType("csv".equals(format) ? CSV_MEDIA_TYPE : XLSX_MEDIA_TYPE);
        try {
            return isAcceptable(MediaType.parseMediaTypes(accept), representation);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean isAcceptable(List<MediaType> ranges, MediaType representation) {
        MediaType bestRange = ranges.stream()
                .filter(range -> range.isCompatibleWith(representation))
                .filter(range -> parametersMatch(range, representation))
                .max(java.util.Comparator.comparingInt(this::specificity)
                        .thenComparingDouble(MediaType::getQualityValue))
                .orElse(null);
        return bestRange != null && bestRange.getQualityValue() > 0;
    }

    private boolean parametersMatch(MediaType range, MediaType representation) {
        return range.getParameters().entrySet().stream()
                .filter(parameter -> !parameter.getKey().equalsIgnoreCase("q"))
                .allMatch(parameter -> parameter.getValue().equalsIgnoreCase(
                        representation.getParameter(parameter.getKey())));
    }

    private int specificity(MediaType range) {
        int typeSpecificity = range.isWildcardType() ? 0 : EXACT_TYPE_SPECIFICITY;
        int subtypeSpecificity = range.isWildcardSubtype() ? 0 : EXACT_SUBTYPE_SPECIFICITY;
        int parameterSpecificity = (int) range.getParameters().keySet().stream()
                .filter(parameter -> !parameter.equalsIgnoreCase("q")).count();
        return typeSpecificity + subtypeSpecificity + parameterSpecificity;
    }

    private HttpHeaders downloadHeaders(FlightTransferService.Download download) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(download.mediaType()));
        headers.setContentLength(download.content().length);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(download.filename(), StandardCharsets.UTF_8).build());
        headers.setCacheControl("no-store");
        return headers;
    }
}
