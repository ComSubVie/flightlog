package com.flightlog.backend.flight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

class FlightExportLimitsTest {
    private static final Instant TAKEOFF = Instant.parse("2026-03-01T12:00:00Z");

    @Test
    void compressedXlsxBytesAreInclusiveAndTheNextByteFailsDuringExport() {
        FlightExportLimits.Budget production = budget(
                FlightExportLimits.MAX_FILE_BYTES, FlightExportLimits.MAX_EXPANDED_BYTES,
                FlightExportLimits.MAX_ZIP_ENTRIES, FlightExportLimits.MAX_WORKSHEET_ROWS);
        byte[] expected = export(emptyRepository(), production).content();

        assertThat(export(emptyRepository(), budget(expected.length, production.expandedBytes(),
                production.zipEntries(), production.worksheetRows())).content()).isEqualTo(expected);
        assertExportFailsWithoutDownload(emptyRepository(), budget(expected.length - 1, production.expandedBytes(),
                production.zipEntries(), production.worksheetRows()), "file size");
    }

    @Test
    void csvBytesIncludingBomAreInclusiveAndTheNextByteFailsDuringExport() {
        FlightExportLimits.Budget production = budget(
                FlightExportLimits.MAX_FILE_BYTES, FlightExportLimits.MAX_EXPANDED_BYTES,
                FlightExportLimits.MAX_ZIP_ENTRIES, FlightExportLimits.MAX_WORKSHEET_ROWS);
        FlightRepository repository = repository(List.of(flight(1)));
        byte[] expected = ("\uFEFF"
                + "\"key\",\"pilotKey\",\"airfieldKey\",\"modelKey\",\"batteryKeys\",\"takeoffAt\","
                + "\"durationSeconds\",\"takeoffLandingCount\",\"event\",\"eventIsNull\",\"batteryConnectionMode\","
                + "\"pilotName\",\"airfieldName\",\"modelName\",\"batteryNames\"\r\n"
                + "\"flight-key-1\",\"pilot-key\",\"airfield-key\",\"model-key\",\"[]\","
                + "\"2026-03-01T12:00Z\",\"90\",\"1\",\"row-1\",\"false\",\"\","
                + "\"Pilot\",\"Airfield\",\"Model\",\"[]\"\r\n")
                .getBytes(StandardCharsets.UTF_8);
        assertThat(expected[0]).isEqualTo((byte) 0xEF);
        assertThat(expected[1]).isEqualTo((byte) 0xBB);
        assertThat(expected[2]).isEqualTo((byte) 0xBF);

        assertThat(export(repository, budget(expected.length, production.expandedBytes(),
                production.zipEntries(), production.worksheetRows()), "csv", true).content())
                .isEqualTo(expected);
        assertExportFailsWithoutDownload(repository, budget(expected.length - 1, production.expandedBytes(),
                production.zipEntries(), production.worksheetRows()), "file size", "csv", true);
    }

    @Test
    void expandedWorksheetBytesAreInclusiveAndTheNextByteFailsDuringExport() throws IOException {
        FlightExportLimits.Budget production = budget(
                FlightExportLimits.MAX_FILE_BYTES, FlightExportLimits.MAX_EXPANDED_BYTES,
                FlightExportLimits.MAX_ZIP_ENTRIES, FlightExportLimits.MAX_WORKSHEET_ROWS);
        byte[] workbook = export(emptyRepository(), production).content();
        long expandedBytes = expandedBytes(workbook);

        assertThat(export(emptyRepository(), budget(production.fileBytes(), expandedBytes,
                production.zipEntries(), production.worksheetRows())).content()).isEqualTo(workbook);
        assertExportFailsWithoutDownload(emptyRepository(), budget(production.fileBytes(), expandedBytes - 1,
                production.zipEntries(), production.worksheetRows()), "expanded workbook");
    }

    @Test
    void zipEntryCountIsInclusiveAndTheNextEntryFailsDuringExport() throws IOException {
        FlightExportLimits.Budget production = budget(
                FlightExportLimits.MAX_FILE_BYTES, FlightExportLimits.MAX_EXPANDED_BYTES,
                FlightExportLimits.MAX_ZIP_ENTRIES, FlightExportLimits.MAX_WORKSHEET_ROWS);
        byte[] workbook = export(emptyRepository(), production).content();
        long entries = entryCount(workbook);

        assertThat(entries).isEqualTo(5);
        assertThat(export(emptyRepository(), budget(production.fileBytes(), production.expandedBytes(),
                entries, production.worksheetRows())).content()).isEqualTo(workbook);
        assertExportFailsWithoutDownload(emptyRepository(), budget(production.fileBytes(),
                production.expandedBytes(), entries - 1, production.worksheetRows()), "ZIP entry");
    }

