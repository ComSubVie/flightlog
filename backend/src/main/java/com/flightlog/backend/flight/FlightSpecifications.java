package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.domain.Specification;

public final class FlightSpecifications {
    private FlightSpecifications() {
    }

    public static Specification<Flight> from(FlightListParameters filters) {
        if (filters.getFromDate() != null && filters.getToDate() != null
                && filters.getFromDate().isAfter(filters.getToDate())) {
            throw ApiException.badRequest("fromDate must not be after toDate");
        }
        List<Optional<Specification<Flight>>> specifications = List.of(
                association("pilot", filters.getPilotId()),
                association("model", filters.getModelId()),
                association("airfield", filters.getAirfieldId()),
                battery(filters.getBatteryId()),
                fromDate(filters.getFromDate()),
                toDate(filters.getToDate()));
        return Specification.allOf(specifications.stream().flatMap(Optional::stream).toList());
    }

    private static Optional<Specification<Flight>> association(String name, Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.of((root, query, builder) -> builder.equal(root.get(name).get("id"), id));
    }

    private static Optional<Specification<Flight>> battery(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.of((root, query, builder) -> {
            query.distinct(true);
            return builder.equal(root.join("batteries").get("id"), id);
        });
    }

    private static Optional<Specification<Flight>> fromDate(java.time.LocalDate date) {
        if (date == null) {
            return Optional.empty();
        }
        return Optional.of((root, query, builder) -> builder.greaterThanOrEqualTo(root.get("takeoffAt"),
                date.atStartOfDay().toInstant(ZoneOffset.UTC)));
    }

    private static Optional<Specification<Flight>> toDate(java.time.LocalDate date) {
        if (date == null) {
            return Optional.empty();
        }
        return Optional.of((root, query, builder) -> builder.lessThan(root.get("takeoffAt"),
                date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)));
    }
}