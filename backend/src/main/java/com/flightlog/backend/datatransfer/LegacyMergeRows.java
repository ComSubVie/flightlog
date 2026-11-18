package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import java.util.HashMap;
import java.util.Map;

public record LegacyMergeRows(Map<String, UserAccount> users, Map<String, Pilot> pilots,
        Map<String, AircraftModel> models, Map<String, Battery> batteries,
        Map<String, Airfield> airfields, Map<String, Flight> flights) {
    public static LegacyMergeRows from(LegacyMergeState.Snapshot state) {
        return new LegacyMergeRows(new HashMap<>(state.users()), new HashMap<>(state.pilots()),
                new HashMap<>(state.models()), new HashMap<>(state.batteries()),
                new HashMap<>(state.airfields()), new HashMap<>(state.flights()));
    }
}
