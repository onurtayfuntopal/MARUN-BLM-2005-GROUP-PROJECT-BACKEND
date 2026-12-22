package com.marun.hotel.domain.hotel;

import com.marun.hotel.domain.common.BaseEntity;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.RecordStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Otelin sattığı oda kategorisi. Fiyat ve kapasite tipe aittir, odalar bu tipten türer. */
@Entity
public class RoomType extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Hotel hotel;

    private String name;
    private String description;
    private BigDecimal basePrice;
    private int capacity;

    @Enumerated(EnumType.STRING)
    private RecordStatus status = RecordStatus.ACTIVE;

    @ManyToMany
    @JoinTable(name = "room_type_amenity",
            joinColumns = @JoinColumn(name = "room_type_id"),
            inverseJoinColumns = @JoinColumn(name = "amenity_id"))
    private Set<Amenity> amenities = new HashSet<>();

    protected RoomType() {
    }

    public RoomType(Hotel hotel, String name, BigDecimal basePrice, int capacity) {
        this.hotel = Checks.required(hotel, "Otel boş olamaz");
        rename(name);
        changePrice(basePrice);
        changeCapacity(capacity);
    }

    public void rename(String name) {
        this.name = Checks.text(name, 100, "Oda tipi adı");
    }

    public void describe(String description) {
        this.description = Checks.optionalText(description, 2000, "Açıklama");
    }

    public void changePrice(BigDecimal basePrice) {
        this.basePrice = Checks.positiveMoney(basePrice, "Taban fiyat");
    }

    /** Bir odada kalabilecek en fazla kişi. */
    public static final int MAX_CAPACITY = 7;

    public void changeCapacity(int capacity) {
        this.capacity = Checks.range(capacity, 1, MAX_CAPACITY, "Kapasite");
    }

    public void replaceAmenities(Collection<Amenity> amenities) {
        this.amenities.clear();
        this.amenities.addAll(amenities);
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

    public boolean fits(int guestCount) {
        return guestCount >= 1 && guestCount <= capacity;
    }

    public Hotel getHotel() {
        return hotel;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getBasePrice() {
        return basePrice;
    }

    public int getCapacity() {
        return capacity;
    }

    public RecordStatus getStatus() {
        return status;
    }

    public Set<Amenity> getAmenities() {
        return Collections.unmodifiableSet(amenities);
    }
}
