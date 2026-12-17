package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.audit.AuditEntry;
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
import java.util.Map;

record BackupMergeState(BackupDocument document, Map<String, UserAccount> users, Map<String, Pilot> pilots,
        Map<String, AircraftModel> models, Map<String, Battery> batteries, Map<String, Airfield> airfields,
        Map<String, Flight> flights, Map<String, Charge> charges, Map<String, MaintenanceEntry> maintenance,
        Map<String, ModelImage> images, Map<String, PilotImage> pilotImages, Map<String, Comment> comments,
        Map<String, AuditEntry> audits) {
}
