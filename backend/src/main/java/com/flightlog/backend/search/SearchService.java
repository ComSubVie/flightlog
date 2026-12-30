package com.flightlog.backend.search;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.airfield.AirfieldVisibility;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserRole;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SearchService {
    private final SearchGroups groups;

    public SearchService(SearchGroups groups) {
        this.groups = groups;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public SearchResponse search(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            throw ApiException.badRequest("q must not be blank", "q", "q must not be blank");
        }
        return new SearchResponse(query, groups.pilots(query), groups.models(query), groups.airfields(query),
                groups.flights(query), groups.batteries(query));
    }

    @Component
    static final class SearchGroups {
        private static final int LIMIT = 10;

        private final SearchSource source;
        private final AccessPolicy accessPolicy;

        SearchGroups(SearchSource source, AccessPolicy accessPolicy) {
            this.source = source;
            this.accessPolicy = accessPolicy;
        }

        List<SearchResultResponse> pilots(String query) {
            return source.pilots().stream()
                    .filter(pilot -> containsAny(query, pilot.getName(), pilot.getDescription(),
                            pilot.getRegistration()))
                    .sorted(Comparator.comparing(Pilot::getName, String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(Pilot::getId))
                    .limit(LIMIT)
                    .map(pilot -> new SearchResultResponse(pilot.getId(), pilot.getName(),
                            pilot.getRegistration() == null ? "" : pilot.getRegistration()))
                    .toList();
        }

        List<SearchResultResponse> models(String query) {
            return source.models().stream()
                    .filter(model -> containsIgnoreCase(model.getName(), query))
                    .sorted(Comparator.comparing(AircraftModel::getName, String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(AircraftModel::getId))
                    .limit(LIMIT)
                    .map(model -> new SearchResultResponse(model.getId(), model.getName(),
                            joinedPilotNames(model.getPilots())))
                    .toList();
        }

        List<SearchResultResponse> airfields(String query) {
            return source.readableAirfields(accessPolicy).stream()
                    .filter(field -> containsAny(query, field.getName(), field.getMadbId()))
                    .sorted(Comparator.comparing(Airfield::getName, String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(Airfield::getId))
                    .limit(LIMIT)
                    .map(field -> new SearchResultResponse(field.getId(), field.getName(),
                            field.getLatitude() + ", " + field.getLongitude()))
                    .toList();
        }

        List<SearchResultResponse> flights(String query) {
            List<Long> readableAirfieldIds = source.readableAirfields(accessPolicy).stream()
                    .map(Airfield::getId).toList();
            return source.flights().stream()
                    .filter(flight -> matchesFlight(flight, query, readableAirfieldIds))
                    .sorted(Comparator.comparing(Flight::getTakeoffAt, Comparator.reverseOrder())
                            .thenComparing(Flight::getId))
                    .limit(LIMIT)
                    .map(flight -> new SearchResultResponse(flight.getId(),
                            flight.getPilot().getName() + " · " + flight.getModel().getName(),
                            flightContext(flight)))
                    .toList();
        }

        List<SearchResultResponse> batteries(String query) {
            return source.batteries().stream()
                    .filter(battery -> containsIgnoreCase(battery.getName(), query))
                    .sorted(Comparator.comparing(Battery::getName, String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(Battery::getId))
                    .limit(LIMIT)
                    .map(battery -> new SearchResultResponse(battery.getId(), battery.getName(),
                            joinedPilotNames(battery.getPilots()) + " · " + battery.getStatus().name()))
                    .toList();
        }

        private static boolean matchesFlight(Flight flight, String query, List<Long> readableAirfieldIds) {
            return containsAny(query, flight.getEvent(), flight.getWeather(), flight.getPilot().getName(),
                    flight.getModel().getName())
                    || readableAirfieldMatches(flight, query, readableAirfieldIds)
                    || flight.getBatteries().stream()
                            .anyMatch(battery -> containsIgnoreCase(battery.getName(), query));
        }

        private static boolean readableAirfieldMatches(Flight flight, String query,
                List<Long> readableAirfieldIds) {
            Airfield airfield = flight.getAirfield();
            return readableAirfieldIds.contains(airfield.getId())
                    && containsIgnoreCase(airfield.getName(), query);
        }

        private static String flightContext(Flight flight) {
            String event = flight.getEvent();
            return event == null || event.isBlank() ? flight.getTakeoffAt().toString() : event;
        }

        private static String joinedPilotNames(Collection<Pilot> pilots) {
            var names = pilots.stream().map(Pilot::getName)
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
            return String.join(", ", names);
        }

        private static boolean containsAny(String query, String... values) {
            for (String value : values) {
                if (containsIgnoreCase(value, query)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean containsIgnoreCase(String value, String query) {
            if (value == null) {
                return false;
            }
            int maximum = value.length() - query.length();
            for (int index = 0; index <= maximum; index++) {
                if (value.regionMatches(true, index, query, 0, query.length())) {
                    return true;
                }
            }
            return false;
        }
    }

    @Component
    static final class SearchSource {
        private final PilotRepository pilotRepository;
        private final AircraftModelRepository modelRepository;
        private final AirfieldRepository airfieldRepository;
        private final BatteryRepository batteryRepository;
        private final FlightRepository flightRepository;

        SearchSource(PilotRepository pilotRepository, AircraftModelRepository modelRepository,
                AirfieldRepository airfieldRepository, BatteryRepository batteryRepository,
                FlightRepository flightRepository) {
            this.pilotRepository = pilotRepository;
            this.modelRepository = modelRepository;
            this.airfieldRepository = airfieldRepository;
            this.batteryRepository = batteryRepository;
            this.flightRepository = flightRepository;
        }

        List<Pilot> pilots() {
            return pilotRepository.findAll();
        }

        List<AircraftModel> models() {
            return modelRepository.findAllOrderedWithPilots();
        }

        List<Battery> batteries() {
            return batteryRepository.findAllWithPilots();
        }

        List<Airfield> readableAirfields(AccessPolicy accessPolicy) {
            UserAccount actor = accessPolicy.currentUser();
            if (actor == null) {
                return List.of();
            }
            if (actor.getRole() == UserRole.ADMIN) {
                return airfieldRepository.findAll();
            }
            if (actor.getRole() != UserRole.PILOT) {
                return airfieldRepository.findByVisibility(AirfieldVisibility.PUBLIC);
            }
            var managed = pilotRepository.findManagedByManagerId(actor.getId()).stream()
                    .map(Pilot::getId).toList();
            return managed.isEmpty()
                    ? airfieldRepository.findByVisibility(AirfieldVisibility.PUBLIC)
                    : airfieldRepository.findVisibleToProfilesList(AirfieldVisibility.PUBLIC, managed);
        }

        List<Flight> flights() {
            List<Long> ids = flightRepository.findAll().stream().map(Flight::getId).toList();
            return ids.isEmpty() ? List.of() : flightRepository.findWithAssociationsByIdIn(ids);
        }
    }
}
