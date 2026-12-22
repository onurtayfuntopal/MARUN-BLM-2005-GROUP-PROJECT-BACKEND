package com.marun.hotel.service;

import com.marun.hotel.security.Visibility;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.persistence.HotelRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Permission;
import com.marun.hotel.security.Target;
import com.marun.hotel.service.Views.HotelView;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class HotelService {

    /** Otel bilgileri. Giriş ve çıkış saati boşsa mevcut değer (varsayılan 14:00 ve 12:00) kalır. */
    public record HotelDetails(String name, String city, String address, String phone, String email, int starRating,
                               LocalTime checkInTime, LocalTime checkOutTime) {
    }

    private final HotelRepository hotels;
    private final Loader load;
    private final AccessPolicy policy;

    public HotelService(HotelRepository hotels, Loader load, AccessPolicy policy) {
        this.hotels = hotels;
        this.load = load;
        this.policy = policy;
    }

    public HotelView create(CurrentUser actor, UUID chainId, HotelDetails details) {
        HotelChain chain = load.chain(chainId);
        policy.require(actor, Permission.HOTEL_CREATE, Target.chain(chain.getId()));
        if (!chain.isActive()) {
            throw new DomainException(DomainException.INVALID_STATUS, "Pasif zincire otel eklenemez");
        }
        Hotel hotel = new Hotel(chain, details.name(), details.city(), details.address(), details.starRating());
        applyContactAndTimes(hotel, details);
        return Views.hotel(hotels.save(hotel));
    }

    public HotelView update(CurrentUser actor, UUID hotelId, HotelDetails details) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(hotel));
        hotel.rename(details.name());
        hotel.relocate(details.city(), details.address());
        hotel.changeStarRating(details.starRating());
        applyContactAndTimes(hotel, details);
        return Views.hotel(hotel);
    }

    /** Oteli satışa kapatma ve açma zincir düzeyinde bir karardır. */
    public HotelView setActive(CurrentUser actor, UUID hotelId, boolean active) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.HOTEL_CREATE, Target.chain(hotel.getChain().getId()));
        if (active) {
            hotel.activate();
        } else {
            hotel.deactivate();
        }
        return Views.hotel(hotel);
    }

    /** Yönetim listesi: kullanıcının düzenleyebildiği oteller, pasifler dahil. */
    @Transactional(readOnly = true)
    public List<HotelView> listManaged(CurrentUser actor) {
        Visibility visible = policy.visibility(actor, Permission.HOTEL_EDIT);
        if (visible.isEmpty()) {
            throw new DomainException(DomainException.FORBIDDEN, "Bu işlem için yetkiniz yok");
        }
        return hotels.findVisible(visible.all(), nonEmpty(visible.chainIds()), nonEmpty(visible.hotelIds())).stream()
                .map(Views::hotel).toList();
    }

    /** Personel: pasif olsa da otelin bilgisi. */
    @Transactional(readOnly = true)
    public HotelView getManaged(CurrentUser actor, UUID hotelId) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(hotel));
        return Views.hotel(hotel);
    }

    /** PostgreSQL boş {@code IN ()} listesini kabul etmez. */
    static java.util.Set<UUID> nonEmpty(java.util.Set<UUID> ids) {
        return ids.isEmpty() ? java.util.Set.of(new UUID(0, 0)) : ids;
    }

    /** Herkese açık. FR-02: "İzmir", "izmir" ve "IZMIR" aynı sonucu verir. */
    @Transactional(readOnly = true)
    public List<HotelView> searchByCity(String city) {
        return hotels.findActiveByCity(city).stream().filter(h -> h.getChain().isActive()).map(Views::hotel).toList();
    }

    /** Herkese açık: aktif zincirlerin tüm aktif otelleri, şehre ve ada göre sıralı. */
    @Transactional(readOnly = true)
    public List<HotelView> listActive() {
        return hotels.findActive().stream().filter(h -> h.getChain().isActive()).map(Views::hotel).toList();
    }

    /** Herkese açık; pasif otel bulunamaz. */
    @Transactional(readOnly = true)
    public HotelView get(UUID hotelId) {
        Hotel hotel = load.hotel(hotelId);
        if (!hotel.isActive() || !hotel.getChain().isActive()) {
            throw DomainException.notFound("Otel");
        }
        return Views.hotel(hotel);
    }

    @Transactional(readOnly = true)
    public List<HotelView> listForChain(UUID chainId) {
        return hotels.findByChainIdOrderByName(chainId).stream().filter(Hotel::isActive).map(Views::hotel).toList();
    }

    private static void applyContactAndTimes(Hotel hotel, HotelDetails details) {
        hotel.changeContact(details.phone(), details.email());
        hotel.changeCheckTimes(
                details.checkInTime() == null ? hotel.getCheckInTime() : details.checkInTime(),
                details.checkOutTime() == null ? hotel.getCheckOutTime() : details.checkOutTime());
    }
}
