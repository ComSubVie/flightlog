package com.flightlog.backend.datatransfer;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flightlog.backend.common.web.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class BackupJsonSerializer {
    static final long MAX_BACKUP_BYTES = 64L * 1024 * 1024;
    private final ObjectMapper objectMapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    public byte[] serialize(BackupDocument document) {
        LimitedOutputStream output = new LimitedOutputStream(MAX_BACKUP_BYTES);
        try {
            objectMapper.writeValue(output, document);
        } catch (IOException exception) {
            if (output.isLimitExceeded()) {
                throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "The complete backup exceeds the 64 MiB limit.");
            }
            throw new IllegalStateException("The complete backup could not be serialized.", exception);
        }
        return output.toByteArray();
    }

    static final class LimitedOutputStream extends OutputStream {
        private final long maximumBytes;
        private final ByteArrayOutputStream delegate = new ByteArrayOutputStream();
        private boolean limitExceeded;

        LimitedOutputStream(long maximumBytes) {
            this.maximumBytes = maximumBytes;
        }

        @Override
        public void write(int value) throws IOException {
            ensureCapacity(1);
            delegate.write(value);
        }

        @Override
        public void write(byte[] values, int offset, int length) throws IOException {
            ensureCapacity(length);
            delegate.write(values, offset, length);
        }

        private void ensureCapacity(int length) throws IOException {
            if (length < 0 || delegate.size() + (long) length > maximumBytes) {
                limitExceeded = true;
                throw new IOException("Backup payload limit exceeded.");
            }
        }

        boolean isLimitExceeded() {
            return limitExceeded;
        }

        int size() {
            return delegate.size();
        }

        byte[] toByteArray() {
            return delegate.toByteArray();
        }
    }
}
