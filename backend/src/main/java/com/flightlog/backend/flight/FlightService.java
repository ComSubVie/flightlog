package com.flightlog.backend.flight;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.attachment.AttachmentRepository;
import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.ModelService;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.security.AccessPolicy;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlightService {
    private final FlightRepository flightRepository;
    private final FlightResourceLookup resourceLookup;
    private final FlightWriteSupport writeSupport;
    private final AttachmentRepository attachmentRepository;

    public FlightService(FlightRepository flightRepository, FlightResourceLookup resourceLookup,
            FlightWriteSupport writeSupport, AttachmentRepository attachmentRepository) {
        this.flightRepository = flightRepository;
        this.resourceLookup = resourceLookup;
        this.writeSupport = writeSupport;
        this.attachmentRepository = attachmentRepository;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public FlightResponse create(FlightRequest request) {
        requireAirfieldReference(request, false);
        writeSupport.lockFlightWrites();
        writeSupport.requirePilotManager(request.pilotId());
        Flight flight = createOrCorrect(null, request);
        writeSupport.recordFlightAudit(flight.getId(), "FLIGHT_RECORDED", "Flight recorded");
        return response(flight);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<FlightResponse> list(FlightListParameters filters) {
        Pageable pageable = PageParameters.pageable(filters.getPage(), filters.getSize());
        if (filters.getAirfieldId() != null
                && !writeSupport.canReadAirfield(filters.getAirfieldId(), resourceLookup)) {
            return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
        }
        var sortRequest = FlightListSort.parse(filters.getSort(), filters.getOrder());
        var specification = FlightSpecifications.from(filters);
        String search = trimmedSearch(filters.getSearch());
        if (search != null) {
            return searchedList(flightRepository.findAll(specification), search, pageable, sortRequest);
        }
        if (!sortRequest.active()) {
            var flights = flightRepository.findAll(specification, pageable);
            List<Long> ids = flights.getContent().stream().map(Flight::getId).toList();
            Map<Long, Flight> withAssociations = flightRepository.findWithAssociationsByIdIn(ids).stream()
                .collect(Collectors.toMap(Flight::getId, Function.identity()));
            return PageResponse.from(flights.map(flight -> withAssociations.get(flight.getId())),
                    flight -> response(flight));
        }
        var ordered = FlightListSort.sort(flightRepository.findAll(specification), sortRequest);
        int totalElements = ordered.size();
        int size = pageable.getPageSize();
        int totalPages = (totalElements + size - 1) / size;
        long offset = (long) pageable.getPageNumber() * size;
        int fromIndex = offset > totalElements ? totalElements : (int) offset;
        long upper = offset + size;
        int toIndex = upper > totalElements ? totalElements : (int) upper;
        var slice = ordered.subList(fromIndex, toIndex);
        List<Long> ids = slice.stream().map(Flight::getId).toList();
        Map<Long, Flight> withAssociations = flightRepository.findWithAssociationsByIdIn(ids).stream()
            .collect(Collectors.toMap(Flight::getId, Function.identity()));
        var content = slice.stream().map(flight -> withAssociations.getOrDefault(flight.getId(), flight))
            .map(this::response).toList();
        return new PageResponse<>(content, pageable.getPageNumber(), size, totalElements, totalPages);
    }

    private PageResponse<FlightResponse> searchedList(List<Flight> candidates, String search,
            Pageable pageable, FlightListSort.Request sortRequest) {
        List<Long> ids = candidates.stream().map(Flight::getId).toList();
        Map<Long, Flight> withAssociations = flightRepository.findWithAssociationsByIdIn(ids).stream()
            .collect(Collectors.toMap(Flight::getId, Function.identity()));
        var matching = candidates.stream()
            .map(flight -> withAssociations.getOrDefault(flight.getId(), flight))
            .filter(flight -> matchesSearch(flight, search))
            .toList();
        var ordered = FlightListSort.sort(matching, sortRequest);
        int totalElements = ordered.size();
        int size = pageable.getPageSize();
        int totalPages = (totalElements + size - 1) / size;
        long offset = (long) pageable.getPageNumber() * size;
        int fromIndex = offset > totalElements ? totalElements : (int) offset;
        long upper = offset + size;
        int toIndex = upper > totalElements ? totalElements : (int) upper;
        return new PageResponse<>(ordered.subList(fromIndex, toIndex).stream().map(this::response).toList(),
                pageable.getPageNumber(), size, totalElements, totalPages);
    }

    private static String trimmedSearch(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean matchesSearch(Flight flight, String search) {
        return matchesFlightFields(flight, search) || matchesRelatedNames(flight, search);
    }

    private static boolean matchesFlightFields(Flight flight, String search) {
        return containsIgnoreCase(flight.getEvent(), search)
                || containsIgnoreCase(flight.getWeather(), search)
                || containsIgnoreCase(flight.getPilot().getName(), search)
                || containsIgnoreCase(flight.getModel().getName(), search);
    }

    private boolean matchesRelatedNames(Flight flight, String search) {
        return matchesAirfieldName(flight, search)
                || flight.getBatteries().stream()
                        .anyMatch(battery -> containsIgnoreCase(battery.getName(), search));
    }

    private boolean matchesAirfieldName(Flight flight, String search) {
        return writeSupport.canReadAirfield(flight.getAirfield())
                && containsIgnoreCase(flight.getAirfield().getName(), search);
    }

    private static boolean containsIgnoreCase(String value, String search) {
        if (value == null) {
            return false;
        }
        int maximum = value.length() - search.length();
        for (int index = 0; index <= maximum; index++) {
            if (value.regionMatches(true, index, search, 0, search.length())) {
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public FlightResponse get(Long id) {
        Flight flight = findFlight(id);
        return response(flight);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public FlightResponse correct(Long id, FlightRequest request) {
        requireAirfieldReference(request, true);
        writeSupport.lockFlightWrites();
        Flight flight = findFlight(id);
        writeSupport.requirePilotManager(flight.getPilot().getId());
        writeSupport.requirePilotManager(request.pilotId());
        Flight corrected = createOrCorrect(flight, request);
        writeSupport.recordFlightAudit(id, "FLIGHT_CORRECTED", "Flight corrected");
        return response(corrected);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public void delete(Long id) {
        writeSupport.lockFlightWrites();
        Flight flight = findFlight(id);
        writeSupport.requirePilotManager(flight.getPilot().getId());
        writeSupport.recordFlightAudit(id, "FLIGHT_DELETED", "Flight deleted");
        attachmentRepository.deleteByTargetTypeAndTargetId(EntityType.FLIGHT, id);
        writeSupport.retainHistory(flight);
        flight.getBatteries().clear();
        flightRepository.delete(flight);
        flightRepository.flush();
    }

    private Flight createOrCorrect(Flight existing, FlightRequest request) {
        FlightContext.Values context = FlightContext.normalizeRaw(request.flightContext(), request.durationSeconds());
        Pilot pilot = resourceLookup.pilot(request.pilotId());
        AircraftModel model = writeSupport.findModel(request.modelId());
        if (!model.hasPilot(pilot.getId())) {
            throw ApiException.badRequest("The selected model does not belong to the selected pilot");
        }
        Airfield airfield = resolveAirfield(existing, request, pilot);
        List<Battery> batteries = resourceLookup.batteries(request.batteryIds());
        validateBatteries(pilot, batteries);
        Instant takeoffAt = request.takeoffAt().plusNanos(500).truncatedTo(ChronoUnit.MICROS);
        Flight candidate = new Flight(pilot, airfield, model, Set.copyOf(batteries));
        candidate.setFlightDetails(takeoffAt, request.durationSeconds(),
                request.normalizedTakeoffLandingCount(), request.event(),
                request.batteryConnectionMode());
        candidate.setFlightContext(context);
        FlightOverlapValidator.requireNoOverlapForFlights(flightRepository.findAll(), existing, candidate);
        if (existing == null) {
            return flightRepository.save(candidate);
        }
        existing.updateResources(pilot, airfield, model, Set.copyOf(batteries));
        existing.setFlightDetails(takeoffAt, request.durationSeconds(),
                request.normalizedTakeoffLandingCount(), request.event(), request.batteryConnectionMode());
        existing.setFlightContext(context);
        return existing;
    }

    private Airfield resolveAirfield(Flight existing, FlightRequest request, Pilot pilot) {
        if (request.airfieldId() == null) {
            if (request.airfieldIdPresent() && existing != null
                    && existing.getPilot().getId().equals(pilot.getId())
                    && !writeSupport.canReadAirfield(existing.getAirfield())) {
                return existing.getAirfield();
            }
            throw ApiException.badRequest("An accessible airfield is required for this flight");
        }
        Airfield airfield = resourceLookup.airfield(request.airfieldId());
        if (!writeSupport.canUseAirfieldForPilot(airfield, pilot.getId())) {
            throw ApiException.badRequest("The selected airfield is not available to the flight's actual pilot");
        }
        return airfield;
    }

    private void requireAirfieldReference(FlightRequest request, boolean correction) {
        if (!request.airfieldIdPresent()) {
            throw ApiException.badRequest("airfieldId is required",
                    "airfieldId", "Provide airfieldId, using null only for hidden-airfield preservation on correction.");
        }
        if (!correction && request.airfieldId() == null) {
            throw ApiException.badRequest("airfieldId is required",
                    "airfieldId", "Flight creation requires a non-null accessible airfield.");
        }
    }

    private FlightResponse response(Flight flight) {
        return FlightResponse.from(flight, writeSupport.canReadAirfield(flight.getAirfield()));
    }

    private void validateBatteries(Pilot pilot, List<Battery> batteries) {
        for (Battery battery : batteries) {
            if (!battery.hasPilot(pilot.getId())) {
                throw ApiException.badRequest("All batteries must be associated with the selected pilot");
            }
            if (battery.getStatus() != BatteryStatus.ACTIVE) {
                throw ApiException.conflict("Retired batteries cannot be used for flights");
            }
        }
    }

    private Flight findFlight(Long id) {
        return flightRepository.findWithAssociationsById(id)
                .orElseThrow(() -> ApiException.notFound("Flight not found"));
    }

    @Component
    static final class FlightWriteSupport {
        private final ModelService modelService;
        private final AccessPolicy accessPolicy;
        private final AuditService auditService;
        private final FlightImportHistoryRetainer historyRetainer;

        FlightWriteSupport(ModelService modelService, AccessPolicy accessPolicy, AuditService auditService,
                FlightImportHistoryRetainer historyRetainer) {
            this.modelService = modelService;
            this.accessPolicy = accessPolicy;
            this.auditService = auditService;
            this.historyRetainer = historyRetainer;
        }

        void lockFlightWrites() {
            modelService.lockFlightWrites();
        }

        void requirePilotManager(Long pilotId) {
            accessPolicy.requirePilotManager(pilotId);
        }

        void recordFlightAudit(Long flightId, String action, String summary) {
            auditService.record(EntityType.FLIGHT, flightId, action, summary);
        }

        void retainHistory(Flight flight) {
            historyRetainer.retain(flight);
        }

        AircraftModel findModel(Long id) {
            return modelService.findModel(id);
        }

        boolean canReadAirfield(Long airfieldId, FlightResourceLookup lookup) {
            return lookup.canReadAirfield(airfieldId, accessPolicy);
        }

        boolean canReadAirfield(Airfield airfield) {
            return accessPolicy.canReadAirfield(airfield);
        }

        boolean canUseAirfieldForPilot(Airfield airfield, Long pilotId) {
            return accessPolicy.canUseAirfieldForPilot(airfield, pilotId);
        }
    }
}
