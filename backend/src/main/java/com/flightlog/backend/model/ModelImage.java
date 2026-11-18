package com.flightlog.backend.model;

import com.flightlog.backend.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "model_images", uniqueConstraints = @UniqueConstraint(name = "uk_model_images_transfer_key",
        columnNames = "transfer_key"))
public class ModelImage extends BaseEntity {
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "model_id", nullable = false, unique = true)
    private AircraftModel model;

    @Lob
    @Column(nullable = false)
    private byte[] content;

    protected ModelImage() {
    }

    public ModelImage(AircraftModel model, byte[] content) {
        this.model = model;
        this.content = content;
    }

    public AircraftModel getModel() {
        return model;
    }

    public byte[] getContent() {
        return content;
    }

    public void setContent(byte[] content) {
        this.content = content;
    }

    public void setModel(AircraftModel model) {
        this.model = model;
    }
}
