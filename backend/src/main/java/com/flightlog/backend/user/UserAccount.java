package com.flightlog.backend.user;

import com.flightlog.backend.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;

@Entity
@Table(name = "users", uniqueConstraints = @UniqueConstraint(name = "uk_users_transfer_key",
        columnNames = "transfer_key"))
public class UserAccount extends BaseEntity {
    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private UserRole role;

    @Column(name = "session_epoch", nullable = false)
    private long sessionEpoch;

    protected UserAccount() {
    }

    public UserAccount(String username, String passwordHash, UserRole role) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public long getSessionEpoch() {
        return sessionEpoch;
    }

    public void invalidateSessions() {
        long next = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        sessionEpoch = next == 0 ? 1 : next;
    }

    public void updateLegacyIdentity(String username, String passwordHash, UserRole role) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public void restoreIdentity(String username, String passwordHash, UserRole role) {
        updateLegacyIdentity(username, passwordHash, role);
    }

    public void setRole(UserRole role) {
        this.role = role;
    }
}