package com.flightlog.backend.preference;

import com.flightlog.backend.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "user_preferences", uniqueConstraints = @UniqueConstraint(name = "uk_user_preferences_transfer_key",
        columnNames = "transfer_key"))
public class UserPreference extends BaseEntity {
    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ThemePreference theme;

    @Column(nullable = false, length = UserPreferenceService.TIMEZONE_MAX_LENGTH)
    private String timezone;

    protected UserPreference() {
    }

    public UserPreference(Long userId, ThemePreference theme, String timezone) {
        this.userId = userId;
        this.theme = theme;
        this.timezone = timezone;
    }

    public Long getUserId() {
        return userId;
    }

    public ThemePreference getTheme() {
        return theme;
    }

    public String getTimezone() {
        return timezone;
    }

    public void update(ThemePreference nextTheme, String nextTimezone) {
        this.theme = nextTheme;
        this.timezone = nextTimezone;
    }
}
