package com.flightlog.backend.comment;

import java.time.Instant;

public record CommentResponse(Long id, String authorUsername, String text, Instant createdAt) {
    public static CommentResponse from(Comment comment) {
        return new CommentResponse(comment.getId(), comment.getAuthorUsername(), comment.getText(),
                comment.getCreatedAt());
    }
}