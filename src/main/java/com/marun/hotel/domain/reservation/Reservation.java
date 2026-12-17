package com.marun.hotel.domain.reservation;

import com.marun.hotel.domain.common.BaseEntity;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.Room;
import com.marun.hotel.domain.hotel.RoomType;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Rezervasyon ve durum makinesi. Durum yalnızca bu sınıfın metotlarıyla değişir ve her geçiş geçmişe yazılır.
 * Şu anki zaman parametre olarak alınır, böylece kurallar saate bağlı kalmadan test edilebilir.
 */
@Entity
public class Reservation extends BaseEntity {

    private String code;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Hotel hotel;

    /** Satılan oda tipi. Misafir üst tipte bir odaya alınsa da değişmez. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private RoomType roomType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Guest guest;

    @Embedded
    @AttributeOverride(name = "checkIn", column = @Column(name = "check_in_date"))
    @AttributeOverride(name = "checkOut", column = @Column(name = "check_out_date"))
    private StayPeriod stay;

    private int guestCount;

    @Enumerated(EnumType.STRING)
    private ReservationStatus status;

    private BigDecimal subtotal = Checks.money(BigDecimal.ZERO);
    private BigDecimal totalPrice = Checks.money(BigDecimal.ZERO);
    private Instant holdExpiresAt;
    private Instant actualCheckInAt;
    private Instant actualCheckOutAt;
    private Instant cancelledAt;
    private UUID createdBy;

    @ElementCollection
    @CollectionTable(name = "reservation_night", joinColumns = @JoinColumn(name = "reservation_id"))
    @OrderBy("nightDate")
    private List<ReservationNight> nights = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "reservation_adjustment", joinColumns = @JoinColumn(name = "reservation_id"))
    private List<ReservationAdjustment> adjustments = new ArrayList<>();

    @OneToMany(cascade = CascadeType.PERSIST)
    @JoinColumn(name = "reservation_id", nullable = false, updatable = false)
    @OrderBy("changedAt")
    private List<ReservationHistory> history = new ArrayList<>();

    protected Reservation() {
    }

    /**
     * Rezervasyon {@code PENDING} açılır ve oda {@code holdExpiresAt} anına kadar tutulur.
     * Fiyat {@link #applyPricing} ile ayrıca yazılır.
     */
    public Reservation(String code, RoomType roomType, Room room, Guest guest, StayPeriod stay, int guestCount,
                       Instant holdExpiresAt, UUID createdBy, Instant now) {
        this.code = Checks.text(code, 20, "Rezervasyon kodu");
        this.roomType = Checks.required(roomType, "Oda tipi boş olamaz");
        this.hotel = roomType.getHotel();
        this.guest = Checks.required(guest, "Misafir boş olamaz");
        if (!guest.belongsTo(hotel.getChain())) {
            throw DomainException.invalid("Misafir bu otelin zincirine ait değil");
        }
        assignRoom(Checks.required(room, "Oda boş olamaz"));
        this.stay = Checks.required(stay, "Tarihler boş olamaz");
        if (!roomType.fits(guestCount)) {
            throw DomainException.invalid("Kişi sayısı oda kapasitesini aşıyor (en fazla " + roomType.getCapacity() + ")");
        }
        this.guestCount = guestCount;
        if (!Checks.required(holdExpiresAt, "Bekleme süresi boş olamaz").isAfter(now)) {
            throw DomainException.invalid("Bekleme süresi gelecekte olmalı");
        }
        this.holdExpiresAt = holdExpiresAt;
        this.createdBy = Checks.required(createdBy, "Oluşturan kullanıcı boş olamaz");
        moveTo(ReservationStatus.PENDING, createdBy, now, null);
    }

    // --- Fiyat ---

