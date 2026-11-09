package com.flightlog.backend.comment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(requiredProperties = {"id", "authorUsername", "text", "createdAt"})
public record CommentResponse(Long id, String authorUsername, String text, Instant createdAt) {
    public static CommentResponse from(Comment comment) {
        return new CommentResponse(comment.getId(), comment.getAuthorUsername(), comment.getText(),
                comment.getCreatedAt());
    }
}