package com.marun.hotel.security;

import java.util.Set;
import java.util.UUID;

/**
 * Bir kullanıcının liste sorgularında görebileceği kapsam. Sorgular bununla filtrelenir; sonuç sonradan
 * ayıklanmaz.
 *
 * @param all         süper admin: filtre yok
 * @param chainIds    tamamı görülebilen zincirler
 * @param hotelIds    görülebilen oteller
 * @param ownerUserId müşteri: yalnızca kendi kayıtları
 */
public record Visibility(boolean all, Set<UUID> chainIds, Set<UUID> hotelIds, UUID ownerUserId) {

    public boolean isEmpty() {
        return !all && chainIds.isEmpty() && hotelIds.isEmpty() && ownerUserId == null;
    }
}
