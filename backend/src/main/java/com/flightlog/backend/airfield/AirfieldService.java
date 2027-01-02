package com.flightlog.backend.airfield;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserRole;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AirfieldService {
    private final AirfieldRepository airfieldRepository;
    private final AuditService auditService;
    private final PilotRepository pilotRepository;
    private final AccessPolicy accessPolicy;
    private final AirfieldListSort airfieldSort;

    public AirfieldService(AirfieldRepository airfieldRepository, AuditService auditService,
            PilotRepository pilotRepository, AccessPolicy accessPolicy, AirfieldListSort airfieldSort) {
        this.airfieldRepository = airfieldRepository;
        this.auditService = auditService;
        this.pilotRepository = pilotRepository;
        this.accessPolicy = accessPolicy;
        this.airfieldSort = airfieldSort;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public AirfieldResponse create(AirfieldRequest request) {
        UserAccount actor = accessPolicy.currentUser();
        AirfieldMetadata.Values metadata = metadata(request, false, null);
        Pilot owner = createOwner(request, actor);
        AirfieldVisibility visibility = createVisibility(request, actor);
        AirfieldMetadata.requireDomainWebsite(metadata.websiteUrl());
        Airfield airfield = airfieldRepository.save(
            new Airfield(request.name(), request.latitude(), request.longitude(), metadata));
        airfield.updatePrivacy(owner, visibility);
        auditService.record(EntityType.AIRFIELD, airfield.getId(), "AIRFIELD_CREATED", "Airfield created");
        return response(airfield);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<AirfieldResponse> list(ListQuery query) {
        Pageable pageable = PageParameters.pageable(query.page(), query.size());
        boolean sorted = AirfieldListSort.hasSortKey(query.sort(), query.order());
        UserAccount actor = accessPolicy.currentUser();
        String search = trimmedSearch(query.search());
        if (search == null) {
            if (!sorted) {
                return pageAirfields(actor, query.pilotId(), pageable);
            }
            return sortedList(matchingAirfields(actor, query.pilotId()), pageable, query.sort(), query.order());
        }
        var matching = matchingAirfields(actor, query.pilotId()).stream()
                .filter(field -> matchesSearch(field, search)).toList();
        return sortedList(matching, pageable, query.sort(), query.order());
    }

    private static String trimmedSearch(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean matchesSearch(Airfield airfield, String search) {
        return containsIgnoreCase(airfield.getName(), search)
                || containsIgnoreCase(airfield.getMadbId(), search);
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

    public record ListQuery(int page, int size, Long pilotId, String search, String sort, String order) {
    }

    private PageResponse<AirfieldResponse> pageAirfields(UserAccount actor, Long pilotId, Pageable pageable) {
        var page = visiblePage(actor, pilotId, pageable);
        var metrics = airfieldSort.metricsByIds(page.content().stream().map(Airfield::getId).toList());
        return new PageResponse<>(page.content().stream()
                .map(airfield -> AirfieldResponse.from(airfield, accessPolicy.canManageAirfield(airfield),
                        metrics.getOrDefault(airfield.getId(), AirfieldListSort.emptyMetrics())))
                .toList(), page.page(), page.size(), page.totalElements(), page.totalPages());
    }

    private PageResponse<Airfield> visiblePage(UserAccount actor, Long pilotId, Pageable pageable) {
        if (actor.getRole() == UserRole.ADMIN) {
            return PageResponse.from(airfieldRepository.findAll(pageable), airfield -> airfield);
        }
        if (actor.getRole() != UserRole.PILOT) {
            return PageResponse.from(airfieldRepository.findByVisibility(AirfieldVisibility.PUBLIC, pageable),
                    airfield -> airfield);
        }
        if (pilotId != null && accessPolicy.canManagePilot(pilotId)) {
            return PageResponse.from(airfieldRepository.findVisibleToProfiles(
                    AirfieldVisibility.PUBLIC, List.of(pilotId), pageable), airfield -> airfield);
        }
        var managed = managedPilotIds(actor);
        return PageResponse.from(managed.isEmpty()
                ? airfieldRepository.findByVisibility(AirfieldVisibility.PUBLIC, pageable)
                : airfieldRepository.findVisibleToProfiles(AirfieldVisibility.PUBLIC, managed, pageable),
                airfield -> airfield);
    }

    private List<Airfield> matchingAirfields(UserAccount actor, Long pilotId) {
        if (actor.getRole() == UserRole.ADMIN) {
            return airfieldRepository.findAll();
        }
        if (actor.getRole() != UserRole.PILOT) {
            return airfieldRepository.findByVisibility(AirfieldVisibility.PUBLIC);
        }
        if (pilotId != null && accessPolicy.canManagePilot(pilotId)) {
            return airfieldRepository.findVisibleToProfilesList(AirfieldVisibility.PUBLIC, List.of(pilotId));
        }
        var managed = managedPilotIds(actor);
        return managed.isEmpty()
                ? airfieldRepository.findByVisibility(AirfieldVisibility.PUBLIC)
                : airfieldRepository.findVisibleToProfilesList(AirfieldVisibility.PUBLIC, managed);
    }

    private List<Long> managedPilotIds(UserAccount actor) {
        return pilotRepository.findManagedByManagerId(actor.getId()).stream().map(Pilot::getId).toList();
    }

    private PageResponse<AirfieldResponse> sortedList(List<Airfield> matching, Pageable pageable,
            String sort, String order) {
        var sortRequest = AirfieldListSort.parse(sort, order);
        var metrics = airfieldSort.metricsByIds(matching.stream().map(Airfield::getId).toList());
        var ordered = AirfieldListSort.sort(matching, metrics, sortRequest);
        int totalElements = ordered.size();
        int size = pageable.getPageSize();
        int totalPages = (totalElements + size - 1) / size;
        long offset = (long) pageable.getPageNumber() * size;
        int fromIndex = offset > totalElements ? totalElements : (int) offset;
        long upper = offset + size;
        int toIndex = upper > totalElements ? totalElements : (int) upper;
        var content = ordered.subList(fromIndex, toIndex).stream()
                .map(airfield -> AirfieldResponse.from(airfield, accessPolicy.canManageAirfield(airfield),
                        metrics.getOrDefault(airfield.getId(), AirfieldListSort.emptyMetrics())))
                .toList();
        return new PageResponse<>(content, pageable.getPageNumber(), size, totalElements, totalPages);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public AirfieldResponse get(Long id) {
        Airfield airfield = findAirfield(id);
        requireRead(airfield);
        return response(airfield);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public AirfieldResponse update(Long id, AirfieldRequest request) {
        Airfield airfield = findAirfield(id);
        requireRead(airfield);
        if (!accessPolicy.canManageAirfield(airfield)) {
            throw new AccessDeniedException("Airfield management access is required");
        }

        UserAccount actor = accessPolicy.currentUser();
        Pilot owner = updatedOwner(request, actor, airfield);
        AirfieldVisibility visibility = updatedVisibility(request, airfield);
        if (airfield.getAeroclub() != null && visibility == AirfieldVisibility.PRIVATE) {
            throw ApiException.badRequest("Aeroclub-linked airfields must be public");
        }
        AirfieldMetadata.Values metadata = metadata(request, true, airfield);
        airfield.update(request.name(), request.latitude(), request.longitude(), metadata);
        airfield.updatePrivacy(owner, visibility);
        auditService.record(EntityType.AIRFIELD, id, "AIRFIELD_UPDATED", "Airfield updated");
        return response(airfield);
    }

    private AirfieldResponse response(Airfield airfield) {
        return AirfieldResponse.from(airfield, accessPolicy.canManageAirfield(airfield),
                airfieldSort.metricsById(airfield.getId()));
    }

    private Pilot createOwner(AirfieldRequest request, UserAccount actor) {
        if (actor.getRole() == UserRole.ADMIN) {
            return createAdminOwner(request);
        }
        if (actor.getRole() != UserRole.PILOT) {
            throw new AccessDeniedException("A managed pilot profile must own a new airfield");
        }
        return createPilotOwner(request);
    }

    private Pilot createAdminOwner(AirfieldRequest request) {
        if (!request.ownerPilotIdPresent() || request.ownerPilotId() == null) {
            return null;
        }
        return findOwner(request.ownerPilotId());
    }

    private Pilot createPilotOwner(AirfieldRequest request) {
        if (!request.ownerPilotIdPresent() || request.ownerPilotId() == null) {
            throw new AccessDeniedException("A managed pilot profile must own a new airfield");
        }
        if (!accessPolicy.canManagePilot(request.ownerPilotId())) {
            throw new AccessDeniedException("The selected pilot profile is not managed by the current user");
        }
        return findOwner(request.ownerPilotId());
    }

    private AirfieldVisibility createVisibility(AirfieldRequest request, UserAccount actor) {
        if (request.visibilityPresent() && request.visibility() == null) {
            throw com.flightlog.backend.common.web.ApiException.badRequest("visibility must not be null");
        }
        if (request.visibilityPresent()) {
            return request.visibility();
        }
        return actor.getRole() == UserRole.ADMIN ? AirfieldVisibility.PUBLIC : AirfieldVisibility.PRIVATE;
    }

    private Pilot updatedOwner(AirfieldRequest request, UserAccount actor, Airfield airfield) {
        Long oldOwnerId = airfield.getOwnerPilot() == null ? null : airfield.getOwnerPilot().getId();
        if (!request.ownerPilotIdPresent()) {
            return airfield.getOwnerPilot();
        }
        if (actor.getRole() != UserRole.ADMIN) {
            if (!java.util.Objects.equals(request.ownerPilotId(), oldOwnerId)) {
                throw new AccessDeniedException("Pilot managers cannot change airfield ownership");
            }
            return airfield.getOwnerPilot();
        }
        return request.ownerPilotId() == null ? null : findOwner(request.ownerPilotId());
    }

    private AirfieldVisibility updatedVisibility(AirfieldRequest request, Airfield airfield) {
        if (!request.visibilityPresent()) {
            return airfield.getVisibility();
        }
        if (request.visibility() == null) {
            throw com.flightlog.backend.common.web.ApiException.badRequest("visibility must not be null");
        }
        return request.visibility();
    }

    private Pilot findOwner(Long id) {
        return pilotRepository.findById(id).orElseThrow(
                () -> com.flightlog.backend.common.web.ApiException.badRequest("Owner pilot profile not found"));
    }

    private void requireRead(Airfield airfield) {
        if (!accessPolicy.canReadAirfield(airfield)) {
            throw com.flightlog.backend.common.web.ApiException.notFound("Airfield not found");
        }
    }

    private Airfield findAirfield(Long id) {
        return airfieldRepository.findById(id).orElseThrow(() -> ApiException.notFound("Airfield not found"));
    }

    private AirfieldMetadata.Values metadata(AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        return new AirfieldMetadata.Values(
                elevation(request, preserveOmitted, existing),
                types(request, preserveOmitted, existing),
                website(request, preserveOmitted, existing),
                madbId(request, preserveOmitted, existing));
    }

    private Double elevation(AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        if (request.elevationMetersPresent()) {
            return AirfieldMetadata.validateElevation(request.elevationMeters());
        }
        return preserveOmitted ? existing.getElevationMeters() : null;
    }

    private java.util.Set<AirfieldType> types(
            AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        if (request.typesPresent()) {
            return AirfieldMetadata.normalizeTypes(request.types());
        }
        return preserveOmitted ? existing.getTypes() : java.util.Set.of();
    }

    private String website(AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        if (request.websiteUrlPresent()) {
            return preserveOmitted
                    ? AirfieldMetadata.normalizeAirfieldWebsiteUrl(request.websiteUrl())
                    : AirfieldMetadata.normalizeWebsiteUrl(request.websiteUrl());
        }
        return preserveOmitted ? existing.getWebsiteUrl() : null;
    }

    private String madbId(AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        if (request.madbIdPresent()) {
            return AirfieldMetadata.normalizeMadbId(request.madbId());
        }
        return preserveOmitted ? existing.getMadbId() : null;
    }
}
