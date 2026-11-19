package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Reads an uploaded flight file within the public size limit. */
@Component
final class FlightImportFileReader {
    private static final int BUFFER_SIZE = 8192;

    byte[] read(MultipartFile file) {
        try (InputStream input = file.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > FlightImportParser.FILE_LIMIT) {
                    throw ApiException.badRequest("Flight import exceeds the 64 MiB file limit");
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw ApiException.badRequest("Uploaded flight file could not be read");
        }
    }
}
