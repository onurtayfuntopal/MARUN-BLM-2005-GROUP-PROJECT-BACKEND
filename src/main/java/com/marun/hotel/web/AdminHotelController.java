package com.marun.hotel.web;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.RoomStatus;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.service.ChainService;
import com.marun.hotel.service.HotelService;
import com.marun.hotel.service.HotelService.HotelDetails;
import com.marun.hotel.service.MediaImage;
import com.marun.hotel.service.MediaService;
import com.marun.hotel.service.RoomService;
import com.marun.hotel.service.RoomService.RoomTypeDetails;
import com.marun.hotel.service.Views.AmenityView;
import com.marun.hotel.service.Views.ChainView;
import com.marun.hotel.service.Views.HotelView;
import com.marun.hotel.service.Views.RoomTypeView;
import com.marun.hotel.service.Views.RoomView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Zincir, otel, oda tipi, oda ve görsel yönetimi. Yetki ve kapsam kontrolü servislerdedir: yanlış rol 403,
 * kapsam dışı kayıt 404.
 */
@RestController
@RequestMapping(Api.V1 + "/admin")
@SecurityRequirement(name = "bearer")
@Tag(name = "Yönetim: otel", description = "Zincir, otel, oda ve görseller")
public class AdminHotelController {

    public record ChainRequest(@Schema(example = "Lale Otelleri") @NotBlank @Size(max = 150) String name) {
    }

    /** Verilmeyen alan değişmez. */
    public record ChainUpdateRequest(@Size(max = 150) String name, Boolean active) {
    }

    public record HotelCreateRequest(
            @NotNull UUID chainId,
            @Schema(example = "Lale Kordon") @NotBlank @Size(max = 150) String name,
            @Schema(example = "İzmir", description = "Türkiye'nin 81 ilinden biri") @NotBlank @Size(max = 100) String city,
            @Schema(example = "Alsancak, Kordon Boyu") @NotBlank @Size(max = 300) String address,
            @Size(max = 30) String phone,
            @Size(max = 254) String email,
            @Schema(example = "4") @Min(1) @Max(5) int starRating,
            @Schema(example = "14:00") LocalTime checkInTime,
            @Schema(example = "12:00") LocalTime checkOutTime) {
    }

    /** Verilmeyen alan değişmez. */
    public record HotelUpdateRequest(
            @Size(max = 150) String name,
            @Schema(description = "Türkiye'nin 81 ilinden biri") @Size(max = 100) String city,
            @Size(max = 300) String address,
            @Size(max = 30) String phone,
            @Size(max = 254) String email,
            @Min(1) @Max(5) Integer starRating,
            LocalTime checkInTime,
            LocalTime checkOutTime,
            Boolean active) {
    }

    public record RoomTypeRequest(
            @Schema(example = "Deniz Manzaralı Standart") @NotBlank @Size(max = 100) String name,
            @Size(max = 2000) String description,
            @Schema(example = "1000.00") @NotNull @DecimalMin("0.01") BigDecimal basePrice,
            @Schema(example = "2") @Min(1) @Max(RoomType.MAX_CAPACITY) int capacity,
            Set<UUID> amenityIds) {
    }

    /** Verilmeyen alan değişmez. Fiyat değişikliği yalnızca yeni rezervasyonları etkiler. */
    public record RoomTypeUpdateRequest(
            @Size(max = 100) String name,
            @Size(max = 2000) String description,
            @DecimalMin("0.01") BigDecimal basePrice,
            @Min(1) @Max(RoomType.MAX_CAPACITY) Integer capacity,
            Set<UUID> amenityIds,
            Boolean active) {
    }

    public record RoomCreateRequest(
            @NotNull UUID roomTypeId,
            @Schema(example = "101") @NotBlank @Size(max = 10) String roomNumber,
            @Schema(example = "1") int floor) {
    }

    public record RoomUpdateRequest(@NotNull UUID roomTypeId) {
    }

    public record RoomStatusRequest(@Schema(example = "OUT_OF_SERVICE", allowableValues = {"ACTIVE", "OUT_OF_SERVICE"})
                                    @NotNull RoomStatus status) {
    }

    public record MediaOrderRequest(@NotEmpty List<UUID> order) {
    }

    public record MediaUpdateRequest(@Schema(description = "Kapak görseli yap") @NotNull Boolean cover) {
    }

    private final ChainService chains;
    private final HotelService hotels;
    private final RoomService rooms;
    private final MediaService media;

    public AdminHotelController(ChainService chains, HotelService hotels, RoomService rooms, MediaService media) {
        this.chains = chains;
        this.hotels = hotels;
        this.rooms = rooms;
        this.media = media;
    }

    // --- Zincirler ---

    @GetMapping("/chains")
    @Operation(summary = "Yönetilen zincirler", description = "Süper admin hepsini, zincir yöneticisi kendi zincirini görür.")
    public List<ChainView> chains(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor) {
        return chains.listManaged(actor);
    }

