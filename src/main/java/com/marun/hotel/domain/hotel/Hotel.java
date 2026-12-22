package com.marun.hotel.domain.hotel;

import com.marun.hotel.domain.common.BaseEntity;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.RecordStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import java.time.LocalTime;

@Entity
public class Hotel extends BaseEntity {

    public static final LocalTime DEFAULT_CHECK_IN_TIME = LocalTime.of(14, 0);
    public static final LocalTime DEFAULT_CHECK_OUT_TIME = LocalTime.of(12, 0);

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private HotelChain chain;

    private String name;
    private String city;
    private String cityKey;
    private String address;
    private String phone;
    private String email;
    private int starRating;
    private LocalTime checkInTime = DEFAULT_CHECK_IN_TIME;
    private LocalTime checkOutTime = DEFAULT_CHECK_OUT_TIME;

    @Enumerated(EnumType.STRING)
    private RecordStatus status = RecordStatus.ACTIVE;

    protected Hotel() {
    }

    public Hotel(HotelChain chain, String name, String city, String address, int starRating) {
        this.chain = Checks.required(chain, "Zincir boş olamaz");
        rename(name);
        relocate(city, address);
        changeStarRating(starRating);
    }

    public void rename(String name) {
        this.name = Checks.text(name, 150, "Otel adı");
    }

    public void relocate(String city, String address) {
        this.city = Provinces.require(Checks.text(city, 100, "Şehir"));
        this.cityKey = CityKey.of(this.city);
        this.address = Checks.text(address, 500, "Adres");
    }

    public void changeContact(String phone, String email) {
        this.phone = Checks.optionalText(phone, 30, "Telefon");
        this.email = Checks.optionalText(email, 254, "E-posta");
    }

    public void changeStarRating(int starRating) {
        this.starRating = Checks.range(starRating, 1, 5, "Yıldız");
    }

    public void changeCheckTimes(LocalTime checkInTime, LocalTime checkOutTime) {
        this.checkInTime = Checks.required(checkInTime, "Giriş saati boş olamaz");
        this.checkOutTime = Checks.required(checkOutTime, "Çıkış saati boş olamaz");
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

    public HotelChain getChain() {
        return chain;
    }

    public String getName() {
        return name;
    }

    public String getCity() {
        return city;
    }

    public String getCityKey() {
        return cityKey;
    }

    public String getAddress() {
        return address;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public int getStarRating() {
        return starRating;
    }

    public LocalTime getCheckInTime() {
        return checkInTime;
    }

    public LocalTime getCheckOutTime() {
        return checkOutTime;
    }

    public RecordStatus getStatus() {
        return status;
    }
}
