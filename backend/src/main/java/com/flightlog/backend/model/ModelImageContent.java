package com.flightlog.backend.model;

import org.springframework.http.MediaType;

public record ModelImageContent(byte[] content, MediaType mediaType) {
}