    @PostMapping("/chains")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Zincir oluşturma (süper admin)", description = "Varsayılan fiyat kuralları zincire kopyalanır.")
    public ChainView createChain(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                 @Valid @RequestBody ChainRequest request) {
        return chains.create(actor, request.name());
    }

    @PatchMapping("/chains/{id}")
    @Operation(summary = "Zincir güncelleme", description = "Ad: zincir yöneticisi; aktiflik: süper admin.")
    public ChainView updateChain(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                 @PathVariable UUID id, @Valid @RequestBody ChainUpdateRequest request) {
        if (request.name() == null && request.active() == null) {
            throw DomainException.invalid("Değiştirilecek bir alan verilmeli");
        }
        ChainView result = null;
        if (request.name() != null) {
            result = chains.rename(actor, id, request.name());
        }
        if (request.active() != null) {
            result = chains.setActive(actor, id, request.active());
        }
        return result;
    }

    // --- Oteller ---

    @GetMapping("/hotels")
    @Operation(summary = "Yönetilen oteller", description = "Pasif oteller dahil.")
    public List<HotelView> hotels(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor) {
        return hotels.listManaged(actor);
    }

    @GetMapping("/hotels/{id}")
    @Operation(summary = "Otel (yönetim)")
    public HotelView hotel(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                           @PathVariable UUID id) {
        return hotels.getManaged(actor, id);
    }

    @PostMapping("/hotels")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Otel oluşturma (zincir yöneticisi)")
    public HotelView createHotel(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                 @Valid @RequestBody HotelCreateRequest r) {
        return hotels.create(actor, r.chainId(), new HotelDetails(r.name(), r.city(), r.address(), r.phone(),
                r.email(), r.starRating(), r.checkInTime(), r.checkOutTime()));
    }

    @PatchMapping("/hotels/{id}")
    @Operation(summary = "Otel güncelleme", description = "Bilgiler: otel müdürü; aktiflik: zincir yöneticisi.")
    public HotelView updateHotel(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                 @PathVariable UUID id, @Valid @RequestBody HotelUpdateRequest r) {
        HotelView result = null;
        if (r.name() != null || r.city() != null || r.address() != null || r.phone() != null || r.email() != null
                || r.starRating() != null || r.checkInTime() != null || r.checkOutTime() != null) {
            HotelView current = hotels.getManaged(actor, id);
            result = hotels.update(actor, id, new HotelDetails(
                    or(r.name(), current.name()), or(r.city(), current.city()), or(r.address(), current.address()),
                    or(r.phone(), current.phone()), or(r.email(), current.email()),
                    or(r.starRating(), current.starRating()), or(r.checkInTime(), current.checkInTime()),
                    or(r.checkOutTime(), current.checkOutTime())));
        }
        if (r.active() != null) {
            result = hotels.setActive(actor, id, r.active());
        }
        if (result == null) {
            throw DomainException.invalid("Değiştirilecek bir alan verilmeli");
        }
        return result;
    }

    // --- Oda tipleri ---

    @GetMapping("/hotels/{id}/room-types")
    @Operation(summary = "Otelin oda tipleri", description = "Pasifler dahil.")
    public List<RoomTypeView> roomTypes(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                        @PathVariable UUID id) {
        return rooms.roomTypesForStaff(actor, id);
    }

    @PostMapping("/hotels/{id}/room-types")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Oda tipi oluşturma")
    public RoomTypeView createRoomType(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                       @PathVariable UUID id, @Valid @RequestBody RoomTypeRequest r) {
        return rooms.createRoomType(actor, id, new RoomTypeDetails(r.name(), r.description(), r.basePrice(),
                r.capacity(), r.amenityIds()));
    }

    @PatchMapping("/room-types/{id}")
    @Operation(summary = "Oda tipi güncelleme")
    public RoomTypeView updateRoomType(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                       @PathVariable UUID id, @Valid @RequestBody RoomTypeUpdateRequest r) {
        RoomTypeView result = null;
        if (r.name() != null || r.description() != null || r.basePrice() != null || r.capacity() != null
                || r.amenityIds() != null) {
            RoomTypeView current = rooms.roomTypeForStaff(actor, id);
            result = rooms.updateRoomType(actor, id, new RoomTypeDetails(or(r.name(), current.name()),
                    or(r.description(), current.description()), or(r.basePrice(), current.basePrice()),
                    or(r.capacity(), current.capacity()), r.amenityIds()));
        }
        if (r.active() != null) {
            result = rooms.setRoomTypeActive(actor, id, r.active());
        }
        if (result == null) {
            throw DomainException.invalid("Değiştirilecek bir alan verilmeli");
        }
        return result;
    }

    @GetMapping("/amenities")
    @Operation(summary = "Oda özellikleri", description = "Oda tipi oluşturur ve güncellerken amenityIds için.")
    public List<AmenityView> amenities() {
        return rooms.amenities();
    }

    // --- Odalar ---

