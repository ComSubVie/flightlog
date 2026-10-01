package com.flightlog.backend.model;

import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class ModelDefaultImages {
    private final Map<ModelType, byte[]> images = new EnumMap<>(ModelType.class);

    public ModelDefaultImages() {
        for (ModelType type : ModelType.values()) {
            images.put(type, load(type));
        }
    }

    public byte[] forType(ModelType type) {
        return images.get(type);
    }

    private byte[] load(ModelType type) {
        try (InputStream input = new ClassPathResource("model-images/" + type.name().toLowerCase() + ".svg").getInputStream()) {
            return input.readAllBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("Default image missing for model type " + type, exception);
        }
    }
}
