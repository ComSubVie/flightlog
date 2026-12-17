package com.flightlog.backend.pilot;

import java.io.IOException;
import java.io.InputStream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class PilotDefaultImage {
    private static final String PLACEHOLDER_PATH = "pilot-images/default.svg";
    private final byte[] image;

    public PilotDefaultImage() {
        try (InputStream input = new ClassPathResource(PLACEHOLDER_PATH).getInputStream()) {
            image = input.readAllBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("Pilot placeholder image is missing", exception);
        }
    }

    public byte[] bytes() {
        return image;
    }
}
