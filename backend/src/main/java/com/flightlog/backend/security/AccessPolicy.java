package com.flightlog.backend.security;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserRole;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component("accessPolicy")
public class AccessPolicy {
    private final PilotRepository pilotRepository;

    public AccessPolicy(PilotRepository pilotRepository) {
        this.pilotRepository = pilotRepository;
    }

    public boolean canManagePilot(Long pilotId) {
        UserAccount user = currentUser();
        return user != null && (user.getRole() == UserRole.ADMIN
                || pilotRepository.findWithManagersById(pilotId)
                        .map(pilot -> pilot.getManagers().stream().anyMatch(manager -> manager.getId().equals(user.getId())))
                        .orElse(false));
    }

    public void requirePilotManager(Long pilotId) {
        if (!canManagePilot(pilotId)) {
            throw new org.springframework.security.access.AccessDeniedException("Pilot management access is required");
        }
    }

    public boolean canReadAirfield(Airfield airfield) {
        UserAccount user = currentUser();
        if (user == null) {
            return false;
        }
        return isAdmin(user) || isPublicAirfield(airfield)
                || isCurrentPilotOwnerManager(user, airfield) || isCurrentSharedPilotManager(user, airfield);
    }

    public boolean canUseAirfieldForPilot(Airfield airfield, Long pilotId) {
        UserAccount user = currentUser();
        if (user == null) {
            return false;
        }
        if (isAdmin(user) || isPublicAirfield(airfield)) {
            return true;
        }
        return user.getRole() == UserRole.PILOT && canManagePilot(pilotId)
                && (isOwnerPilot(airfield, pilotId) || airfield.sharesWith(pilotId));
    }

    public boolean canManageAirfield(Airfield airfield) {
        UserAccount user = currentUser();
        return user != null && (user.getRole() == UserRole.ADMIN
                || isCurrentPilotOwnerManager(user, airfield));
    }

    public UserAccount currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof UserAccount user)) {
            return null;
        }
        return user;
    }

    private boolean isPublicAirfield(Airfield airfield) {
        return airfield.getVisibility() == com.flightlog.backend.airfield.AirfieldVisibility.PUBLIC;
    }

    private boolean isCurrentPilotOwnerManager(UserAccount user, Airfield airfield) {
        return user.getRole() == UserRole.PILOT && airfield.getOwnerPilot() != null
                && canManagePilot(airfield.getOwnerPilot().getId());
    }

    private boolean isCurrentSharedPilotManager(UserAccount user, Airfield airfield) {
        return user.getRole() == UserRole.PILOT
                && airfield.getSharedPilots().stream().anyMatch(pilot -> canManagePilot(pilot.getId()));
    }

    private boolean isAdmin(UserAccount user) {
        return user.getRole() == UserRole.ADMIN;
    }

    private boolean isOwnerPilot(Airfield airfield, Long pilotId) {
        return airfield.getOwnerPilot() != null && airfield.getOwnerPilot().getId().equals(pilotId);
    }
}