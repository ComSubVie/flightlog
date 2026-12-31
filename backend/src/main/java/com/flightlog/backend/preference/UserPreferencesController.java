package com.flightlog.backend.preference;

import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/me/preferences", produces = "application/json")
@ProtectedApi
public class UserPreferencesController {
    private static final String TAG = "Preferences";
    private static final String GET_DESCRIPTION = "Returns the authenticated user's theme and timezone preferences. "
            + "When no preference row exists, returns the default theme SYSTEM and timezone UTC without writing a "
            + "row. All authenticated roles can read only their own preferences.";
    private static final String UPDATE_DESCRIPTION = "Replaces the authenticated user's theme and timezone "
            + "preferences and returns them. Theme must be LIGHT, DARK, or SYSTEM; timezone is trimmed and must be "
            + "one of the Java ZoneId available IANA identifiers or UTC. Invalid input returns 400. All "
            + "authenticated roles can update only their own preferences, sessions stay valid, and no audit entry "
            + "is written.";

    private final UserPreferenceService preferenceService;

    public UserPreferencesController(UserPreferenceService preferenceService) {
        this.preferenceService = preferenceService;
    }

    @RequestMapping(method = RequestMethod.GET)
    @Operation(tags = {TAG}, operationId = "getMyPreferences", summary = "Get my preferences",
            description = GET_DESCRIPTION)
    @ApiResponse(responseCode = "200", description = "Successful response", useReturnTypeSchema = true)
    public UserPreferencesResponse get() {
        return preferenceService.current();
    }

    @RequestMapping(method = RequestMethod.PUT)
    @Operation(tags = {TAG}, operationId = "updateMyPreferences", summary = "Update my preferences",
            description = UPDATE_DESCRIPTION)
    @ApiResponse(responseCode = "200", description = "Successful response", useReturnTypeSchema = true)
    public UserPreferencesResponse update(@Valid @RequestBody UserPreferencesRequest request) {
        return preferenceService.update(request);
    }
}
