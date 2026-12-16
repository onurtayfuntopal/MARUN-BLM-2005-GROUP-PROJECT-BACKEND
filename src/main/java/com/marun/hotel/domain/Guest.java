package com.marun.hotel.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class Guest {
    private final String guestId;
    private final String fullName;
    private final String email;
    private final String phone;
    private final List<Reservation> reservations = new ArrayList<>();

    public Guest(String guestId, String fullName, String email, String phone) {
        this.guestId = Objects.requireNonNull(guestId, "Misafir kimliği boş olamaz");
        this.fullName = Objects.requireNonNull(fullName, "Ad soyad boş olamaz");
        this.email = Objects.requireNonNull(email, "E-posta boş olamaz");
        this.phone = Objects.requireNonNull(phone, "Telefon boş olamaz");
    }

    void addReservation(Reservation reservation) {
        reservations.add(reservation);
    }

    public List<Reservation> getReservationHistory() {
        return Collections.unmodifiableList(reservations);
    }

    public String getGuestId() {
        return guestId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }
}
