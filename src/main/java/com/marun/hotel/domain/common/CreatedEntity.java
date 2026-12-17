package com.marun.hotel.domain.common;

import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

/** Oluşturulduktan sonra içeriği değişmeyen kayıtlar: yalnızca oluşturma zamanı taşır. */
@MappedSuperclass
public abstract class CreatedEntity extends AbstractEntity {

    @CreationTimestamp
    private Instant createdAt;

    public Instant getCreatedAt() {
        return createdAt;
    }
}