    /** Geceler konaklamanın tüm gecelerini sırayla kapsamalı. Tarih değişikliğinde yeniden çağrılır. */
    public void applyPricing(List<ReservationNight> nights, List<ReservationAdjustment> adjustments) {
        requireStatus("Fiyat yalnızca aktif rezervasyonda değişebilir",
                ReservationStatus.PENDING, ReservationStatus.CONFIRMED);
        List<LocalDate> dates = nights.stream().map(ReservationNight::nightDate).sorted().toList();
        if (!dates.equals(stay.nightDates())) {
            throw DomainException.invalid("Fiyat satırları konaklamanın gecelerini birebir kapsamalı");
        }
        if (adjustments.stream().map(ReservationAdjustment::ruleType).distinct().count() != adjustments.size()) {
            throw DomainException.invalid("Aynı indirim türü birden fazla uygulanamaz");
        }
        BigDecimal newSubtotal = nights.stream().map(ReservationNight::price).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal newTotal = adjustments.stream().map(ReservationAdjustment::amount).reduce(newSubtotal, BigDecimal::add);
        if (newTotal.signum() < 0) {
            throw DomainException.invalid("Toplam tutar negatif olamaz");
        }
        this.nights.clear();
        this.nights.addAll(nights);
        this.adjustments.clear();
        this.adjustments.addAll(adjustments);
        this.subtotal = Checks.money(newSubtotal);
        this.totalPrice = Checks.money(newTotal);
    }

    public boolean isPriced() {
        return !nights.isEmpty();
    }

    /**
     * İlk gecenin indirimler düşüldükten sonraki ücreti: {@code ilk gece × toplam / ara toplam}, kuruşa yuvarlanır.
     * Geç iptal ve gelmemede kesilen tutardır.
     */
    public BigDecimal firstNightCharge() {
        if (nights.isEmpty() || subtotal.signum() == 0) {
            return Checks.money(BigDecimal.ZERO);
        }
        return nights.getFirst().price().multiply(totalPrice).divide(subtotal, 2, RoundingMode.HALF_UP);
    }

    /**
     * Tarih, oda tipi veya kişi sayısı değişikliği. Ödeme bekleyen rezervasyonun süresi uzamaz. Fiyat ardından
     * {@link #applyPricing} ile yeniden yazılmalıdır.
     */
    public void reschedule(RoomType newRoomType, Room newRoom, StayPeriod newStay, int newGuestCount, UUID by,
                           Instant now) {
        requireStatus("Yalnızca aktif ve giriş yapılmamış rezervasyon değiştirilebilir",
                ReservationStatus.PENDING, ReservationStatus.CONFIRMED);
        if (isHoldExpired(now)) {
            throw new DomainException(DomainException.HOLD_EXPIRED, "Ödeme süresi doldu");
        }
        Checks.required(newRoomType, "Oda tipi boş olamaz");
        if (!newRoomType.getHotel().equals(hotel)) {
            throw DomainException.invalid("Rezervasyon başka bir otele taşınamaz");
        }
        if (!newRoomType.fits(newGuestCount) || !Checks.required(newRoom, "Oda boş olamaz").getRoomType().fits(newGuestCount)) {
            throw DomainException.invalid("Kişi sayısı oda kapasitesini aşıyor");
        }
        String before = stay.checkIn() + "–" + stay.checkOut() + ", " + roomType.getName() + ", oda " + room.getRoomNumber();
        assignRoom(newRoom);
        this.roomType = newRoomType;
        this.stay = Checks.required(newStay, "Tarihler boş olamaz");
        this.guestCount = newGuestCount;
        this.nights.clear();
        this.adjustments.clear();
        history.add(new ReservationHistory(status, status, by, now, "Değişti: " + before + " → " + newStay.checkIn()
                + "–" + newStay.checkOut() + ", " + newRoomType.getName() + ", oda " + newRoom.getRoomNumber()));
    }

    // --- Durum geçişleri ---

    /** Ödeme başarılı olduğunda. */
    public void confirm(UUID by, Instant now) {
        requireStatus("Yalnızca ödeme bekleyen rezervasyon onaylanabilir", ReservationStatus.PENDING);
        if (isHoldExpired(now)) {
            throw new DomainException(DomainException.HOLD_EXPIRED, "Ödeme süresi doldu");
        }
        if (!isPriced()) {
            throw new DomainException(DomainException.INVALID_STATUS, "Fiyatı hesaplanmamış rezervasyon onaylanamaz");
        }
        holdExpiresAt = null;
        moveTo(ReservationStatus.CONFIRMED, by, now, null);
    }

    public void cancel(UUID by, Instant now, String note) {
        requireStatus("Bu durumdaki rezervasyon iptal edilemez",
                ReservationStatus.PENDING, ReservationStatus.CONFIRMED);
        cancelledAt = now;
        moveTo(ReservationStatus.CANCELLED, by, now, note);
    }

