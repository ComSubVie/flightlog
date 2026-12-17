package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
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
@RequestMapping("/api/battery-transfers")
@Tag(name = "Battery transfers")
@ProtectedApi
public class BatteryExportController {
    private static final int EXACT_TYPE_SPECIFICITY = 4;
    private static final int EXACT_SUBTYPE_SPECIFICITY = 2;
    private final BatteryTransferService batteryTransferService;

    public BatteryExportController(BatteryTransferService batteryTransferService) {
        this.batteryTransferService = batteryTransferService;
    }

    @GetMapping("/export")
    @Operation(operationId = "exportBatteryData",
            summary = "Export all battery data as JSON, SQLite, CSV, or XLSX",
            description = "Returns every battery and charge across all pages without filters. JSON and SQLite are "
                    + "structured lossless formats; CSV and XLSX use the ordered 19-column flattened schema. "
                    + "CSV BOM defaults to false and is supported only for CSV. Accept must allow the selected "
                    + "media type or the otherwise-valid request receives a bodyless 406.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Complete battery file",
                    content = {
                            @Content(mediaType = "application/json",
                                    schema = @Schema(implementation = BatteryTransferDocument.class)),
                            @Content(mediaType = "application/vnd.sqlite3",
                                    schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "text/csv; charset=UTF-8",
                                    schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "400", description = "Invalid format, BOM option, or export limit",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "406", description = "The selected format is not acceptable",
                    content = @Content)
    })
    public ResponseEntity<byte[]> export(@ParameterObject BatteryTransferExportQuery query,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String accept) {
        String format = query.getFormat();
        if (!BatteryTransferService.supportsFormat(format)) {
            throw ApiException.badRequest("format must be json, sqlite, csv, or xlsx");
        }
        if (query.isBom() && !BatteryTransferService.FORMAT_CSV.equals(format)) {
            throw ApiException.badRequest("bom is supported only for csv");
        }
        if (!accepts(format, accept)) {
            return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).build();
        }
        BatteryTransferService.Download download =
                batteryTransferService.export(format, query.isBom());
        return new ResponseEntity<>(download.content(), downloadHeaders(download), HttpStatus.OK);
    }

    private boolean accepts(String format, String accept) {
        if (accept == null || accept.isBlank()) {
            return true;
        }
        MediaType representation = MediaType.parseMediaType(BatteryTransferService.mediaType(format));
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
                .max(Comparator.comparingInt(this::specificity)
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

    private HttpHeaders downloadHeaders(BatteryTransferService.Download download) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(download.mediaType()));
        headers.setContentLength(download.content().length);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(download.filename(), StandardCharsets.UTF_8).build());
        headers.setCacheControl("no-store");
        return headers;
    }
}
