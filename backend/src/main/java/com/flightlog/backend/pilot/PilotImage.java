package com.flightlog.backend.pilot;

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
@Table(name = "pilot_images", uniqueConstraints = @UniqueConstraint(name = "uk_pilot_images_transfer_key",
        columnNames = "transfer_key"))
public class PilotImage extends BaseEntity {
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pilot_id", nullable = false, unique = true)
    private Pilot pilot;

    @Lob
    @Column(nullable = false)
    private byte[] content;

    protected PilotImage() {
    }

    public PilotImage(Pilot pilot, byte[] content) {
        this.pilot = pilot;
        this.content = content;
    }

    public Pilot getPilot() {
        return pilot;
    }

    public byte[] getContent() {
        return content;
    }

    public void setContent(byte[] content) {
        this.content = content;
    }

    public void setPilot(Pilot pilot) {
        this.pilot = pilot;
    }
}
