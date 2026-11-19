package com.flightlog.backend.flight;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Resolves and validates the complete proposed state before preview or mutation. */
@Component
final class FlightImportPlanner {
    private final FlightImportSource source;
    private final AccessPolicy access;

    FlightImportPlanner(FlightImportSource source, AccessPolicy access) {
        this.source = source;
        this.access = access;
    }

    Flight save(Flight flight) {
        return source.save(flight);
    }

    List<PlannedFlight> plan(byte[] bytes, String format, UserAccount actor) {
        if (!"csv".equals(format) && !"xlsx".equals(format)) {
            throw ApiException.badRequest("format must be csv or xlsx");
        }
        List<List<String>> rows = FlightImportParser.parse(bytes, format);
        FlightImportSource.ReferenceIndex references = source.referenceIndex();
        Set<String> incomingKeys = new HashSet<>();
        List<PlannedFlight> plan = new ArrayList<>();
        for (List<String> row : rows) {
            FlightImportService.FlightData data = FlightImportRowParser.parse(row);
            addRow(plan, incomingKeys, references, actor, data);
        }
        return List.copyOf(plan);
    }

    private void addRow(List<PlannedFlight> plan, Set<String> incomingKeys,
            FlightImportSource.ReferenceIndex references, UserAccount actor, FlightImportService.FlightData data) {
        if (!incomingKeys.add(data.key())) {
            throw ApiException.badRequest("Flight import contains duplicate flight keys");
        }
        FlightImportProposal proposal = resolve(data, references);
        authorize(actor, proposal.pilot(), proposal.existing());
        validateAssociations(proposal);
        boolean noOp = proposal.existing() != null && isNoOp(proposal);
        plan.add(new PlannedFlight(data, proposal.existing(), proposal.pilot(), proposal.airfield(),
                proposal.model(), Set.copyOf(proposal.batteries()), noOp));
    }

    private FlightImportProposal resolve(FlightImportService.FlightData data,
            FlightImportSource.ReferenceIndex references) {
        Pilot pilot = requireResource(references.pilots().get(data.pilotKey()), "Pilot");
        AircraftModel model = requireResource(references.models().get(data.modelKey()), "Model");
        Airfield airfield = requireResource(references.airfields().get(data.airfieldKey()), "Airfield");
        List<Battery> rowBatteries = data.batteryKeys().stream()
                .map(key -> requireResource(references.batteries().get(key), "Battery")).toList();
        Flight existing = references.flights().get(data.key());
        return new FlightImportProposal(data, existing, pilot, model, airfield, rowBatteries);
    }

    private void validateAssociations(FlightImportProposal proposal) {
        boolean unchangedHistoricalEdge = unchangedHistoricalEdge(proposal);
        if (!proposal.model().hasPilot(proposal.pilot().getId()) && !unchangedHistoricalEdge) {
            throw ApiException.badRequest("The model is not associated with the selected actual pilot");
        }
        for (Battery battery : proposal.batteries()) {
            validateBattery(proposal, battery, unchangedHistoricalEdge);
        }
    }

    private boolean unchangedHistoricalEdge(FlightImportProposal proposal) {
        Flight existing = proposal.existing();
        return existing != null
                && existing.getPilot().getId().equals(proposal.pilot().getId())
                && existing.getModel().getId().equals(proposal.model().getId())
                && sameBatterySet(existing.getBatteries(), proposal.batteries());
    }

    private void validateBattery(FlightImportProposal proposal, Battery battery, boolean unchangedHistoricalEdge) {
        boolean unchangedBattery = unchangedHistoricalEdge && proposal.existing().getBatteries().stream()
                .anyMatch(old -> old.getId().equals(battery.getId()));
        boolean validOwner = battery.getPilot().getId().equals(proposal.pilot().getId());
        boolean active = battery.getStatus() == BatteryStatus.ACTIVE;
        if ((!validOwner || !active) && !unchangedBattery) {
            throw ApiException.badRequest("A battery is not valid for the selected actual pilot");
        }
    }

    private void authorize(UserAccount actor, Pilot destination, Flight existing) {
        if (actor.getRole().name().equals("ADMIN")) {
            return;
        }
        boolean canManageDestination = access.canManagePilot(destination.getId());
        boolean canManageSource = existing == null || access.canManagePilot(existing.getPilot().getId());
        if (!canManageDestination || !canManageSource) {
            throw new AccessDeniedException("Current pilot management permission is required for every affected pilot");
        }
    }

    private boolean isNoOp(FlightImportProposal proposal) {
        Flight existing = proposal.existing();
        return matchesResources(existing, proposal) && matchesDetails(existing, proposal)
                && sameBatterySet(existing.getBatteries(), proposal.batteries());
    }

    private boolean matchesResources(Flight existing, FlightImportProposal proposal) {
        return existing.getPilot().getId().equals(proposal.pilot().getId())
                && existing.getModel().getId().equals(proposal.model().getId())
                && existing.getAirfield().getId().equals(proposal.airfield().getId());
    }

    private boolean matchesDetails(Flight existing, FlightImportProposal proposal) {
        FlightImportService.FlightData data = proposal.data();
        return existing.getTakeoffAt().equals(data.takeoffAt())
                && existing.getDurationSeconds().equals(data.durationSeconds())
                && java.util.Objects.equals(existing.getEvent(), data.event())
                && existing.getBatteryConnectionMode() == data.mode();
    }

    private boolean sameBatterySet(java.util.Collection<Battery> left, List<Battery> right) {
        return left.stream().map(Battery::getId).collect(java.util.stream.Collectors.toSet())
                .equals(right.stream().map(Battery::getId).collect(java.util.stream.Collectors.toSet()));
    }

    private <T> T requireResource(T resource, String name) {
        if (resource == null) {
            throw ApiException.badRequest(name + " stable key does not resolve");
        }
        return resource;
    }

    record PlannedFlight(FlightImportService.FlightData data, Flight existing, Pilot pilot,
            Airfield airfield, AircraftModel model, Set<Battery> batteries, boolean noOp) {
    }

    private record FlightImportProposal(FlightImportService.FlightData data, Flight existing, Pilot pilot,
            AircraftModel model, Airfield airfield, List<Battery> batteries) {
    }
}
