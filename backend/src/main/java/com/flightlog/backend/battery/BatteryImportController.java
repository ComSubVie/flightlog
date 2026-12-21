package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(value = "/api/battery-transfers", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Battery transfers")
@ProtectedApi
public class BatteryImportController {
    private static final String ASSIGNMENTS_FIELD = "assignments";
    private static final String DESCRIPTION = "Merge is the only import mode. The JSON file must use the exact "
            + "Feature-T32 version-1 schema; SQLite must contain the exact version-1 tables and columns. Files are "
            + "limited to 64 MiB inclusive. Stable keys are nonblank, unique strings of at most 80 characters. Every "
            + "charge batteryKey must resolve to a battery in the file. Selected pilots are added to existing battery "
            + "associations and are never removed. Preview writes nothing and performs no audit. Commit revalidates "
            + "the file, inputs, authorization, and current state and rejects stale previews with 409.";
    private final BatteryImportService service;

    public BatteryImportController(BatteryImportService service) {
        this.service = service;
    }

    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(operationId = "previewBatteryImport", summary = "Preview a JSON or SQLite battery import",
            description = DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Read-only preview token, counts, and battery actions",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = BatteryImportPreviewResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid file, format, schema, value, or limit",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid credentials",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Insufficient role or pilot authority",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public BatteryImportPreviewResponse preview(@RequestPart("file") MultipartFile file,
            @Schema(description = "Input format", allowableValues = {"json", "sqlite"})
            @RequestParam("format") String format,
            @Parameter(description = "Default pilot IDs; repeat for each pilot")
            @ArraySchema(minItems = 1, uniqueItems = true,
                    arraySchema = @Schema(description = "Default pilot IDs; repeat for each pilot"),
                    schema = @Schema(description = "Default pilot IDs; repeat for each pilot", minimum = "1"))
            @RequestParam("defaultPilotIds") List<Long> defaultPilotIds,
            @Schema(description = "Optional raw JSON object mapping a battery key in the file to a nonempty array of unique positive pilot IDs")
            @RequestPart(value = ASSIGNMENTS_FIELD, required = false) String assignments) {
        return service.preview(file, format, defaultPilotIds, resolveAssignments(assignments));
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(operationId = "importBatteryData", summary = "Merge a previewed JSON or SQLite battery import",
            description = DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authoritative create, update, and no-op counts",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = BatteryImportResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid file, format, schema, value, or limit",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid credentials",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Insufficient role or pilot authority",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Stale preview token, changed input, or changed state",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public BatteryImportResponse importBatteries(@RequestPart("file") MultipartFile file,
            @Schema(description = "Input format", allowableValues = {"json", "sqlite"})
            @RequestParam("format") String format,
            @Parameter(description = "Default pilot IDs; repeat for each pilot")
            @ArraySchema(minItems = 1, uniqueItems = true,
                    arraySchema = @Schema(description = "Default pilot IDs; repeat for each pilot"),
                    schema = @Schema(description = "Default pilot IDs; repeat for each pilot", minimum = "1"))
            @RequestParam("defaultPilotIds") List<Long> defaultPilotIds,
            @Schema(description = "Optional raw JSON object mapping a battery key in the file to a nonempty array of unique positive pilot IDs")
            @RequestPart(value = ASSIGNMENTS_FIELD, required = false) String assignments,
            @Schema(description = "Token returned by the matching preview")
            @RequestParam("previewToken") String previewToken) {
        return service.importBatteries(file, format, defaultPilotIds, resolveAssignments(assignments), previewToken);
    }

    private static String resolveAssignments(String assignmentsPart) {
        if (assignmentsPart != null) {
            return assignmentsPart;
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            String parameter = attributes.getRequest().getParameter(ASSIGNMENTS_FIELD);
            if (parameter != null) {
                return parameter;
            }
            return readAssignmentsPart(attributes);
        }
        return null;
    }

    private static String readAssignmentsPart(ServletRequestAttributes attributes) {
        try {
            var part = attributes.getRequest().getPart(ASSIGNMENTS_FIELD);
            if (part != null) {
                return new String(part.getInputStream().readAllBytes(),
                        java.nio.charset.StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }
}
