package com.marun.hotel.service;

import java.util.UUID;

/** Yeni personel hesabı. Geçici şifre yalnızca bu yanıtta bir kez gösterilir; hiçbir yerde saklanmaz. */
public record StaffAccount(UUID userId, String email, String temporaryPassword) {

    @Override
    public String toString() {
        return "StaffAccount[userId=" + userId + ", email=" + email + "]";
    }
}
