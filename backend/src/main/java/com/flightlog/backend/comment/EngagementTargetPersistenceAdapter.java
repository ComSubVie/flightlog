package com.flightlog.backend.comment;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import jakarta.persistence.EntityManager;
import java.util.Map;
import org.springframework.stereotype.Repository;

@Repository
public class EngagementTargetPersistenceAdapter {
    private static final Map<EntityType, Class<?>> TARGET_TYPES = Map.of(
            EntityType.PILOT, Pilot.class,
            EntityType.MODEL, AircraftModel.class,
            EntityType.AIRFIELD, Airfield.class,
            EntityType.FLIGHT, Flight.class,
            EntityType.BATTERY, Battery.class,
            EntityType.MAINTENANCE, MaintenanceEntry.class);

    private final EntityManager entityManager;

    public EngagementTargetPersistenceAdapter(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public Object find(EntityType type, Long id) {
        Class<?> targetClass = TARGET_TYPES.get(type);
        return targetClass == null ? null : entityManager.find(targetClass, id);
    }
}
