package com.marun.hotel.service;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.persistence.HotelChainRepository;
import com.marun.hotel.persistence.HotelRepository;
import com.marun.hotel.security.Target;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Rol atamasının kapsam kimliğini (zincir veya otel) yükler ve yetki hedefine çevirir. */
@Component
class ScopeResolver {

    private final HotelChainRepository chains;
    private final HotelRepository hotels;

    ScopeResolver(HotelChainRepository chains, HotelRepository hotels) {
        this.chains = chains;
        this.hotels = hotels;
    }

    Scope resolve(Role role, UUID scopeId) {
        return switch (role.scope()) {
            case SYSTEM -> {
                if (scopeId != null) {
                    throw DomainException.invalid(role + " rolü kapsamsız verilir");
                }
                yield new Scope(null, null, Target.system());
            }
            case CHAIN -> {
                HotelChain chain = chains.findById(required(scopeId, "Zincir"))
                        .orElseThrow(() -> DomainException.notFound("Zincir"));
                yield new Scope(chain, null, Target.chain(chain.getId()));
            }
            case HOTEL -> {
                Hotel hotel = hotels.findById(required(scopeId, "Otel"))
                        .orElseThrow(() -> DomainException.notFound("Otel"));
                yield new Scope(null, hotel, Target.hotel(hotel.getChain().getId(), hotel.getId()));
            }
        };
    }

    private static UUID required(UUID id, String what) {
        if (id == null) {
            throw DomainException.invalid(what + " seçilmeli");
        }
        return id;
    }

    record Scope(HotelChain chain, Hotel hotel, Target target) {
    }
}
