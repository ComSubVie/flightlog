package com.flightlog.backend.datatransfer;

import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.model.ModelImageRepository;
import com.flightlog.backend.pilot.PilotImage;
import com.flightlog.backend.pilot.PilotImageRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

@Component
class BackupRelatedSnapshotReader {
    private final FlightRepository flightRepository;
    private final ChargeRepository chargeRepository;
    private final MaintenanceRepository maintenanceRepository;
    private final ModelImageRepository modelImageRepository;
    private final PilotImageRepository pilotImageRepository;

    BackupRelatedSnapshotReader(
            FlightRepository flightRepository,
            ChargeRepository chargeRepository,
            MaintenanceRepository maintenanceRepository,
            ModelImageRepository modelImageRepository,
            PilotImageRepository pilotImageRepository) {
        this.flightRepository = flightRepository;
        this.chargeRepository = chargeRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.modelImageRepository = modelImageRepository;
        this.pilotImageRepository = pilotImageRepository;
    }

    RelatedRecords read() {
        return new RelatedRecords(
                readFlights(),
                readCharges(),
                readMaintenance(),
                BackupPageTraversal.readAll(modelImageRepository),
                BackupPageTraversal.readAll(pilotImageRepository));
    }

    private List<Flight> readFlights() {
        List<Flight> result = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            Page<Flight> page = flightRepository.findAll(BackupPageTraversal.page(pageNumber));
            List<Long> ids = page.getContent().stream().map(Flight::getId).toList();
            Map<Long, Flight> hydrated = BackupPageTraversal.indexById(
                    flightRepository.findWithAssociationsByIdIn(ids));
            page.getContent().forEach(flight -> result.add(BackupPageTraversal.requireValue(
                    hydrated, flight.getId(), "flight association")));
            if (!page.hasNext()) {
                return List.copyOf(result);
            }
        }
    }

    private List<Charge> readCharges() {
        List<Charge> result = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            Page<Charge> page = chargeRepository.findAll(BackupPageTraversal.page(pageNumber));
            List<Long> ids = page.getContent().stream().map(Charge::getId).toList();
            if (!ids.isEmpty()) {
                chargeRepository.findWithVoltagesByIdIn(ids);
                chargeRepository.findWithResistancesByIdIn(ids);
            }
            result.addAll(page.getContent());
            if (!page.hasNext()) {
                return List.copyOf(result);
            }
        }
    }

    private List<MaintenanceEntry> readMaintenance() {
        List<MaintenanceEntry> result = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            Page<MaintenanceEntry> page = maintenanceRepository.findAll(BackupPageTraversal.page(pageNumber));
            List<Long> ids = page.getContent().stream().map(MaintenanceEntry::getId).toList();
            Map<Long, MaintenanceEntry> hydrated = BackupPageTraversal.indexById(
                    maintenanceRepository.findWithModelsByIdIn(ids));
            page.getContent().forEach(entry -> result.add(BackupPageTraversal.requireValue(
                    hydrated, entry.getId(), "maintenance model")));
            if (!page.hasNext()) {
                return List.copyOf(result);
            }
        }
    }

    record RelatedRecords(
            List<Flight> flights,
            List<Charge> charges,
            List<MaintenanceEntry> maintenanceEntries,
            List<ModelImage> modelImages,
            List<PilotImage> pilotImages) {
    }
}
