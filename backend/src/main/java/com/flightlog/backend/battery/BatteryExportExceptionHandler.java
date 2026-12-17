package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.ApiException;
import java.time.Instant;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = BatteryExportController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class BatteryExportExceptionHandler {
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException exception) {
        return response(exception.getStatus(), exception.getMessage(), exception.getFieldErrors());
    }

    @ExceptionHandler({BindException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiErrorResponse> handleUnreadableRequest(Exception exception) {
        return response(HttpStatus.BAD_REQUEST, "Request could not be parsed", Map.of());
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String message,
            Map<String, String> fieldErrors) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(
                new ApiErrorResponse(Instant.now(), status.value(), status.getReasonPhrase(), message, fieldErrors));
    }
}
