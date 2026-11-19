package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.ApiException;
import java.time.Instant;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = FlightExportController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FlightExportExceptionHandler {
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException exception) {
        ApiErrorResponse body = new ApiErrorResponse(Instant.now(), exception.getStatus().value(),
                exception.getStatus().getReasonPhrase(), exception.getMessage(), exception.getFieldErrors());
        return ResponseEntity.status(exception.getStatus()).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
