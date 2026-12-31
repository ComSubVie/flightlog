package com.flightlog.backend.pilot;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.preference.UserPreferenceService;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PilotService {
    private final PilotRepository pilotRepository;
    private final UserAccountRepository userRepository;
    private final PilotFlightSupport pilotSupport;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;

    public PilotService(PilotRepository pilotRepository, UserAccountRepository userRepository,
            PilotFlightSupport pilotSupport, AccessPolicy accessPolicy, AuditService auditService) {
        this.pilotRepository = pilotRepository;
        this.userRepository = userRepository;
        this.pilotSupport = pilotSupport;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public PilotResponse create(PilotRequest request) {
        checkRegistration(request.registration(), null);
        Pilot pilot = new Pilot(request.name(), request.description(), request.registration());
        UserAccount user = accessPolicy.currentUser();
        if (user.getRole() == UserRole.PILOT) {
            pilot.getManagers().add(user);
        }
        pilot = pilotRepository.save(pilot);
        auditService.record(EntityType.PILOT, pilot.getId(), "PILOT_CREATED", "Pilot profile created");
        return toResponse(pilot);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<PilotResponse> list(int page, int size, String search, String sort, String order) {
        PageParameters.pageable(page, size);
        var sortRequest = PilotListSort.parse(sort, order);
        String trimmedSearch = trimmedSearch(search);
        ZoneId zone = pilotSupport.currentZone();
        if (trimmedSearch != null) {
            return searchedList(page, size, trimmedSearch, sortRequest, zone);
        }
        if (!sortRequest.active()) {
            return defaultList(page, size, zone);
        }
        return sortedList(page, size, sortRequest, zone);
    }

    private PageResponse<PilotResponse> searchedList(int page, int size, String search,
            PilotListSort.Request sortRequest, ZoneId zone) {
        var matching = pilotRepository.findAll().stream()
            .filter(pilot -> matchesSearch(pilot, search)).toList();
        var ids = matching.stream().map(Pilot::getId).toList();
        Map<Long, Pilot> withManagers = pilotRepository.findWithManagersByIdIn(ids).stream()
            .collect(Collectors.toMap(Pilot::getId, Function.identity()));
        var totals = ids.isEmpty() ? null : pilotSupport.summarizeByPilotIds(ids);
        Map<Long, PilotListSort.Metrics> metrics = totals == null ? Map.of() : totals.stream()
            .collect(Collectors.toMap(row -> ((Number) row[0]).longValue(),
                row -> new PilotListSort.Metrics(number(row[1]), number(row[2]),
                        PilotListSort.lastFlightDate(row[3], zone))));
        var ordered = PilotListSort.sort(matching.stream()
            .map(pilot -> withManagers.getOrDefault(pilot.getId(), pilot)).toList(), metrics, sortRequest);
        int totalElements = ordered.size();
        int totalPages = (totalElements + size - 1) / size;
        long offset = (long) page * size;
        int fromIndex = offset > totalElements ? totalElements : (int) offset;
        long upper = offset + size;
        int toIndex = upper > totalElements ? totalElements : (int) upper;
        var content = ordered.subList(fromIndex, toIndex).stream()
            .map(pilot -> {
                var metric = metrics.get(pilot.getId());
                return metric == null ? PilotResponse.from(pilot, 0, 0, null)
                    : PilotResponse.from(pilot, metric.flightCount(), metric.totalDurationSeconds(),
                            metric.lastFlightDate());
            })
            .toList();
        return new PageResponse<>(content, page, size, totalElements, totalPages);
    }

    private static String trimmedSearch(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean matchesSearch(Pilot pilot, String search) {
        return containsIgnoreCase(pilot.getName(), search)
                || containsIgnoreCase(pilot.getDescription(), search)
                || containsIgnoreCase(pilot.getRegistration(), search);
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

    private PageResponse<PilotResponse> defaultList(int page, int size, ZoneId zone) {
        Pageable pageable = PageParameters.pageable(page, size);
        var pilots = pilotRepository.findAll(pageable);
        var ids = pilots.getContent().stream().map(Pilot::getId).toList();
        Map<Long, Pilot> withManagers = pilotRepository.findWithManagersByIdIn(ids).stream()
            .collect(Collectors.toMap(Pilot::getId, Function.identity()));
        var totals = ids.isEmpty() ? null : pilotSupport.summarizeByPilotIds(ids);
        return PageResponse.from(pilots.map(pilot -> withManagers.get(pilot.getId())), pilot -> {
            var row = totals == null ? null : totals.stream()
                .filter(candidate -> ((Number) candidate[0]).longValue() == pilot.getId())
                .findFirst().orElse(null);
            return row == null ? PilotResponse.from(pilot, 0, 0, null)
                : PilotResponse.from(pilot, number(row[1]), number(row[2]),
                        PilotListSort.lastFlightDate(row[3], zone));
        });
    }

    private PageResponse<PilotResponse> sortedList(int page, int size, PilotListSort.Request sortRequest,
            ZoneId zone) {
        PageParameters.pageable(page, size);
        var allPilots = pilotRepository.findAll();
        var ids = allPilots.stream().map(Pilot::getId).toList();
        Map<Long, Pilot> withManagers = pilotRepository.findWithManagersByIdIn(ids).stream()
            .collect(Collectors.toMap(Pilot::getId, Function.identity()));
        var totals = ids.isEmpty() ? null : pilotSupport.summarizeByPilotIds(ids);
        Map<Long, PilotListSort.Metrics> metrics = totals == null ? Map.of() : totals.stream()
            .collect(Collectors.toMap(row -> ((Number) row[0]).longValue(),
                row -> new PilotListSort.Metrics(number(row[1]), number(row[2]),
                        PilotListSort.lastFlightDate(row[3], zone))));
        var ordered = PilotListSort.sort(allPilots.stream()
            .map(pilot -> withManagers.getOrDefault(pilot.getId(), pilot)).toList(), metrics, sortRequest);
        int totalElements = ordered.size();
        int totalPages = (totalElements + size - 1) / size;
        long offset = (long) page * size;
        int fromIndex = offset > totalElements ? totalElements : (int) offset;
        long upper = offset + size;
        int toIndex = upper > totalElements ? totalElements : (int) upper;
        var content = ordered.subList(fromIndex, toIndex).stream()
            .map(pilot -> {
                var metric = metrics.get(pilot.getId());
                return metric == null ? PilotResponse.from(pilot, 0, 0, null)
                    : PilotResponse.from(pilot, metric.flightCount(), metric.totalDurationSeconds(),
                            metric.lastFlightDate());
            })
            .toList();
        return new PageResponse<>(content, page, size, totalElements, totalPages);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PilotResponse get(Long id) {
        return toResponse(findPilot(id));
    }

    @Transactional
    @PreAuthorize("@accessPolicy.canManagePilot(#p0)")
    public PilotResponse update(Long id, PilotRequest request) {
        Pilot pilot = findPilot(id);
        checkRegistration(request.registration(), id);
        pilot.update(request.name(), request.description(), request.registration());
        auditService.record(EntityType.PILOT, id, "PILOT_UPDATED", "Pilot profile updated");
        return toResponse(pilot);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public PilotResponse addManager(Long pilotId, Long userId) {
        Pilot pilot = findPilot(pilotId);
        UserAccount manager = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        if (manager.getRole() != UserRole.PILOT) {
            throw ApiException.badRequest("Only PILOT users can manage pilot profiles");
        }
        pilot.getManagers().add(manager);
        auditService.record(EntityType.PILOT, pilotId, "MANAGER_ADDED", "Manager " + manager.getUsername() + " added");
        return toResponse(pilot);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public PilotResponse removeManager(Long pilotId, Long userId) {
        Pilot pilot = findPilot(pilotId);
        UserAccount manager = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        pilot.getManagers().removeIf(assigned -> assigned.getId().equals(userId));
        auditService.record(EntityType.PILOT, pilotId, "MANAGER_REMOVED", "Manager " + manager.getUsername() + " removed");
        return toResponse(pilot);
    }

    PilotResponse toResponse(Pilot pilot) {
        return toResponse(pilot, pilotSupport.currentZone());
    }

    private PilotResponse toResponse(Pilot pilot, ZoneId zone) {
        var totals = pilotSupport.summarizeByPilotId(pilot.getId());
        if (totals.isEmpty()) {
            return PilotResponse.from(pilot, 0, 0, null);
        }
        var row = totals.get(0);
        return PilotResponse.from(pilot, number(row[0]), number(row[1]),
                PilotListSort.lastFlightDate(row[2], zone));
    }

    private static long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    Pilot findPilot(Long id) {
        return pilotRepository.findWithManagersById(id).orElseThrow(() -> ApiException.notFound("Pilot not found"));
    }

    Pilot findManageablePilot(Long id) {
        Pilot pilot = findPilot(id);
        if (!accessPolicy.canManagePilot(id)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Pilot management access is required");
        }
        return pilot;
    }

    private void checkRegistration(String registration, Long currentId) {
        if (registration != null && pilotRepository.existsByRegistration(registration)) {
            boolean unchanged = currentId != null && pilotRepository.findById(currentId)
                    .map(pilot -> registration.equals(pilot.getRegistration())).orElse(false);
            if (!unchanged) {
                throw ApiException.conflict("Registration is already in use");
            }
        }
    }

    @Component
    static final class PilotFlightSupport {
        private final FlightRepository flightRepository;
        private final UserPreferenceService preferenceService;

        PilotFlightSupport(FlightRepository flightRepository, UserPreferenceService preferenceService) {
            this.flightRepository = flightRepository;
            this.preferenceService = preferenceService;
        }

        List<Object[]> summarizeByPilotId(Long pilotId) {
            return flightRepository.summarizeFlightsByPilotId(pilotId);
        }

        List<Object[]> summarizeByPilotIds(Collection<Long> pilotIds) {
            return flightRepository.summarizeFlightsByPilotIds(pilotIds);
        }

        ZoneId currentZone() {
            return preferenceService.currentZone();
        }
    }
}
