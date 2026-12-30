package com.flightlog.backend.flight;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.security.AccessPolicy;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlightDayService {
    private static final Comparator<FlightDayResponse> GROUP_ORDER = Comparator
            .comparing(FlightDayResponse::date).reversed()
            .thenComparing(response -> response.airfieldId() == null)
            .thenComparing(FlightDayResponse::airfieldName,
                    Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(FlightDayResponse::airfieldId, Comparator.nullsLast(Long::compareTo));

    private final FlightRepository flightRepository;
    private final FlightResourceLookup resourceLookup;
    private final AccessPolicy accessPolicy;

    public FlightDayService(FlightRepository flightRepository, FlightResourceLookup resourceLookup,
            AccessPolicy accessPolicy) {
        this.flightRepository = flightRepository;
        this.resourceLookup = resourceLookup;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<FlightDayResponse> list(FlightListParameters filters, int page, int size) {
        Pageable pageable = PageParameters.pageable(page, size);
        Specification<Flight> specification = FlightSpecifications.from(filters);
        if (filters.getAirfieldId() != null
                && !resourceLookup.canReadAirfield(filters.getAirfieldId(), accessPolicy)) {
            return emptyPage(pageable);
        }
        List<Flight> matching = flightRepository.findAll(specification);
        if (matching.isEmpty()) {
            return emptyPage(pageable);
        }
        List<Long> ids = matching.stream().map(Flight::getId).distinct().toList();
        Map<Long, Flight> withAssociations = flightRepository.findWithAssociationsByIdIn(ids).stream()
                .collect(Collectors.toMap(Flight::getId, Function.identity(), (first, second) -> first));
        List<FlightDayResponse> groups = groups(ids.stream().map(withAssociations::get)
                .filter(Objects::nonNull).toList());
        int totalElements = groups.size();
        int pageSize = pageable.getPageSize();
        int totalPages = (totalElements + pageSize - 1) / pageSize;
        long offset = (long) pageable.getPageNumber() * pageSize;
        int fromIndex = offset > totalElements ? totalElements : (int) offset;
        long upper = offset + pageSize;
        int toIndex = upper > totalElements ? totalElements : (int) upper;
        return new PageResponse<>(groups.subList(fromIndex, toIndex), pageable.getPageNumber(), pageSize,
                totalElements, totalPages);
    }

    private PageResponse<FlightDayResponse> emptyPage(Pageable pageable) {
        return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
    }

    private List<FlightDayResponse> groups(List<Flight> flights) {
        Map<GroupKey, GroupAccumulator> accumulators = new HashMap<>();
        Map<Long, Boolean> readability = new HashMap<>();
        for (Flight flight : flights) {
            Airfield airfield = flight.getAirfield();
            boolean readable = readability.computeIfAbsent(airfield.getId(),
                    id -> accessPolicy.canReadAirfield(airfield));
            LocalDate date = flight.getTakeoffAt().atZone(ZoneOffset.UTC).toLocalDate();
            GroupKey key = new GroupKey(date, readable ? airfield.getId() : null);
            GroupAccumulator accumulator = accumulators.computeIfAbsent(key,
                    ignored -> new GroupAccumulator(date, readable ? airfield.getId() : null,
                            readable ? airfield.getName() : null));
            accumulator.add(flight);
        }
        List<FlightDayResponse> responses = new ArrayList<>();
        accumulators.values().forEach(accumulator -> responses.add(accumulator.response()));
        responses.sort(GROUP_ORDER);
        return responses;
    }

    private record GroupKey(LocalDate date, Long airfieldId) {
    }

    private static final class GroupAccumulator {
        private final LocalDate date;
        private final Long airfieldId;
        private final String airfieldName;
        private long flightCount;
        private long totalDurationSeconds;
        private Instant firstTakeoffAt;
        private Instant lastLandingAt;

        private GroupAccumulator(LocalDate date, Long airfieldId, String airfieldName) {
            this.date = date;
            this.airfieldId = airfieldId;
            this.airfieldName = airfieldName;
        }

        private void add(Flight flight) {
            Instant takeoffAt = flight.getTakeoffAt();
            Instant landingAt = takeoffAt.plusSeconds(flight.getDurationSeconds().longValue());
            flightCount++;
            totalDurationSeconds += flight.getDurationSeconds().longValue();
            if (firstTakeoffAt == null || takeoffAt.isBefore(firstTakeoffAt)) {
                firstTakeoffAt = takeoffAt;
            }
            if (lastLandingAt == null || landingAt.isAfter(lastLandingAt)) {
                lastLandingAt = landingAt;
            }
        }

        private FlightDayResponse response() {
            return new FlightDayResponse(date, airfieldId, airfieldName, flightCount, totalDurationSeconds,
                    firstTakeoffAt, lastLandingAt);
        }
    }
}