    @Test
    void worksheetRowCountIncludesHeaderAndTheNextDataRowFailsDuringExport() {
        List<Flight> flights = List.of(flight(1), flight(2));
        long rowsIncludingHeader = flights.size() + 1L;
        FlightExportLimits.Budget production = budget(
                FlightExportLimits.MAX_FILE_BYTES, FlightExportLimits.MAX_EXPANDED_BYTES,
                FlightExportLimits.MAX_ZIP_ENTRIES, FlightExportLimits.MAX_WORKSHEET_ROWS);

        assertThat(export(repository(List.of(flights.getFirst())), budget(production.fileBytes(),
                production.expandedBytes(), production.zipEntries(), 2)).content()).isNotEmpty();
        assertThat(export(repository(flights), budget(production.fileBytes(), production.expandedBytes(),
                production.zipEntries(), rowsIncludingHeader)).content()).isNotEmpty();
        assertExportFailsWithoutDownload(repository(flights), budget(production.fileBytes(),
                production.expandedBytes(), production.zipEntries(), rowsIncludingHeader - 1), "worksheet row");
    }

    private FlightTransferService.Download export(FlightRepository repository, FlightExportLimits.Budget budget) {
        return export(repository, budget, "xlsx", false);
    }

    private FlightTransferService.Download export(
            FlightRepository repository, FlightExportLimits.Budget budget, String format, boolean bom) {
        return new FlightTransferService(repository, budget).export(new FlightListParameters(), format, bom);
    }

    private void assertExportFailsWithoutDownload(
            FlightRepository repository, FlightExportLimits.Budget budget, String limitDescription) {
        assertExportFailsWithoutDownload(repository, budget, limitDescription, "xlsx", false);
    }

    private void assertExportFailsWithoutDownload(
            FlightRepository repository,
            FlightExportLimits.Budget budget,
            String limitDescription,
            String format,
            boolean bom) {
        assertThatThrownBy(() -> export(repository, budget, format, bom))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining(limitDescription);
    }

    private FlightExportLimits.Budget budget(
            long fileBytes, long expandedBytes, long zipEntries, long worksheetRows) {
        return new FlightExportLimits.Budget(fileBytes, expandedBytes, zipEntries, worksheetRows);
    }

    private FlightRepository emptyRepository() {
        return repository(List.of());
    }

    private FlightRepository repository(List<Flight> flights) {
        FlightRepository repository = mock(FlightRepository.class);
        when(repository.findAll(ArgumentMatchers.<Specification<Flight>>any(),
                ArgumentMatchers.any(Pageable.class)))
                .thenAnswer(invocation -> {
                    Pageable pageable = invocation.getArgument(1);
                    return new PageImpl<>(flights, pageable, flights.size());
                });
        when(repository.findWithAssociationsByIdIn(ArgumentMatchers.anyCollection())).thenReturn(flights);
        return repository;
    }

    private Flight flight(long id) {
        Flight flight = mock(Flight.class);
        Pilot pilot = mock(Pilot.class);
        Airfield airfield = mock(Airfield.class);
        AircraftModel model = mock(AircraftModel.class);
        when(flight.getId()).thenReturn(id);
        when(flight.getTransferKey()).thenReturn("flight-key-" + id);
        when(flight.getPilot()).thenReturn(pilot);
        when(flight.getAirfield()).thenReturn(airfield);
        when(flight.getModel()).thenReturn(model);
        when(flight.getBatteries()).thenReturn(java.util.Set.of());
        when(flight.getTakeoffAt()).thenReturn(TAKEOFF);
        when(flight.getDurationSeconds()).thenReturn(90);
        when(flight.getTakeoffLandingCount()).thenReturn(1);
        when(flight.getEvent()).thenReturn("row-" + id);
        when(pilot.getTransferKey()).thenReturn("pilot-key");
        when(pilot.getName()).thenReturn("Pilot");
        when(airfield.getTransferKey()).thenReturn("airfield-key");
        when(airfield.getName()).thenReturn("Airfield");
        when(model.getTransferKey()).thenReturn("model-key");
        when(model.getName()).thenReturn("Model");
        return flight;
    }

    private long expandedBytes(byte[] workbook) throws IOException {
        long bytes = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(workbook), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                bytes += zip.readAllBytes().length;
            }
        }
        return bytes;
    }

    private long entryCount(byte[] workbook) throws IOException {
        long count = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(workbook), StandardCharsets.UTF_8)) {
            while (zip.getNextEntry() != null) {
                count++;
            }
        }
        return count;
    }
}
