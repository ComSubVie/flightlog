package com.flightlog.backend.dev;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class DevSeedRunner implements ApplicationRunner {
    private static final String SEED_PROPERTY = "flightlog.dev.data-file";
    private final Environment environment;
    private final DevSeedService seedService;
    private final ObjectMapper objectMapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    public DevSeedRunner(Environment environment, DevSeedService seedService) {
        this.environment = environment;
        this.seedService = seedService;
    }

    @Override
    public void run(ApplicationArguments args) {
        DevSeedData data = readData();
        seedService.importData(data);
    }

    private DevSeedData readData() {
        try (InputStream input = inputStream()) {
            return objectMapper.readValue(input, DevSeedData.class);
        } catch (JsonMappingException exception) {
            String path = exception.getPath().stream()
                    .map(reference -> reference.getFieldName() == null ? "record" : reference.getFieldName())
                    .collect(Collectors.joining("."));
            throw new IllegalStateException("Dev dataset JSON is invalid near "
                    + (path.isBlank() ? "a record" : path) + "; check JSON syntax, field names, and value types.");
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Dev dataset JSON is malformed; check its syntax and required fields.");
        } catch (IOException exception) {
            throw new IllegalStateException("Dev dataset file is unavailable or unreadable.");
        }
    }

    private InputStream inputStream() throws IOException {
        if (environment.containsProperty(SEED_PROPERTY)) {
            String selected = environment.getProperty(SEED_PROPERTY);
            if (selected == null || selected.isBlank()) {
                throw new IllegalStateException("Dev dataset file selection is empty; provide a readable file path.");
            }
            Path file = Path.of(selected);
            if (!Files.isRegularFile(file) || !Files.isReadable(file)) {
                throw new IllegalStateException("Selected dev dataset file is missing or unreadable.");
            }
            return Files.newInputStream(file);
        }
        return new ClassPathResource("dev/seed.json").getInputStream();
    }
}
