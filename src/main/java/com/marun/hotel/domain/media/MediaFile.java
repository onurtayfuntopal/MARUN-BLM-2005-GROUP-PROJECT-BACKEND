package com.marun.hotel.domain.media;

import com.marun.hotel.domain.common.BaseEntity;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.RoomType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import java.util.Set;

/** Otel veya oda tipi görseli. Dosya MinIO'da, bu kayıt PostgreSQL'dedir. */
@Entity
public class MediaFile extends BaseEntity {

    public static final Set<String> ALLOWED_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    public static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;
    /** Otel ve oda tipi başına ayrı ayrı. */
    public static final int MAX_PER_OWNER = 10;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Hotel hotel;

    /** Boşsa görsel otele aittir. */
    @ManyToOne(fetch = FetchType.LAZY)
    private RoomType roomType;

    private String objectKey;
    private String contentType;
    private long sizeBytes;
    private int sortOrder;

    @Column(name = "is_cover")
    private boolean cover;

    protected MediaFile() {
    }

    private MediaFile(Hotel hotel, RoomType roomType, String objectKey, String contentType, long sizeBytes) {
        this.hotel = Checks.required(hotel, "Otel boş olamaz");
        this.roomType = roomType;
        this.objectKey = Checks.text(objectKey, 255, "Dosya anahtarı");
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new DomainException(DomainException.UNSUPPORTED_FILE, "Yalnızca JPEG, PNG ve WebP görseller yüklenebilir");
        }
        this.contentType = contentType;
        if (sizeBytes <= 0 || sizeBytes > MAX_SIZE_BYTES) {
            throw new DomainException(DomainException.FILE_TOO_LARGE, "Görsel en fazla 5 MB olabilir");
        }
        this.sizeBytes = sizeBytes;
    }

    public static MediaFile forHotel(Hotel hotel, String objectKey, String contentType, long sizeBytes) {
        return new MediaFile(hotel, null, objectKey, contentType, sizeBytes);
    }

    public static MediaFile forRoomType(RoomType roomType, String objectKey, String contentType, long sizeBytes) {
        Checks.required(roomType, "Oda tipi boş olamaz");
        return new MediaFile(roomType.getHotel(), roomType, objectKey, contentType, sizeBytes);
    }

    public void moveTo(int sortOrder) {
        this.sortOrder = Checks.range(sortOrder, 0, 1000, "Sıra");
    }

    /** Diğer kapak görselinin kapaklığını kaldırmak servis katmanının işidir. */
    public void markAsCover() {
        cover = true;
    }

    public void unmarkAsCover() {
        cover = false;
    }

    /** Görsel otelin kendisine mi ait (oda tipine değil)? */
    public boolean isHotelImage() {
        return roomType == null;
    }

    public Hotel getHotel() {
        return hotel;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isCover() {
        return cover;
    }
}
