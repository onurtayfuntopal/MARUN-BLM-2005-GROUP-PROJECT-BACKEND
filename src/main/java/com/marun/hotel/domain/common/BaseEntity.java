package com.marun.hotel.domain.common;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Değişebilen kayıtlar: oluşturma ve güncelleme zamanı ile iyimser kilit için sürüm taşır. */
@MappedSuperclass
public abstract class BaseEntity extends AbstractEntity {

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    /** İki kullanıcının aynı kaydı aynı anda değiştirmesinde ikincisini reddeder. */
    @Version
    private Long version;

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
