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

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 254, unique = true)
    private String email;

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
        this(username, username, null, passwordHash, role);
    }

    public UserAccount(String username, String name, String email, String passwordHash, UserRole role) {
        this.username = username;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        invalidateSessions();
    }

    public String getUsername() {
        return username;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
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

    public void restoreIdentity(String username, String name, String email, String passwordHash, UserRole role) {
        this.username = username;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public void setRole(UserRole role) {
        this.role = role;
    }
}