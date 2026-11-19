package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Checks the ZIP directory as well as the streamed local entries; never extracts archive paths. */
final class FlightImportZipDirectory {
    private FlightImportZipDirectory() {
    }

    static void validate(byte[] bytes, Set<String> streamedNames) {
        try {
            Path file = Files.createTempFile("flight-import-", ".xlsx");
            try {
                Files.write(file, bytes);
                try (ZipFile zip = new ZipFile(file.toFile())) {
                    Set<String> names = zip.stream().map(ZipEntry::getName).collect(Collectors.toSet());
                    if (zip.size() != names.size() || !names.equals(streamedNames)) {
                        throw ApiException.badRequest("Workbook ZIP directory conflicts with its streamed entries");
                    }
                }
            } finally {
                Files.delete(file);
            }
        } catch (IOException exception) {
            throw ApiException.badRequest("Workbook archive directory is corrupt or unavailable");
        }
    }
}
