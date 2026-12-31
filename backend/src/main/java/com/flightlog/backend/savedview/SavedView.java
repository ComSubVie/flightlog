package com.flightlog.backend.savedview;

import com.flightlog.backend.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "saved_views", uniqueConstraints = @UniqueConstraint(name = "uk_saved_views_transfer_key",
        columnNames = "transfer_key"))
public class SavedView extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SavedViewKind kind;

    @Column(nullable = false, length = SavedViewFilters.NAME_MAX_LENGTH)
    private String name;

    @Column(nullable = false, columnDefinition = "text")
    private String filters;

    protected SavedView() {
    }

    public SavedView(Long userId, SavedViewKind kind, String name, String filters) {
        this.userId = userId;
        this.kind = kind;
        this.name = name;
        this.filters = filters;
    }

    public Long getUserId() {
        return userId;
    }

    public SavedViewKind getKind() {
        return kind;
    }

    public String getName() {
        return name;
    }

    public String getFilters() {
        return filters;
    }
}
