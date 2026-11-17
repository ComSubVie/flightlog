package com.flightlog.backend.pilot;

import com.flightlog.backend.common.persistence.BaseEntity;
import com.flightlog.backend.user.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "pilots", uniqueConstraints = @UniqueConstraint(name = "uk_pilots_transfer_key",
        columnNames = "transfer_key"))
public class Pilot extends BaseEntity {
    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 2000)
    private String description;

    @Column(unique = true, length = 40)
    private String registration;

    @ManyToMany
    @JoinTable(name = "pilot_managers", joinColumns = @JoinColumn(name = "pilot_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<UserAccount> managers = new HashSet<>();

    protected Pilot() {
    }

    public Pilot(String name, String description, String registration) {
        this.name = name;
        this.description = description;
        this.registration = registration;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getRegistration() {
        return registration;
    }

    public Set<UserAccount> getManagers() {
        return managers;
    }

    public void update(String name, String description, String registration) {
        this.name = name;
        this.description = description;
        this.registration = registration;
    }
}