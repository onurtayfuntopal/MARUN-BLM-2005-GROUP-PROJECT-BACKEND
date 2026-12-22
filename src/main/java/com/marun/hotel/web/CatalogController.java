package com.marun.hotel.web;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Provinces;
import com.marun.hotel.domain.pricing.PriceQuote;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.service.AvailabilityService;
import com.marun.hotel.service.AvailabilityService.Offer;
import com.marun.hotel.service.HotelService;
import com.marun.hotel.service.MediaImage;
import com.marun.hotel.service.MediaService;
import com.marun.hotel.service.RoomService;
import com.marun.hotel.service.Views.HotelView;
import com.marun.hotel.service.Views.RoomTypeView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Herkese açık otel araması, müsaitlik ve fiyat teklifi. Giriş yapılmışsa sadakat indirimi de yansır. */
@RestController
@RequestMapping(Api.V1)
@Tag(name = "Arama", description = "Herkese açık; giriş gerekmez")
public class CatalogController {

    public record RoomTypeDetail(RoomTypeView roomType, List<MediaImage> images) {
    }

    public record HotelDetail(HotelView hotel, List<MediaImage> images, List<RoomTypeDetail> roomTypes) {
    }

    public record QuoteRequest(
            @NotNull UUID roomTypeId,
            @Schema(example = "2027-05-30") @NotNull LocalDate checkIn,
            @Schema(example = "2027-06-03") @NotNull LocalDate checkOut,
            @Schema(example = "2") @Min(1) int guests) {
    }

    private final HotelService hotels;
    private final RoomService rooms;
    private final MediaService media;
    private final AvailabilityService availability;

    public CatalogController(HotelService hotels, RoomService rooms, MediaService media,
                             AvailabilityService availability) {
        this.hotels = hotels;
        this.rooms = rooms;
        this.media = media;
        this.availability = availability;
    }

    @GetMapping("/cities")
    @Operation(summary = "Şehirler", description = "Otel açılabilecek 81 il, Türkçe alfabe sırasıyla.")
    public List<String> cities() {
        return Provinces.ALL;
    }

    @GetMapping("/hotels")
    @Operation(summary = "Oteller", description = """
            Şehir verilirse o şehirdeki oteller (büyük/küçük harf ve Türkçe karakter farkı gözetilmez), verilmezse \
            tüm aktif oteller döner.""")
    public List<HotelView> hotels(@Parameter(example = "İzmir") @RequestParam(required = false) String city) {
        return city == null || city.isBlank() ? hotels.listActive() : hotels.searchByCity(city);
    }

    @GetMapping("/hotels/{id}")
    @Operation(summary = "Otel detayı", description = "Otel, görselleri ve satıştaki oda tipleri.")
    public HotelDetail hotel(@PathVariable UUID id) {
        HotelView hotel = hotels.get(id);
        List<RoomTypeDetail> types = rooms.roomTypes(id).stream()
                .map(t -> new RoomTypeDetail(t, media.roomTypeImages(t.id())))
                .toList();
        return new HotelDetail(hotel, media.hotelImages(id), types);
    }

    @GetMapping("/availability")
    @Operation(summary = "Müsait oda tipleri ve fiyatları", description = """
            Şehir veya otel verilmelidir. En fazla 30 gece, en fazla 365 gün sonrası; giriş tarihi geçmişte \
            olamaz.""")
    public List<Offer> availability(
            @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
            @Parameter(example = "İzmir") @RequestParam(required = false) String city,
            @RequestParam(required = false) UUID hotelId,
            @Parameter(example = "2027-05-30") @RequestParam LocalDate checkIn,
            @Parameter(example = "2027-06-03") @RequestParam LocalDate checkOut,
            @Parameter(example = "2") @RequestParam(defaultValue = "1") int guests) {
        if (hotelId != null) {
            return availability.searchHotel(actor, hotelId, checkIn, checkOut, guests);
        }
        if (city == null || city.isBlank()) {
            throw DomainException.invalid("Şehir veya otel seçilmeli");
        }
        return availability.searchCity(actor, city, checkIn, checkOut, guests);
    }

    @PostMapping("/quotes")
    @Operation(summary = "Ayrıntılı fiyat dökümü", description = """
            Gece gece taban fiyat ve çarpanlar, ara toplam, sırayla uygulanan indirimler ve toplam. Rezervasyonda \
            bu toplam expectedTotal olarak gönderilir; fiyat değiştiyse 409 PRICE_CHANGED döner.""")
    public PriceQuote quote(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                            @Valid @RequestBody QuoteRequest request) {
        return availability.quote(actor, request.roomTypeId(), request.checkIn(), request.checkOut(),
                request.guests());
    }
}
