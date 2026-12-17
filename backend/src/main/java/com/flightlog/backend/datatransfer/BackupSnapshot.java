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
import java.util.List;

record BackupSnapshot(
        List<UserAccount> users,
        List<Pilot> pilots,
        List<AircraftModel> models,
        List<Battery> batteries,
        List<Airfield> airfields,
        List<Flight> flights,
        List<Charge> charges,
        List<MaintenanceEntry> maintenanceEntries,
        List<ModelImage> modelImages,
        List<PilotImage> pilotImages,
        List<Comment> comments,
        List<AuditEntry> auditEntries,
        List<BackupRetainedTargetSnapshot> retainedTargets) {
}
