package com.flightlog.backend.dev;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DevSeedService {
    private final DevSeedValidator validator;
    private final DevSeedAccountPilotImporter accountPilotImporter;
    private final DevSeedModelBatteryImporter modelBatteryImporter;
    private final DevSeedFlightImporter flightImporter;

    public DevSeedService(DevSeedValidator validator, DevSeedAccountPilotImporter accountPilotImporter,
            DevSeedModelBatteryImporter modelBatteryImporter, DevSeedFlightImporter flightImporter) {
        this.validator = validator;
        this.accountPilotImporter = accountPilotImporter;
        this.modelBatteryImporter = modelBatteryImporter;
        this.flightImporter = flightImporter;
    }

    @Transactional
    public void importData(DevSeedData data) {
        validator.validate(data);
        DevSeedAccountPilotImporter.ImportedPeople people = accountPilotImporter.importRecords(data);
        DevSeedModelBatteryImporter.ImportedResources resources =
                modelBatteryImporter.importRecords(data, people.pilots());
        flightImporter.importRecords(data, people.pilots(), resources.models(), resources.batteries());
    }

}
