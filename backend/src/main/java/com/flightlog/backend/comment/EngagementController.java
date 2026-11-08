package com.flightlog.backend.comment;

import com.flightlog.backend.audit.AuditResponse;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.Pagination;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/{entityType}/{entityId}", produces = "application/json")
@Tag(name = "Comments and audit")
@ProtectedApi
public class EngagementController {
    private final EngagementService engagementService;

    public EngagementController(EngagementService engagementService) {
        this.engagementService = engagementService;
    }

    @PostMapping("/comments")
    @Operation(summary = "Add a comment to a supported entity")
    @CreatedResponse(errors = {404})
    public ResponseEntity<CommentResponse> addComment(
            @EngagementTarget @PathVariable String entityType, @PathVariable Long entityId,
            @Valid @RequestBody CommentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(engagementService.addComment(entityType, entityId, request));
    }

    @GetMapping("/comments")
    @Operation(summary = "List comments for a supported entity")
    @SuccessfulResponse(errors = {404})
    @Pagination
    public PageResponse<CommentResponse> comments(@EngagementTarget @PathVariable String entityType, @PathVariable Long entityId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return engagementService.comments(entityType, entityId, page, size);
    }

    @GetMapping("/audit")
    @Operation(summary = "List audit entries for a supported entity")
    @SuccessfulResponse(errors = {404})
    @Pagination
    public PageResponse<AuditResponse> audit(@EngagementTarget @PathVariable String entityType, @PathVariable Long entityId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return engagementService.audit(entityType, entityId, page, size);
    }
}