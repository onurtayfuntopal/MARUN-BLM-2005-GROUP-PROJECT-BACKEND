package com.marun.hotel.domain.hotel;

import com.marun.hotel.domain.common.AbstractEntity;
import com.marun.hotel.domain.common.Checks;
import jakarta.persistence.Entity;

/** Oda tipinin sunduğu özellik (Wi-Fi, klima vb.). Liste migration ile gelir. */
@Entity
public class Amenity extends AbstractEntity {

    private String name;

    protected Amenity() {
    }

    public Amenity(String name) {
        this.name = Checks.text(name, 100, "Özellik adı");
    }

    public String getName() {
        return name;
    }
}
