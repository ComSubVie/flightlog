package com.flightlog.backend.common.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;

@Schema(requiredProperties = {"timestamp", "status", "error", "message", "fieldErrors"})
public record ApiErrorResponse(Instant timestamp, int status, String error, String message,
        Map<String, String> fieldErrors) {
}