    /** Zamanlanmış iş çağırır; ödenmeyen rezervasyon iptal edilir ve oda serbest kalır. */
    public void expireHold(Instant now) {
        requireStatus("Yalnızca ödeme bekleyen rezervasyonun süresi dolar", ReservationStatus.PENDING);
        if (!isHoldExpired(now)) {
            throw new DomainException(DomainException.INVALID_STATUS, "Ödeme süresi henüz dolmadı");
        }
        cancelledAt = now;
        moveTo(ReservationStatus.CANCELLED, null, now, "Ödeme süresi doldu");
    }

    /** Giriş günü ile çıkış günü arasında (çıkış günü hariç) yapılabilir. */
    public void checkIn(LocalDate today, UUID by, Instant now) {
        requireStatus("Yalnızca onaylı rezervasyona giriş yapılabilir", ReservationStatus.CONFIRMED);
        if (!stay.includesNight(today)) {
            throw new DomainException(DomainException.INVALID_STATUS, "Giriş yalnızca konaklama tarihlerinde yapılabilir");
        }
        if (!room.isSellable()) {
            throw new DomainException(DomainException.INVALID_STATUS, "Oda kullanıma açık değil");
        }
        actualCheckInAt = now;
        moveTo(ReservationStatus.CHECKED_IN, by, now, null);
    }

    /** Erken çıkışta kalan geceler satışa açılır. */
    public void checkOut(UUID by, Instant now) {
        requireStatus("Yalnızca konaklayan misafir çıkış yapabilir", ReservationStatus.CHECKED_IN);
        actualCheckOutAt = now;
        moveTo(ReservationStatus.CHECKED_OUT, by, now, null);
    }

    /** Giriş günü geçtiği halde misafir gelmediyse. */
    public void markNoShow(LocalDate today, UUID by, Instant now) {
        requireStatus("Yalnızca onaylı rezervasyon gelmedi olarak işaretlenebilir", ReservationStatus.CONFIRMED);
        if (!today.isAfter(stay.checkIn())) {
            throw new DomainException(DomainException.INVALID_STATUS, "Giriş günü henüz geçmedi");
        }
        moveTo(ReservationStatus.NO_SHOW, by, now, null);
    }

    /** Personel misafiri aynı oteldeki başka bir odaya alır. Fiyat değişmez. */
    public void changeRoom(Room newRoom, UUID by, Instant now) {
        requireStatus("Kapanmış rezervasyonun odası değiştirilemez",
                ReservationStatus.PENDING, ReservationStatus.CONFIRMED, ReservationStatus.CHECKED_IN);
        if (!Checks.required(newRoom, "Oda boş olamaz").getRoomType().fits(guestCount)) {
            throw DomainException.invalid("Yeni oda kişi sayısı için yeterli değil");
        }
        Room previous = room;
        assignRoom(newRoom);
        history.add(new ReservationHistory(status, status, by, now,
                "Oda değişti: " + previous.getRoomNumber() + " → " + newRoom.getRoomNumber()));
    }

    public boolean isHoldExpired(Instant now) {
        return status == ReservationStatus.PENDING && !now.isBefore(holdExpiresAt);
    }

    private void assignRoom(Room room) {
        if (!room.getHotel().equals(hotel)) {
            throw DomainException.invalid("Oda bu otele ait değil");
        }
        if (!room.isSellable()) {
            throw DomainException.invalid("Oda kullanıma açık değil");
        }
        this.room = room;
    }

    private void requireStatus(String message, ReservationStatus... allowed) {
        if (!Set.of(allowed).contains(status)) {
            throw new DomainException(DomainException.INVALID_STATUS, message + " (mevcut durum: " + status + ")");
        }
    }

    private void moveTo(ReservationStatus next, UUID by, Instant now, String note) {
        history.add(new ReservationHistory(status, next, by, now, note));
        status = next;
    }

    public String getCode() {
        return code;
    }

    public Hotel getHotel() {
        return hotel;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public Room getRoom() {
        return room;
    }

    public Guest getGuest() {
        return guest;
    }

    public StayPeriod getStay() {
        return stay;
    }

    public int getGuestCount() {
        return guestCount;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }

    public Instant getHoldExpiresAt() {
        return holdExpiresAt;
    }

    public Instant getActualCheckInAt() {
        return actualCheckInAt;
    }

    public Instant getActualCheckOutAt() {
        return actualCheckOutAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public List<ReservationNight> getNights() {
        return Collections.unmodifiableList(nights);
    }

    public List<ReservationAdjustment> getAdjustments() {
        return Collections.unmodifiableList(adjustments);
    }

    public List<ReservationHistory> getHistory() {
        return Collections.unmodifiableList(history);
    }
}
