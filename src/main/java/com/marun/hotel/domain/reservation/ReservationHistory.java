package com.marun.hotel.domain.reservation;

import com.marun.hotel.domain.common.AbstractEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;

/** Durum geçişi kaydı. Yalnızca {@link Reservation} oluşturur; kayıtlar değiştirilmez ve silinmez. */
@Entity
public class ReservationHistory extends AbstractEntity {

    @Enumerated(EnumType.STRING)
    private ReservationStatus fromStatus;

    @Enumerated(EnumType.STRING)
    private ReservationStatus toStatus;

    /** Sistem işlemlerinde (örneğin süre dolumu) boştur. */
    private UUID changedBy;

    private Instant changedAt;
    private String note;

    protected ReservationHistory() {
    }

    ReservationHistory(ReservationStatus fromStatus, ReservationStatus toStatus, UUID changedBy, Instant changedAt,
                       String note) {
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
        this.note = note;
    }

    public ReservationStatus getFromStatus() {
        return fromStatus;
    }

    public ReservationStatus getToStatus() {
        return toStatus;
    }

    public UUID getChangedBy() {
        return changedBy;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public String getNote() {
        return note;
    }
}
