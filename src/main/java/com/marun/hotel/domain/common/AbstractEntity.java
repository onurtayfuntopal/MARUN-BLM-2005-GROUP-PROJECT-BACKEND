package com.marun.hotel.domain.common;

import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import java.util.UUID;

/**
 * Kimliği oluşturulduğu anda Java'da atanan tüm entity'lerin tabanı.
 * Kimlik baştan belli olduğu için eşitlik, kayıt öncesinde de tutarlıdır.
 *
 * <p>{@code equals} ve {@code hashCode} alana değil {@link #getId()} metoduna bakar ve {@code final} değildir:
 * Hibernate'in tembel yüklenen proxy nesnelerinde alanlar boştur, yalnızca metot çağrıları doğru sonuç verir.
 */
@MappedSuperclass
public abstract class AbstractEntity {

    @Id
    private UUID id = UUID.randomUUID();

    public UUID getId() {
        return id;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof AbstractEntity entity && getId().equals(entity.getId());
    }

    @Override
    public int hashCode() {
        return getId().hashCode();
    }
}
