package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

@Component
class BackupDirectorySnapshotReader {
    private final UserAccountRepository userRepository;
    private final PilotRepository pilotRepository;
    private final AircraftModelRepository modelRepository;
    private final BatteryRepository batteryRepository;
    private final AirfieldRepository airfieldRepository;

    BackupDirectorySnapshotReader(
            UserAccountRepository userRepository,
            PilotRepository pilotRepository,
            AircraftModelRepository modelRepository,
            BatteryRepository batteryRepository,
            AirfieldRepository airfieldRepository) {
        this.userRepository = userRepository;
        this.pilotRepository = pilotRepository;
        this.modelRepository = modelRepository;
        this.batteryRepository = batteryRepository;
        this.airfieldRepository = airfieldRepository;
    }

    DirectoryRecords read() {
        return new DirectoryRecords(
                BackupPageTraversal.readAll(userRepository),
                readPilots(),
                BackupPageTraversal.readAll(modelRepository),
                BackupPageTraversal.readAll(batteryRepository),
                BackupPageTraversal.readAll(airfieldRepository));
    }

    private List<Pilot> readPilots() {
        List<Pilot> result = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            Page<Pilot> page = pilotRepository.findAll(BackupPageTraversal.page(pageNumber));
            List<Long> ids = page.getContent().stream().map(Pilot::getId).toList();
            Map<Long, Pilot> hydrated = BackupPageTraversal.indexById(
                    pilotRepository.findWithManagersByIdIn(ids));
            page.getContent().forEach(pilot -> result.add(BackupPageTraversal.requireValue(
                    hydrated, pilot.getId(), "pilot manager")));
            if (!page.hasNext()) {
                return List.copyOf(result);
            }
        }
    }

    record DirectoryRecords(
            List<UserAccount> users,
            List<Pilot> pilots,
            List<AircraftModel> models,
            List<Battery> batteries,
            List<Airfield> airfields) {
    }
}
