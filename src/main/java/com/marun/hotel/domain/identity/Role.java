package com.marun.hotel.domain.identity;

public enum Role {
    SUPER_ADMIN(Scope.SYSTEM),
    CHAIN_ADMIN(Scope.CHAIN),
    HOTEL_MANAGER(Scope.HOTEL),
    RECEPTIONIST(Scope.HOTEL),
    CUSTOMER(Scope.SYSTEM);

    /** Rolün hangi kapsamla verildiği. */
    public enum Scope {
        SYSTEM,
        CHAIN,
        HOTEL
    }

    private final Scope scope;

    Role(Scope scope) {
        this.scope = scope;
    }

    public Scope scope() {
        return scope;
    }

    public boolean isStaff() {
        return this != CUSTOMER;
    }
}