    @GetMapping("/hotels/{id}/rooms")
    @Operation(summary = "Otelin odaları ve durumları", description = "Resepsiyon ve üstü.")
    public List<RoomView> rooms(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                @PathVariable UUID id) {
        return rooms.rooms(actor, id);
    }

    @PostMapping("/hotels/{id}/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Oda ekleme")
    public RoomView createRoom(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                               @PathVariable UUID id, @Valid @RequestBody RoomCreateRequest r) {
        return rooms.createRoom(actor, id, r.roomTypeId(), r.roomNumber(), r.floor());
    }

    @PatchMapping("/rooms/{id}")
    @Operation(summary = "Odanın tipini değiştirme", description = "Süren veya gelecek rezervasyonu olan oda değiştirilemez.")
    public RoomView updateRoom(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                               @PathVariable UUID id, @Valid @RequestBody RoomUpdateRequest r) {
        return rooms.changeRoomType(actor, id, r.roomTypeId());
    }

    @PostMapping("/rooms/{id}/status")
    @Operation(summary = "Bakıma alma veya geri açma", description = """
            Resepsiyon ve üstü. Süren veya gelecek rezervasyonu olan oda bakıma alınamaz (409 INVALID_STATUS); \
            önce rezervasyonlar başka odaya taşınır.""")
    public RoomView roomStatus(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                               @PathVariable UUID id, @Valid @RequestBody RoomStatusRequest r) {
        return switch (r.status()) {
            case OUT_OF_SERVICE -> rooms.putOutOfService(actor, id);
            case ACTIVE -> rooms.returnToService(actor, id);
            case PASSIVE -> throw DomainException.invalid("Durum ACTIVE veya OUT_OF_SERVICE olmalı");
        };
    }

    // --- Görseller ---

    @GetMapping("/hotels/{id}/media")
    @Operation(summary = "Otel görselleri")
    public List<MediaImage> hotelMedia(@PathVariable UUID id) {
        return media.hotelImages(id);
    }

    @PostMapping(path = "/hotels/{id}/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Otel görseli yükleme", description = """
            JPEG, PNG veya WebP; en fazla 5 MB (413 FILE_TOO_LARGE), en fazla 10 görsel. Tür dosya içeriğinden \
            anlaşılır (415 UNSUPPORTED_FILE).""")
    public MediaImage uploadHotelMedia(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                       @PathVariable UUID id, @RequestPart("file") MultipartFile file)
            throws IOException {
        try (InputStream content = file.getInputStream()) {
            return media.uploadHotelImage(actor, id, content);
        }
    }

    @PatchMapping("/hotels/{id}/media")
    @Operation(summary = "Otel görsellerini sıralama", description = "Liste bütün görselleri birer kez içermeli.")
    public List<MediaImage> orderHotelMedia(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                            @PathVariable UUID id, @Valid @RequestBody MediaOrderRequest r) {
        requireOwner(media.hotelImages(id), r.order());
        return media.reorder(actor, r.order().getFirst(), r.order());
    }

    @GetMapping("/room-types/{id}/media")
    @Operation(summary = "Oda tipi görselleri")
    public List<MediaImage> roomTypeMedia(@PathVariable UUID id) {
        return media.roomTypeImages(id);
    }

    @PostMapping(path = "/room-types/{id}/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Oda tipi görseli yükleme")
    public MediaImage uploadRoomTypeMedia(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                          @PathVariable UUID id, @RequestPart("file") MultipartFile file)
            throws IOException {
        try (InputStream content = file.getInputStream()) {
            return media.uploadRoomTypeImage(actor, id, content);
        }
    }

    @PatchMapping("/room-types/{id}/media")
    @Operation(summary = "Oda tipi görsellerini sıralama")
    public List<MediaImage> orderRoomTypeMedia(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                               @PathVariable UUID id, @Valid @RequestBody MediaOrderRequest r) {
        requireOwner(media.roomTypeImages(id), r.order());
        return media.reorder(actor, r.order().getFirst(), r.order());
    }

    @PatchMapping("/media/{id}")
    @Operation(summary = "Kapak görseli yapma")
    public MediaImage updateMedia(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                  @PathVariable UUID id, @Valid @RequestBody MediaUpdateRequest r) {
        if (!r.cover()) {
            throw DomainException.invalid("Kapak kaldırılamaz; başka bir görsel kapak yapılır");
        }
        return media.setCover(actor, id);
    }

    @DeleteMapping("/media/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Görsel silme")
    public void deleteMedia(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                            @PathVariable UUID id) {
        media.delete(actor, id);
    }

    /** Adresteki otelin veya oda tipinin görseli olmayan bir kimlik başka bir kaydı sıralamasın. */
    private static void requireOwner(List<MediaImage> images, List<UUID> order) {
        if (images.stream().noneMatch(i -> i.id().equals(order.getFirst()))) {
            throw DomainException.notFound("Görsel");
        }
    }

    private static <T> T or(T value, T fallback) {
        return value != null ? value : fallback;
    }
}
