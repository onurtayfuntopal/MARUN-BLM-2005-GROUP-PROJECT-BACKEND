package com.marun.hotel.service;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.media.FileStorage;
import com.marun.hotel.domain.media.ImageType;
import com.marun.hotel.domain.media.MediaFile;
import com.marun.hotel.persistence.HotelRepository;
import com.marun.hotel.persistence.MediaFileRepository;
import com.marun.hotel.persistence.RoomTypeRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Permission;
import com.marun.hotel.security.Target;
import jakarta.persistence.EntityManager;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Otel ve oda tipi görselleri.
 *
 * <p>PostgreSQL ile MinIO ortak transaction paylaşmaz; MinIO işlemleri transaction'ın sonucuna bağlanır:
 * <ul>
 *   <li>Yükleme: dosya önce MinIO'ya yazılır. Transaction geri alınırsa (commit hatası dahil) dosya silinir.</li>
 *   <li>Silme: kayıt önce veritabanından silinir; dosya ancak commit başarılı olursa MinIO'dan silinir.
 *       Bu silme başarısız olursa dosya sahipsiz kalır ve loglanır, kullanıcı kırık görsel görmez.</li>
 * </ul>
 *
 * <p>Aynı otelin görsel işlemleri otel satırı kilitlenerek sıraya sokulur; böylece eş zamanlı yüklemeler
 * sınırı aşamaz ve kapak seçimi çakışmaz.
 *
 * <p>Görselleri listelemek herkese açıktır. Değiştirmek için otelde {@link Permission#HOTEL_EDIT} yetkisi gerekir.
 */
@Service
@Transactional
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    private final HotelRepository hotels;
    private final RoomTypeRepository roomTypes;
    private final MediaFileRepository mediaFiles;
    private final FileStorage storage;
    private final EntityManager em;
    private final AccessPolicy policy;

    public MediaService(HotelRepository hotels, RoomTypeRepository roomTypes, MediaFileRepository mediaFiles,
                        FileStorage storage, EntityManager em, AccessPolicy policy) {
        this.policy = policy;
        this.hotels = hotels;
        this.roomTypes = roomTypes;
        this.mediaFiles = mediaFiles;
        this.storage = storage;
        this.em = em;
    }

    // --- Okuma ---

    @Transactional(readOnly = true)
    public List<MediaImage> hotelImages(UUID hotelId) {
        return view(mediaFiles.findByHotelIdAndRoomTypeIsNullOrderBySortOrderAscCreatedAtAsc(hotelId));
    }

    @Transactional(readOnly = true)
    public List<MediaImage> roomTypeImages(UUID roomTypeId) {
        return view(mediaFiles.findByRoomTypeIdOrderBySortOrderAscCreatedAtAsc(roomTypeId));
    }

    // --- Yükleme ---

    /** Dosyanın boyutu ve türü içeriğinden belirlenir; dosya adı ve istemcinin bildirdiği tür kullanılmaz. */
    public MediaImage uploadHotelImage(CurrentUser actor, UUID hotelId, InputStream content) {
        Hotel hotel = lockHotel(actor, hotelId);
        List<MediaFile> existing = mediaFiles.findByHotelIdAndRoomTypeIsNullOrderBySortOrderAscCreatedAtAsc(hotelId);
        return upload(existing, "hotels/" + hotel.getId(), content,
                (key, type, size) -> MediaFile.forHotel(hotel, key, type, size));
    }

    public MediaImage uploadRoomTypeImage(CurrentUser actor, UUID roomTypeId, InputStream content) {
        RoomType roomType = roomTypes.findById(roomTypeId).orElseThrow(() -> DomainException.notFound("Oda tipi"));
        lockHotel(actor, roomType.getHotel().getId());
        List<MediaFile> existing = mediaFiles.findByRoomTypeIdOrderBySortOrderAscCreatedAtAsc(roomTypeId);
        return upload(existing, "hotels/" + roomType.getHotel().getId() + "/room-types/" + roomType.getId(), content,
                (key, type, size) -> MediaFile.forRoomType(roomType, key, type, size));
    }

    private MediaImage upload(List<MediaFile> existing, String folder, InputStream content, MediaFactory factory) {
        if (existing.size() >= MediaFile.MAX_PER_OWNER) {
            throw new DomainException(DomainException.MEDIA_LIMIT,
                    "En fazla " + MediaFile.MAX_PER_OWNER + " görsel yüklenebilir");
        }
        byte[] bytes = readLimited(content);
        ImageType type = ImageType.detect(bytes).orElseThrow(() -> new DomainException(
                DomainException.UNSUPPORTED_FILE, "Yalnızca JPEG, PNG ve WebP görseller yüklenebilir"));
        String key = folder + "/" + UUID.randomUUID() + "." + type.extension();

        MediaFile file = factory.create(key, type.contentType(), bytes.length);
        file.moveTo(existing.isEmpty() ? 0 : existing.getLast().getSortOrder() + 1);
        if (existing.stream().noneMatch(MediaFile::isCover)) {
            file.markAsCover();
        }

        storage.store(key, new ByteArrayInputStream(bytes), bytes.length, type.contentType());
        afterRollback(() -> deleteQuietly(key, "geri alınan yükleme"));
        mediaFiles.saveAndFlush(file);
        return view(file);
    }

    /** En fazla sınır + 1 bayt okur; böylece büyük bir dosyanın tamamı belleğe alınmaz. */
    private static byte[] readLimited(InputStream content) {
        if (content == null) {
            throw DomainException.invalid("Dosya boş olamaz");
        }
        try (content) {
            byte[] bytes = content.readNBytes((int) MediaFile.MAX_SIZE_BYTES + 1);
            if (bytes.length == 0) {
                throw DomainException.invalid("Dosya boş olamaz");
            }
            if (bytes.length > MediaFile.MAX_SIZE_BYTES) {
                throw new DomainException(DomainException.FILE_TOO_LARGE, "Görsel en fazla 5 MB olabilir");
            }
            return bytes;
        } catch (IOException e) {
            throw new UncheckedIOException("Yüklenen dosya okunamadı", e);
        }
    }

    // --- Silme, sıralama, kapak ---

    /** Kapak silinirse sıradaki ilk görsel kapak olur. Kalan görsellerin sırası 0'dan yeniden numaralanır. */
    public void delete(CurrentUser actor, UUID mediaId) {
        MediaFile file = lockedMedia(actor, mediaId);
        String key = file.getObjectKey();
        boolean wasCover = file.isCover();

        mediaFiles.delete(file);
        em.flush();
        List<MediaFile> remaining = mediaFiles.findSiblings(file);
        renumber(remaining);
        if (wasCover && !remaining.isEmpty()) {
            remaining.getFirst().markAsCover();
        }
        afterCommit(() -> deleteQuietly(key, "silinen görsel"));
    }

    /** Verilen liste, sahibin bütün görsellerini tam olarak bir kez içermelidir. */
    public List<MediaImage> reorder(CurrentUser actor, UUID anyMediaOfOwner, List<UUID> orderedIds) {
        MediaFile reference = lockedMedia(actor, anyMediaOfOwner);
        List<MediaFile> siblings = mediaFiles.findSiblings(reference);
        List<UUID> current = siblings.stream().map(MediaFile::getId).toList();
        if (orderedIds == null || orderedIds.size() != current.size()
                || !new HashSet<>(orderedIds).equals(new HashSet<>(current))) {
            throw DomainException.invalid("Sıralama listesi görsellerin tamamını birer kez içermeli");
        }
        siblings.forEach(f -> f.moveTo(orderedIds.indexOf(f.getId())));
        siblings.sort((a, b) -> Integer.compare(a.getSortOrder(), b.getSortOrder()));
        return view(siblings);
    }

    public MediaImage setCover(CurrentUser actor, UUID mediaId) {
        MediaFile file = lockedMedia(actor, mediaId);
        if (!file.isCover()) {
            mediaFiles.findSiblings(file).stream().filter(MediaFile::isCover).forEach(MediaFile::unmarkAsCover);
            // Tek kapak indeksi: eski kapak kaldırılmadan yenisi yazılamaz.
            em.flush();
            file.markAsCover();
        }
        return view(file);
    }

    // --- Yardımcılar ---

    /** Yetkiyi kontrol eder, sonra oteli kilitler. Yetkisiz kullanıcı kilit beklemez. */
    private Hotel lockHotel(CurrentUser actor, UUID hotelId) {
        Hotel hotel = hotels.findById(hotelId).orElseThrow(() -> DomainException.notFound("Otel"));
        policy.require(actor, Permission.HOTEL_EDIT, Target.hotel(hotel.getChain().getId(), hotel.getId()));
        return hotels.findByIdForUpdate(hotelId).orElseThrow(() -> DomainException.notFound("Otel"));
    }

    private MediaFile lockedMedia(CurrentUser actor, UUID mediaId) {
        MediaFile file = mediaFiles.findById(mediaId).orElseThrow(() -> DomainException.notFound("Görsel"));
        lockHotel(actor, file.getHotel().getId());
        em.refresh(file);
        return file;
    }

    private static void renumber(List<MediaFile> files) {
        for (int i = 0; i < files.size(); i++) {
            files.get(i).moveTo(i);
        }
    }

    private void deleteQuietly(String key, String reason) {
        try {
            storage.delete(key);
        } catch (RuntimeException e) {
            log.warn("Sahipsiz MinIO nesnesi kaldı ({}): {}", reason, key, e);
        }
    }

    private static void afterRollback(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    action.run();
                }
            }
        });
    }

    private static void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private MediaImage view(MediaFile file) {
        return MediaImage.of(file, storage.publicUrl(file.getObjectKey()));
    }

    private List<MediaImage> view(List<MediaFile> files) {
        return files.stream().map(this::view).toList();
    }

    @FunctionalInterface
    private interface MediaFactory {
        MediaFile create(String key, String contentType, long sizeBytes);
    }
}
