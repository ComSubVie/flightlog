package com.flightlog.backend.preference;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserPreferenceService {
    public static final int TIMEZONE_MAX_LENGTH = 64;
    public static final String TIMEZONE_ERROR = "Timezone must be a valid IANA timezone";
    private static final ThemePreference DEFAULT_THEME = ThemePreference.SYSTEM;
    private static final String DEFAULT_TIMEZONE = "UTC";
    private static final Set<String> AVAILABLE_ZONES = ZoneId.getAvailableZoneIds();

    private final UserPreferenceRepository preferenceRepository;
    private final AccessPolicy accessPolicy;

    public UserPreferenceService(UserPreferenceRepository preferenceRepository, AccessPolicy accessPolicy) {
        this.preferenceRepository = preferenceRepository;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public UserPreferencesResponse current() {
        return preferencesFor(requiredUserId());
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public UserPreferencesResponse update(UserPreferencesRequest request) {
        ThemePreference theme = request.theme();
        if (theme == null) {
            throw ApiException.badRequest("Request validation failed", "theme", "must not be null");
        }
        String timezone = validateTimezone(request.timezone());
        Long userId = requiredUserId();
        UserPreference preference = preferenceRepository.findByUserId(userId).orElse(null);
        if (preference == null) {
            preference = preferenceRepository.save(new UserPreference(userId, theme, timezone));
        } else {
            preference.update(theme, timezone);
        }
        return new UserPreferencesResponse(preference.getTheme(), preference.getTimezone());
    }

    public ZoneId currentZone() {
        UserAccount user = accessPolicy.currentUser();
        if (user == null) {
            return ZoneOffset.UTC;
        }
        return ZoneId.of(timezoneFor(user.getId()));
    }

    private String timezoneFor(Long userId) {
        return preferenceRepository.findByUserId(userId)
                .map(UserPreference::getTimezone).orElse(DEFAULT_TIMEZONE);
    }

    private UserPreferencesResponse preferencesFor(Long userId) {
        return preferenceRepository.findByUserId(userId)
                .map(preference -> new UserPreferencesResponse(preference.getTheme(), preference.getTimezone()))
                .orElse(new UserPreferencesResponse(DEFAULT_THEME, DEFAULT_TIMEZONE));
    }

    private Long requiredUserId() {
        UserAccount user = accessPolicy.currentUser();
        if (user == null) {
            throw ApiException.badRequest("Missing or invalid credentials");
        }
        return user.getId();
    }

    private static String validateTimezone(String raw) {
        if (raw == null) {
            throw invalidTimezone();
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > TIMEZONE_MAX_LENGTH
                || !AVAILABLE_ZONES.contains(trimmed)) {
            throw invalidTimezone();
        }
        return trimmed;
    }

    private static ApiException invalidTimezone() {
        return ApiException.badRequest(TIMEZONE_ERROR, "timezone", TIMEZONE_ERROR);
    }
}
