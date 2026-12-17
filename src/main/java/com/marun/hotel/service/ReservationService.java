package com.marun.hotel.service;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.PageRequest;
import com.marun.hotel.domain.common.BusinessTime;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.Room;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.domain.pricing.PriceQuote;
import com.marun.hotel.domain.reservation.Payment;
import com.marun.hotel.domain.reservation.PaymentScenario;
import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.domain.reservation.ReservationStatus;
import com.marun.hotel.persistence.ReservationRepository;
import com.marun.hotel.persistence.RoomRepository;
import com.marun.hotel.persistence.UserAccountRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Permission;
import com.marun.hotel.security.Target;
import com.marun.hotel.service.Views.CancellationResult;
import com.marun.hotel.service.Views.ReservationView;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Rezervasyon akışı (docs/phases/05-business.md, "Rezervasyon oluşturma", "İptal ve iade", "Değişiklik",
 * "Giriş ve çıkış").
 */
@Service
public class ReservationService {

    /** Ödeme için oda bu kadar süre tutulur. */
    public static final Duration HOLD = Duration.ofMinutes(15);
    /** Girişe bu kadar veya daha fazla süre varken iptal ücretsiz, değişiklik serbesttir. */
    public static final Duration FREE_CANCELLATION = Duration.ofHours(48);
    static final int MAX_ATTEMPTS = 3;
    private static final int EXPIRY_BATCH = 100;
    private static final char[] CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * @param guestId       personel başkası adına yapıyorsa misafir kaydı; boşsa giriş yapan kullanıcının kendisi
     * @param phone         misafir kaydı hesaptan oluşturulacaksa telefon (hesapta yoksa zorunlu)
     * @param expectedTotal istemcinin gösterdiği toplam; farklıysa {@code PRICE_CHANGED}. Boşsa kontrol edilmez.
     */
    public record NewReservation(UUID roomTypeId, LocalDate checkIn, LocalDate checkOut, int guestCount,
                                 UUID guestId, String phone, BigDecimal expectedTotal) {
    }

    /**
     * @param roomTypeId     boşsa oda tipi değişmez
     * @param scenario       onaylı rezervasyonda fiyat artarsa farkın tahsili için
     * @param idempotencyKey fark tahsilatının anahtarı
     */
    public record StayChange(UUID roomTypeId, LocalDate checkIn, LocalDate checkOut, int guestCount,
                             BigDecimal expectedTotal, PaymentScenario scenario, String idempotencyKey) {
    }

    private final ReservationRepository reservations;
    private final RoomRepository rooms;
    private final UserAccountRepository users;
    private final GuestService guests;
    private final PricingService pricing;
    private final PaymentService payments;
    private final Loader load;
    private final AccessPolicy policy;
    private final Clock clock;
    private final TransactionTemplate newTransaction;

