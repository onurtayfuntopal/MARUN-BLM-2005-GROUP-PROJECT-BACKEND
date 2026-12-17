package com.marun.hotel.domain.hotel;

import com.marun.hotel.domain.common.BaseEntity;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.RecordStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Entity
public class HotelChain extends BaseEntity {

    private String name;

    @Enumerated(EnumType.STRING)
    private RecordStatus status = RecordStatus.ACTIVE;

    protected HotelChain() {
    }

    public HotelChain(String name) {
        rename(name);
    }

    public void rename(String name) {
        this.name = Checks.text(name, 150, "Zincir adı");
    }

    public void deactivate() {
        status = RecordStatus.PASSIVE;
    }

    public void activate() {
        status = RecordStatus.ACTIVE;
    }

    public boolean isActive() {
        return status == RecordStatus.ACTIVE;
    }

    public String getName() {
        return name;
    }

    public RecordStatus getStatus() {
        return status;
    }
}
