package com.flightlog.backend.flight;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import java.time.LocalDate;
import java.time.ZoneOffset;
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

    void lockFlightWrites() {
        source.lockFlightWrites();
    }

    Flight save(Flight flight) {
        return source.save(flight);
    }

    void remove(List<Flight> flights) {
        source.remove(flights);
    }

    boolean hasMissingSelectedPilot(FlightImportScope scope, UserAccount actor) {
        if (scope == null || scope.pilotKeys().isEmpty()) {
            return false;
        }
        requirePilotKeys(scope);
        requireValidScopeDates(scope);
        FlightImportSource.ReferenceIndex references = source.referenceIndex();
        boolean missing = scope.pilotKeys().stream().anyMatch(key -> !references.pilots().containsKey(key));
        if (missing) {
            scope.pilotKeys().stream().map(references.pilots()::get).filter(java.util.Objects::nonNull)
                    .forEach(pilot -> validateSelectedPilot(pilot, actor));
        }
        return missing;
    }

    FlightImportPlan plan(byte[] bytes, String format, FlightImportScope scope, UserAccount actor) {
        if (!"csv".equals(format) && !"xlsx".equals(format)) {
            throw ApiException.badRequest("format must be csv or xlsx");
        }
        FlightImportSource.ReferenceIndex references = source.referenceIndex();
        if (scope != null) {
            validateScope(scope, actor, references);
        }
        List<List<String>> rows = FlightImportParser.parse(bytes, format);
        PlanningContext context = new PlanningContext(new ArrayList<>(), new HashSet<>(), references, actor, scope);
        List<String[]> associationErrors = new ArrayList<>();
        for (int index = 0; index < rows.size(); index++) {
            FlightImportService.FlightData data = FlightImportRowParser.parse(rows.get(index));
            addRow(context, data, index + 1, associationErrors);
        }
        if (!associationErrors.isEmpty()) {
            throw ApiException.badRequest(associationErrorMessage(associationErrors));
        }
        List<Flight> removed = scope != null ? references.flights().values().stream()
                .filter(flight -> inScope(flight.getPilot().getTransferKey(), flight.getTakeoffAt().atOffset(ZoneOffset.UTC)
                        .toLocalDate(), scope))
                .filter(flight -> !context.incomingKeys().contains(flight.getTransferKey()))
                .peek(flight -> authorizeExisting(actor, flight))
                .toList() : List.of();
        source.validateResultingIntervals(context.references().flights(), context.incomingKeys(), removed,
                context.rows());
        return new FlightImportPlan(context.rows(), removed);
    }

    private void addRow(PlanningContext context, FlightImportService.FlightData data, int row,
            List<String[]> associationErrors) {
        if (!context.incomingKeys().add(data.key())) {
            throw ApiException.badRequest("Flight import contains duplicate flight keys");
        }
        FlightImportProposal proposal = resolve(data, context.references());
        authorize(context.actor(), proposal.pilot(), proposal.existing());
        validateRowScope(data, proposal, context.scope());
        validateAssociations(proposal, row, associationErrors);
        context.rows().add(plannedFlight(data, proposal));
    }

    private String associationErrorMessage(List<String[]> errors) {
        List<String> messages = new ArrayList<>();
        List<String> rowsByMismatch = new ArrayList<>();
        for (String[] error : errors) {
            recordAssociationError(messages, rowsByMismatch, error[1], error[0]);
        }
        if (messages.size() == 1) {
            return messages.getFirst();
        }
        List<String> entries = new ArrayList<>();
        for (int index = 0; index < messages.size(); index++) {
            entries.add(formatAssociationEntry(messages.get(index), rowsByMismatch.get(index)));
        }
        return "Flight import has " + entries.size() + " association errors: " + String.join("; ", entries);
    }

    private void recordAssociationError(List<String> messages, List<String> rowsByMismatch,
            String message, String row) {
        int index = messages.indexOf(message);
        if (index < 0) {
            messages.add(message);
            rowsByMismatch.add(row);
            return;
        }
        String rows = rowsByMismatch.get(index);
        boolean rowRecorded = rows.equals(row) || rows.endsWith(", " + row);
        if (!rowRecorded) {
            rowsByMismatch.set(index, rows + ", " + row);
        }
    }

    private String formatAssociationEntry(String message, String rows) {
        String location = rows.contains(", ")
                ? " (data rows " + rows + ")"
                : " (data row " + rows + ")";
        return message + location;
    }

    private PlannedFlight plannedFlight(FlightImportService.FlightData data, FlightImportProposal proposal) {
        boolean noOp = proposal.existing() != null && isNoOp(proposal);
        return new PlannedFlight(data, proposal.existing(), proposal.pilot(), proposal.airfield(),
                proposal.model(), Set.copyOf(proposal.batteries()), noOp);
    }

    private void validateScope(FlightImportScope scope, UserAccount actor,
            FlightImportSource.ReferenceIndex references) {
        requirePilotKeys(scope);
        requireValidScopeDates(scope);
        scope.pilotKeys().forEach(key -> validateSelectedPilot(key, actor, references));
    }

    private void requirePilotKeys(FlightImportScope scope) {
        if (scope == null || scope.pilotKeys().isEmpty()) {
            throw ApiException.badRequest("Replace requires at least one selected pilot key");
        }
        if (scope.pilotKeys().stream().anyMatch(key -> key == null || key.isBlank())) {
            throw ApiException.badRequest("Replace pilot keys must be nonblank");
        }
    }

    private void requireValidScopeDates(FlightImportScope scope) {
        if (scope.fromDate() != null && scope.toDate() != null && scope.fromDate().isAfter(scope.toDate())) {
            throw ApiException.badRequest("fromDate must be on or before toDate");
        }
    }

    private void validateSelectedPilot(String key, UserAccount actor,
            FlightImportSource.ReferenceIndex references) {
        Pilot pilot = requireResource(references.pilots().get(key), "Pilot");
        validateSelectedPilot(pilot, actor);
    }

    private void validateSelectedPilot(Pilot pilot, UserAccount actor) {
        boolean administrator = actor.getRole().name().equals("ADMIN");
        if (!administrator && !access.canManagePilot(pilot.getId())) {
            throw new AccessDeniedException("Current pilot management permission is required for every selected pilot");
        }
    }

    private void validateRowScope(FlightImportService.FlightData data, FlightImportProposal proposal,
            FlightImportScope scope) {
        if (scope == null) {
            return;
        }
        if (proposal.existing() != null) {
            requireInScope(proposal.existing().getPilot().getTransferKey(),
                    proposal.existing().getTakeoffAt().atOffset(ZoneOffset.UTC).toLocalDate(), scope);
        }
        requireInScope(proposal.pilot().getTransferKey(),
                data.takeoffAt().atOffset(ZoneOffset.UTC).toLocalDate(), scope);
    }

    private void requireInScope(String pilotKey, LocalDate date, FlightImportScope scope) {
        if (!inScope(pilotKey, date, scope)) {
            throw ApiException.badRequest("A matched or incoming flight is outside the confirmed replacement scope");
        }
    }

    private boolean inScope(String pilotKey, LocalDate date, FlightImportScope scope) {
        return scope.pilotKeys().contains(pilotKey)
                && (scope.fromDate() == null || !date.isBefore(scope.fromDate()))
                && (scope.toDate() == null || !date.isAfter(scope.toDate()));
    }

    private FlightImportProposal resolve(FlightImportService.FlightData data,
            FlightImportSource.ReferenceIndex references) {
        Pilot pilot = requireResource(references.pilots().get(data.pilotKey()), "Pilot");
        AircraftModel model = requireResource(references.models().get(data.modelKey()), "Model");
        Airfield airfield = requireResource(references.airfields().get(data.airfieldKey()), "Airfield");
        if (!access.canUseAirfieldForPilot(airfield, pilot.getId())) {
            throw ApiException.badRequest("Airfield key is not available to the flight's actual pilot");
        }
        List<Battery> rowBatteries = data.batteryKeys().stream()
                .map(key -> requireResource(references.batteries().get(key), "Battery")).toList();
        Flight existing = references.flights().get(data.key());
        return new FlightImportProposal(data, existing, pilot, model, airfield, rowBatteries);
    }

    private void validateAssociations(FlightImportProposal proposal, int row,
            List<String[]> associationErrors) {
        boolean samePilot = proposal.existing() != null
                && proposal.existing().getPilot().getId().equals(proposal.pilot().getId());
        boolean sameModel = samePilot
                && proposal.existing().getModel().getId().equals(proposal.model().getId());
        if (!proposal.model().hasPilot(proposal.pilot().getId()) && !sameModel) {
            addAssociationError(associationErrors, row, "The model \"" + proposal.model().getName()
                    + "\" is not associated with the selected actual pilot \"" + proposal.pilot().getName() + "\"");
        }
        for (Battery battery : proposal.batteries()) {
            validateBattery(proposal, battery, samePilot, row, associationErrors);
        }
    }

    private void validateBattery(FlightImportProposal proposal, Battery battery, boolean samePilot, int row,
            List<String[]> associationErrors) {
        boolean unchangedBattery = samePilot && proposal.existing().getBatteries().stream()
                .anyMatch(old -> old.getId().equals(battery.getId()));
        boolean validOwner = battery.hasPilot(proposal.pilot().getId());
        boolean active = battery.getStatus() == BatteryStatus.ACTIVE;
        if (!unchangedBattery && !validOwner) {
            addAssociationError(associationErrors, row, "The battery \"" + battery.getName()
                    + "\" is not associated with the selected actual pilot \"" + proposal.pilot().getName()
                    + "\"");
        } else if (!unchangedBattery && !active) {
            addAssociationError(associationErrors, row, "The battery \"" + battery.getName()
                    + "\" is retired and cannot be used for flights");
        }
    }

    private void addAssociationError(List<String[]> associationErrors, int row, String message) {
        associationErrors.add(new String[] {String.valueOf(row), message});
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

    private void authorizeExisting(UserAccount actor, Flight existing) {
        if (!actor.getRole().name().equals("ADMIN") && !access.canManagePilot(existing.getPilot().getId())) {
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
                && existing.getTakeoffLandingCount().equals(data.takeoffLandingCount())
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

    private record PlanningContext(List<PlannedFlight> rows, Set<String> incomingKeys,
            FlightImportSource.ReferenceIndex references, UserAccount actor, FlightImportScope scope) {
    }

    private record FlightImportProposal(FlightImportService.FlightData data, Flight existing, Pilot pilot,
            AircraftModel model, Airfield airfield, List<Battery> batteries) {
    }
}
