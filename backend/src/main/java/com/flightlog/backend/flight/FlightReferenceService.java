package com.flightlog.backend.flight;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserRole;
import com.flightlog.backend.airfield.AirfieldVisibility;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlightReferenceService {
    private final PilotRepository pilotRepository;
    private final AircraftModelRepository modelRepository;
    private final AirfieldRepository airfieldRepository;
    private final BatteryRepository batteryRepository;
    private final AccessPolicy accessPolicy;

    public FlightReferenceService(PilotRepository pilotRepository, AircraftModelRepository modelRepository,
            AirfieldRepository airfieldRepository, BatteryRepository batteryRepository, AccessPolicy accessPolicy) {
        this.pilotRepository = pilotRepository;
        this.modelRepository = modelRepository;
        this.airfieldRepository = airfieldRepository;
        this.batteryRepository = batteryRepository;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<FlightReferenceResponse> list(String kind, int page, int size) {
        PageParameters.pageable(page, size);
        PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id"));
        return switch (kind) {
            case "pilot" -> PageResponse.from(pilotRepository.findAll(request), this::pilot);
            case "model" -> PageResponse.from(modelRepository.findAll(request), this::model);
            case "airfield" -> PageResponse.from(visibleAirfields(request), this::airfield);
            case "battery" -> PageResponse.from(batteryRepository.findAll(request), this::battery);
            default -> throw ApiException.badRequest("kind must be pilot, model, airfield, or battery");
        };
    }

    private org.springframework.data.domain.Page<Airfield> visibleAirfields(PageRequest request) {
        UserAccount user = accessPolicy.currentUser();
        if (user.getRole() == UserRole.ADMIN) {
            return airfieldRepository.findAll(request);
        }
        if (user.getRole() != UserRole.PILOT) {
            return airfieldRepository.findByVisibility(AirfieldVisibility.PUBLIC, request);
        }
        var managed = pilotRepository.findManagedByManagerId(user.getId()).stream()
                .map(Pilot::getId).toList();
        return managed.isEmpty()
                ? airfieldRepository.findByVisibility(AirfieldVisibility.PUBLIC, request)
                : airfieldRepository.findVisibleToProfiles(AirfieldVisibility.PUBLIC, managed, request);
    }

    private FlightReferenceResponse pilot(Pilot pilot) {
        UserAccount user = accessPolicy.currentUser();
        boolean eligible = user != null && (user.getRole() == UserRole.ADMIN
                || user.getRole() == UserRole.PILOT && accessPolicy.canManagePilot(pilot.getId()));
        return new FlightReferenceResponse(pilot.getTransferKey(), pilot.getName(),
                pilot.getRegistration() == null ? "" : pilot.getRegistration(), eligible);
    }

    private FlightReferenceResponse model(AircraftModel model) {
        String context = model.getPilots().stream().map(Pilot::getName).sorted()
                .collect(java.util.stream.Collectors.joining(", "));
        return new FlightReferenceResponse(model.getTransferKey(), model.getName(), context, false);
    }

    private FlightReferenceResponse airfield(Airfield airfield) {
        return new FlightReferenceResponse(airfield.getTransferKey(), airfield.getName(),
                airfield.getLatitude() + ", " + airfield.getLongitude(), false);
    }

    private FlightReferenceResponse battery(Battery battery) {
        String context = battery.getPilots().stream().map(Pilot::getName).sorted()
                .collect(java.util.stream.Collectors.joining(", "));
        return new FlightReferenceResponse(battery.getTransferKey(), battery.getName(),
                context + " · " + battery.getStatus().name(), false);
    }
}