    public ReservationService(ReservationRepository reservations, RoomRepository rooms, UserAccountRepository users,
                              GuestService guests, PricingService pricing, PaymentService payments, Loader load,
                              AccessPolicy policy, Clock clock, PlatformTransactionManager transactionManager) {
        this.reservations = reservations;
        this.rooms = rooms;
        this.users = users;
        this.guests = guests;
        this.pricing = pricing;
        this.payments = payments;
        this.load = load;
        this.policy = policy;
        this.clock = clock;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // --- Oluşturma ---

    /**
     * Boş bir oda bulur, fiyatlar ve 15 dakikalık ödeme süresiyle kaydeder. Aynı oda için yarışan başka bir istek
     * önce kaydederse veritabanı kısıtı ikinciyi reddeder; o zaman yeni bir işlemde başka odayla tekrar denenir.
     * {@value #MAX_ATTEMPTS} denemeden sonra {@code NO_ROOM_AVAILABLE}.
     */
    public ReservationView create(CurrentUser actor, NewReservation request) {
        for (int attempt = 1; ; attempt++) {
            try {
                return newTransaction.execute(status -> attemptCreate(actor, request));
            } catch (DataIntegrityViolationException | ConcurrencyFailureException conflict) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw noRoom();
                }
            }
        }
    }

    private ReservationView attemptCreate(CurrentUser actor, NewReservation request) {
        Instant now = clock.instant();
        StayRules.validateGuests(request.guestCount());
        StayPeriod stay = StayRules.validate(request.checkIn(), request.checkOut(), BusinessTime.today(clock));
        RoomType roomType = load.roomType(request.roomTypeId());
        Hotel hotel = roomType.getHotel();
        if (!roomType.isActive() || !hotel.isActive() || !hotel.getChain().isActive()) {
            throw DomainException.notFound("Oda tipi");
        }
        Guest guest = resolveGuest(actor, hotel, request);

        expireOverlappingHolds(roomType, stay, now);
        List<Room> free = rooms.findFreeRooms(roomType.getId(), stay, now);
        if (free.isEmpty()) {
            throw noRoom();
        }
        // Rastgele oda: aynı anda gelen istekler aynı odaya yığılmasın.
        Room room = free.get(ThreadLocalRandom.current().nextInt(free.size()));

        PriceQuote quote = pricing.quote(roomType, stay, guest, null);
        requireExpectedTotal(request.expectedTotal(), quote);
        Reservation reservation = new Reservation(newCode(), roomType, room, guest, stay, request.guestCount(),
                now.plus(HOLD), actor.id(), now);
        reservation.applyPricing(quote.nights(), quote.adjustments());
        reservations.saveAndFlush(reservation);
        return view(reservation);
    }

    private Guest resolveGuest(CurrentUser actor, Hotel hotel, NewReservation request) {
        if (request.guestId() == null) {
            policy.require(actor, Permission.RESERVATION_MANAGE,
                    Target.reservation(hotel.getChain().getId(), hotel.getId(), actor.id()));
            UserAccount user = users.findById(actor.id()).orElseThrow(() -> DomainException.notFound("Kullanıcı"));
            return guests.forAccount(hotel.getChain(), user, request.phone());
        }
        Guest guest = load.guest(request.guestId());
        policy.require(actor, Permission.RESERVATION_MANAGE, Target.reservation(hotel.getChain().getId(),
                hotel.getId(), guest.getUser() == null ? null : guest.getUser().getId()));
        if (!guest.belongsTo(hotel.getChain())) {
            throw DomainException.invalid("Misafir bu otelin zincirine ait değil");
        }
        return guest;
    }

    // --- Okuma ---

    @Transactional(readOnly = true)
    public ReservationView get(CurrentUser actor, UUID reservationId) {
        Reservation reservation = load.reservation(reservationId);
        policy.require(actor, Permission.RESERVATION_MANAGE, Loader.target(reservation));
        return view(reservation);
    }

    @Transactional(readOnly = true)
    public ReservationView getByCode(CurrentUser actor, String code) {
        Reservation reservation = reservations.findByCode(code == null ? "" : code.strip().toUpperCase())
                .orElseThrow(() -> DomainException.notFound("Rezervasyon"));
        policy.require(actor, Permission.RESERVATION_MANAGE, Loader.target(reservation));
        return view(reservation);
    }

    /** Müşterinin hesabına bağlı misafir kayıtlarının rezervasyonları, bütün zincirlerde. */
    @Transactional(readOnly = true)
    public Page<ReservationView> mine(CurrentUser actor, Pageable page) {
        return reservations.findByGuestUserIdOrderByStayCheckInDesc(actor.id(), page).map(this::view);
    }

    /** FR-07: misafirin zincirdeki geçmişi; personel. */
    @Transactional(readOnly = true)
    public Page<ReservationView> guestHistory(CurrentUser actor, UUID guestId, Pageable page) {
        Guest guest = load.guest(guestId);
        policy.require(actor, Permission.GUEST_MANAGE, Target.chain(guest.getChain().getId()));
        return reservations.findByGuestIdOrderByStayCheckInDesc(guestId, page).map(this::view);
    }

    /** Otelin tarih aralığıyla kesişen rezervasyonları; resepsiyon. Sıralama verilmezse giriş tarihine göre. */
    @Transactional(readOnly = true)
    public Page<ReservationView> forHotel(CurrentUser actor, UUID hotelId, LocalDate from, LocalDate to,
                                          Pageable page) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.FRONT_DESK, Loader.target(hotel));
        StayPeriod range = new StayPeriod(from, to);
        Pageable sorted = page.getSort().isSorted() || page.isUnpaged() ? page
                : PageRequest.of(page.getPageNumber(), page.getPageSize(),
                Sort.by("stay.checkIn", "code"));
        return reservations.findForHotel(hotelId, range.checkIn(), range.checkOut(), sorted).map(this::view);
    }

    // --- İptal ---

    /**
     * Ödeme bekleyen rezervasyon ücretsiz iptal edilir. Onaylı rezervasyonda girişe 48 saat veya daha fazla varsa
     * ödenen tutarın tamamı, daha az varsa ilk gece kesilip kalanı iade edilir.
     */
    @Transactional
    public CancellationResult cancel(CurrentUser actor, UUID reservationId, String reason) {
        Reservation reservation = load.reservationForUpdate(reservationId);
        policy.require(actor, Permission.RESERVATION_MANAGE, Loader.target(reservation));
        Instant now = clock.instant();
        String note = Checks.optionalText(reason, 500, "İptal nedeni");
        if (reservation.isHoldExpired(now)) {
            reservation.expireHold(now);
            return settle(reservation, BigDecimal.ZERO);
        }
        boolean free = reservation.getStatus() == ReservationStatus.PENDING || isBeforeDeadline(reservation, now);
        reservation.cancel(actor.id(), now, note);
        return settle(reservation, free ? BigDecimal.ZERO : reservation.firstNightCharge());
    }

    /** Giriş günü geçtiği halde gelmeyen misafir: ilk gece kesilir, kalanı iade edilir. */
    @Transactional
    public CancellationResult markNoShow(CurrentUser actor, UUID reservationId) {
        Reservation reservation = load.reservationForUpdate(reservationId);
        policy.require(actor, Permission.FRONT_DESK, Loader.target(reservation));
        reservation.markNoShow(BusinessTime.today(clock), actor.id(), clock.instant());
        return settle(reservation, reservation.firstNightCharge());
    }

    /** Ücret ödenen tutarı aşmaz; kalan iade edilir. */
    private CancellationResult settle(Reservation reservation, BigDecimal fee) {
        BigDecimal paid = payments.netPaid(reservation);
        BigDecimal kept = fee.min(paid).max(BigDecimal.ZERO);
        BigDecimal refund = paid.subtract(kept);
        payments.refund(reservation, refund);
        return new CancellationResult(view(reservation, paid.subtract(refund)), Checks.money(kept),
                Checks.money(refund));
    }

    // --- Değişiklik ---

    /**
     * Tarih, oda tipi veya kişi sayısı değişikliği: ödeme bekleyen rezervasyonda her zaman, onaylıda girişe 48 saat
     * veya daha fazla varken. Fiyat yeniden hesaplanır; onaylı rezervasyonda fark tahsil veya iade edilir. Ödeme
     * süresi uzamaz.
     */
    @Transactional
    public ReservationView change(CurrentUser actor, UUID reservationId, StayChange change) {
        Reservation reservation = load.reservationForUpdate(reservationId);
        policy.require(actor, Permission.RESERVATION_MANAGE, Loader.target(reservation));
        Instant now = clock.instant();
        if (reservation.getStatus() == ReservationStatus.CONFIRMED && !isBeforeDeadline(reservation, now)) {
            throw new DomainException(DomainException.INVALID_STATUS,
                    "Girişe 48 saatten az kaldığı için rezervasyon değiştirilemez");
        }
        StayRules.validateGuests(change.guestCount());
        StayPeriod stay = StayRules.validate(change.checkIn(), change.checkOut(), BusinessTime.today(clock));
        RoomType roomType = change.roomTypeId() == null ? reservation.getRoomType() : load.roomType(change.roomTypeId());
        if (!roomType.isActive()) {
            throw DomainException.notFound("Oda tipi");
        }

        expireOverlappingHolds(roomType, stay, now);
        Room room = reservation.getRoom();
        if (!room.getRoomType().equals(roomType) || !rooms.isRoomFree(room, stay, now, reservation.getId())) {
            List<Room> free = rooms.findFreeRoomsExcept(roomType.getId(), stay, now, reservation.getId());
            if (free.isEmpty()) {
                throw noRoom();
            }
            room = free.getFirst();
        }
        PriceQuote quote = pricing.quote(roomType, stay, reservation.getGuest(), reservation.getId());
        requireExpectedTotal(change.expectedTotal(), quote);
        reservation.reschedule(roomType, room, stay, change.guestCount(), actor.id(), now);
        reservation.applyPricing(quote.nights(), quote.adjustments());
        try {
            reservations.flush();
        } catch (DataIntegrityViolationException conflict) {
            throw noRoom();
        }

        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            BigDecimal difference = reservation.getTotalPrice().subtract(payments.netPaid(reservation));
            if (difference.signum() > 0) {
                Payment payment = payments.charge(reservation, difference,
                        Checks.required(change.scenario(), "Fark ödemesi için ödeme senaryosu seçilmeli"),
                        Checks.text(change.idempotencyKey(), 100, "İşlem anahtarı"));
                if (!payment.isSucceeded()) {
                    throw new DomainException(DomainException.PAYMENT_DECLINED,
                            "Fark ödemesi reddedildi; değişiklik yapılmadı");
                }
            } else {
                payments.refund(reservation, difference.negate());
            }
        }
        return view(reservation);
    }

    /** Personel misafiri aynı otelde başka bir odaya alır; fiyat değişmez. */
    @Transactional
    public ReservationView changeRoom(CurrentUser actor, UUID reservationId, UUID roomId) {
        Reservation reservation = load.reservationForUpdate(reservationId);
        policy.require(actor, Permission.FRONT_DESK, Loader.target(reservation));
        Room room = load.room(roomId);
        if (!room.getHotel().equals(reservation.getHotel())) {
            throw DomainException.notFound("Oda");
        }
        Instant now = clock.instant();
        expireOverlappingHolds(room.getRoomType(), reservation.getStay(), now);
        if (!rooms.isRoomFree(room, reservation.getStay(), now, reservation.getId())) {
            throw new DomainException(DomainException.NO_ROOM_AVAILABLE, "Oda bu tarihlerde dolu");
        }
        reservation.changeRoom(room, actor.id(), now);
        try {
            reservations.flush();
        } catch (DataIntegrityViolationException conflict) {
            throw new DomainException(DomainException.NO_ROOM_AVAILABLE, "Oda bu tarihlerde dolu");
        }
        return view(reservation);
    }

    // --- Giriş ve çıkış ---

    @Transactional
    public ReservationView checkIn(CurrentUser actor, UUID reservationId) {
        Reservation reservation = load.reservationForUpdate(reservationId);
        policy.require(actor, Permission.FRONT_DESK, Loader.target(reservation));
        if (reservations.existsByRoomIdAndStatus(reservation.getRoom().getId(), ReservationStatus.CHECKED_IN)) {
            throw new DomainException(DomainException.INVALID_STATUS,
                    "Odada çıkış yapmamış bir misafir var; önce çıkış yapılmalı veya oda değiştirilmeli");
        }
        reservation.checkIn(BusinessTime.today(clock), actor.id(), clock.instant());
        return view(reservation);
    }

    /** Gerçek çıkış zamanı kaydedilir. Erken çıkışta iade yapılmaz. */
    @Transactional
    public ReservationView checkOut(CurrentUser actor, UUID reservationId) {
        Reservation reservation = load.reservationForUpdate(reservationId);
        policy.require(actor, Permission.FRONT_DESK, Loader.target(reservation));
        reservation.checkOut(actor.id(), clock.instant());
        return view(reservation);
    }

    // --- Süre dolumu ---

    /** Zamanlanmış iş çağırır. Ödeme aynı satırı kilitlediği için ödenmekte olan rezervasyon beklenir. */
    @Transactional
    public int expireDueHolds() {
        Instant now = clock.instant();
        int expired = 0;
        for (Reservation candidate : reservations.findExpiredHolds(now, EXPIRY_BATCH)) {
            Reservation reservation = load.reservationForUpdate(candidate.getId());
            if (reservation.isHoldExpired(now)) {
                reservation.expireHold(now);
                expired++;
            }
        }
        return expired;
    }

    /** Süresi dolmuş ama henüz iptal edilmemiş rezervasyonlar çifte rezervasyon kısıtına takılır; önce iptal edilir. */
    private void expireOverlappingHolds(RoomType roomType, StayPeriod stay, Instant now) {
        reservations.findExpiredHoldsForUpdate(roomType.getId(), stay.checkIn(), stay.checkOut(), now,
                        ReservationStatus.PENDING)
                .forEach(r -> r.expireHold(now));
        reservations.flush();
    }

    // --- Yardımcılar ---

    /** Girişe (otelin giriş saatiyle) 48 saat veya daha fazla var mı? */
    static boolean isBeforeDeadline(Reservation reservation, Instant now) {
        Instant checkIn = BusinessTime.at(reservation.getStay().checkIn(), reservation.getHotel().getCheckInTime());
        return Duration.between(now, checkIn).compareTo(FREE_CANCELLATION) >= 0;
    }

    private static void requireExpectedTotal(BigDecimal expected, PriceQuote quote) {
        if (expected != null && expected.compareTo(quote.total()) != 0) {
            throw new DomainException(DomainException.PRICE_CHANGED,
                    "Fiyat değişti; yeni toplam " + quote.total().toPlainString() + " TL");
        }
    }

    private static DomainException noRoom() {
        return new DomainException(DomainException.NO_ROOM_AVAILABLE, "Bu tarihlerde boş oda kalmadı");
    }

    private static String newCode() {
        StringBuilder code = new StringBuilder("MR");
        for (int i = 0; i < 8; i++) {
            code.append(CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)]);
        }
        return code.toString();
    }

    private ReservationView view(Reservation reservation) {
        return view(reservation, payments.netPaid(reservation));
    }

    private static ReservationView view(Reservation reservation, BigDecimal paid) {
        return Views.reservation(reservation, paid);
    }
}
