package com.flightlog.backend.datatransfer;

import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.comment.Comment;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotImage;
import com.flightlog.backend.user.UserAccount;
import java.util.HashMap;
import java.util.Map;

final class BackupMergeApplyState {
    private final Map<String, UserAccount> users;
    private final Map<String, Pilot> pilots;
    private final Map<String, AircraftModel> models;
    private final Map<String, Battery> batteries;
    private final Map<String, Airfield> airfields;
    private final Map<String, Flight> flights;
    private final Map<String, Charge> charges;
    private final Map<String, MaintenanceEntry> maintenance;
    private final Map<String, ModelImage> images;
    private final Map<String, PilotImage> pilotImages;
    private final Map<String, Comment> comments;
    private final Map<String, AuditEntry> audits;

    BackupMergeApplyState(BackupMergeState source) {
        users = new HashMap<>(source.users());
        pilots = new HashMap<>(source.pilots());
        models = new HashMap<>(source.models());
        batteries = new HashMap<>(source.batteries());
        airfields = new HashMap<>(source.airfields());
        flights = new HashMap<>(source.flights());
        charges = new HashMap<>(source.charges());
        maintenance = new HashMap<>(source.maintenance());
        images = new HashMap<>(source.images());
        pilotImages = new HashMap<>(source.pilotImages());
        comments = new HashMap<>(source.comments());
        audits = new HashMap<>(source.audits());
    }

    Map<String, UserAccount> users() {
        return users;
    }

    Map<String, Pilot> pilots() {
        return pilots;
    }

    Map<String, AircraftModel> models() {
        return models;
    }

    Map<String, Battery> batteries() {
        return batteries;
    }

    Map<String, Airfield> airfields() {
        return airfields;
    }

    Map<String, Flight> flights() {
        return flights;
    }

    Map<String, Charge> charges() {
        return charges;
    }

    Map<String, MaintenanceEntry> maintenance() {
        return maintenance;
    }

    Map<String, ModelImage> images() {
        return images;
    }

    Map<String, PilotImage> pilotImages() {
        return pilotImages;
    }

    Map<String, Comment> comments() {
        return comments;
    }

    Map<String, AuditEntry> audits() {
        return audits;
    }
}
