package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.ApiException;
import java.time.Instant;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = BackupExportController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class BackupExportExceptionHandler {
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ApiErrorResponse> incompleteSnapshot() {
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(new ApiErrorResponse(
                Instant.now(), status.value(), status.getReasonPhrase(),
                "The complete backup snapshot could not be produced.", Map.of()));
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiErrorResponse> backupError(ApiException exception) {
        HttpStatus status = exception.getStatus();
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(new ApiErrorResponse(
                Instant.now(), status.value(), status.getReasonPhrase(), exception.getMessage(),
                exception.getFieldErrors()));
    }
}
