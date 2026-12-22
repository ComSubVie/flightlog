package com.flightlog.backend.dev;

import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.pilot.Pilot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class DevSeedModelBatteryImporter {
    private final AircraftModelRepository modelRepository;
    private final BatteryRepository batteryRepository;

    public DevSeedModelBatteryImporter(AircraftModelRepository modelRepository, BatteryRepository batteryRepository) {
        this.modelRepository = modelRepository;
        this.batteryRepository = batteryRepository;
    }

    public ImportedResources importRecords(DevSeedData data, Map<String, Pilot> pilots) {
        Map<String, AircraftModel> models = importModels(data, pilots);
        Map<String, Battery> batteries = importBatteries(data, pilots);
        return new ImportedResources(models, batteries);
    }

    private Map<String, AircraftModel> importModels(DevSeedData data, Map<String, Pilot> pilots) {
        Map<String, AircraftModel> models = new HashMap<>();
        for (DevSeedData.Model item : data.models()) {
            List<String> pilotKeys = item.pilotKeys().stream().sorted().toList();
            AircraftModel model = new AircraftModel(pilots.get(pilotKeys.getFirst()), item.name(),
                    item.buildDate(), item.status(), item.type());
            model.setMetadata(com.flightlog.backend.model.ModelMetadata.normalize(item.metadataInput()));
            model.setTransferKey(item.key());
            pilotKeys.stream().skip(1).map(pilots::get).forEach(model::addPilot);
            models.put(item.key(), modelRepository.saveAndFlush(model));
        }
        return models;
    }

    private Map<String, Battery> importBatteries(DevSeedData data, Map<String, Pilot> pilots) {
        Map<String, Battery> batteries = new HashMap<>();
        for (DevSeedData.Battery item : data.batteries()) {
            List<String> pilotKeys = item.pilotKeys() != null
                    ? item.pilotKeys().stream().sorted().toList() : List.of(item.pilotKey());
            Battery battery = new Battery(pilots.get(pilotKeys.getFirst()), item.name(), item.cellCount(),
                    item.capacity(), item.cRating());
            pilotKeys.stream().skip(1).map(pilots::get).forEach(battery::addPilot);
            battery.setTransferKey(item.key());
            battery.initializeDevelopmentState(item.cycles(), item.status());
            battery.setPurchaseDate(item.purchaseDate());
            batteries.put(item.key(), batteryRepository.saveAndFlush(battery));
        }
        return batteries;
    }

    public record ImportedResources(Map<String, AircraftModel> models, Map<String, Battery> batteries) {
    }
}
