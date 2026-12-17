package com.marun.hotel.domain.identity;

import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.CreatedEntity;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;

/**
 * Kullanıcıya kapsamıyla birlikte verilen rol. Yalnızca fabrika metotlarıyla oluşturulur,
 * böylece rol ve kapsam uyumsuz olamaz.
 */
@Entity
public class RoleAssignment extends CreatedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private UserAccount user;

    @Enumerated(EnumType.STRING)
    private Role role;

    @ManyToOne(fetch = FetchType.LAZY)
    private HotelChain chain;

    @ManyToOne(fetch = FetchType.LAZY)
    private Hotel hotel;

    protected RoleAssignment() {
    }

    private RoleAssignment(UserAccount user, Role role, HotelChain chain, Hotel hotel) {
        this.user = Checks.required(user, "Kullanıcı boş olamaz");
        this.role = role;
        this.chain = chain;
        this.hotel = hotel;
    }

    public static RoleAssignment superAdmin(UserAccount user) {
        return new RoleAssignment(user, Role.SUPER_ADMIN, null, null);
    }

    public static RoleAssignment customer(UserAccount user) {
        return new RoleAssignment(user, Role.CUSTOMER, null, null);
    }

    public static RoleAssignment chainAdmin(UserAccount user, HotelChain chain) {
        return new RoleAssignment(user, Role.CHAIN_ADMIN, Checks.required(chain, "Zincir boş olamaz"), null);
    }

    public static RoleAssignment hotelManager(UserAccount user, Hotel hotel) {
        return new RoleAssignment(user, Role.HOTEL_MANAGER, null, Checks.required(hotel, "Otel boş olamaz"));
    }

    public static RoleAssignment receptionist(UserAccount user, Hotel hotel) {
        return new RoleAssignment(user, Role.RECEPTIONIST, null, Checks.required(hotel, "Otel boş olamaz"));
    }

    public UserAccount getUser() {
        return user;
    }

    public Role getRole() {
        return role;
    }

    /** Yalnızca {@link Role#CHAIN_ADMIN} için dolu. */
    public HotelChain getChain() {
        return chain;
    }

    /** Yalnızca otel rolleri için dolu. */
    public Hotel getHotel() {
        return hotel;
    }
}
