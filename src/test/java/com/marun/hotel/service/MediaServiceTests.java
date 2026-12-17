package com.marun.hotel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.TestcontainersConfiguration;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.media.MediaFile;
import com.marun.hotel.persistence.HotelChainRepository;
import com.marun.hotel.persistence.HotelRepository;
import com.marun.hotel.persistence.RoomTypeRepository;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Grant;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gerçek PostgreSQL ve MinIO ile. Sınıf transaction'lı değildir: commit sonrası MinIO işlemleri ancak
 * gerçek commit'le çalışır. Bu yüzden oluşturulan kayıtlar her testten sonra elle silinir.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class MediaServiceTests {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final CurrentUser ADMIN = new CurrentUser(UUID.randomUUID(), "admin@test.example", false,
            List.of(Grant.superAdmin()));

    @Autowired private MediaService media;
    @Autowired private HotelChainRepository chains;
    @Autowired private HotelRepository hotels;
    @Autowired private RoomTypeRepository roomTypes;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private HotelChain chain;
    private Hotel hotel;
    private RoomType suite;

    @BeforeEach
    void createHotel() {
        chain = chains.save(new HotelChain("Görsel Test " + UUID.randomUUID()));
        hotel = hotels.save(new Hotel(chain, "Görsel Otel", "İzmir", "Konak", 4));
        suite = roomTypes.save(new RoomType(hotel, "Suit", new BigDecimal("3000"), 4));
    }

    @AfterEach
    void deleteHotel() {
        jdbc.update("DELETE FROM media_file WHERE hotel_id = ?", hotel.getId());
        jdbc.update("DELETE FROM room_type WHERE hotel_id = ?", hotel.getId());
        jdbc.update("DELETE FROM hotel WHERE id = ?", hotel.getId());
        jdbc.update("DELETE FROM hotel_chain WHERE id = ?", chain.getId());
    }

    @Test
    void uploadedImageIsPubliclyReadableUntilDeleted() throws Exception {
        byte[] png = png(1000);

        MediaImage image = media.uploadHotelImage(ADMIN, hotel.getId(), new ByteArrayInputStream(png));

        assertThat(image.contentType()).isEqualTo("image/png");
        assertThat(image.sizeBytes()).isEqualTo(1000);
        assertThat(image.cover()).as("ilk görsel kapak olur").isTrue();
        assertThat(image.url()).contains("/test-media/hotels/" + hotel.getId() + "/").endsWith(".png");
        HttpResponse<byte[]> response = get(image.url());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(png);
        assertThat(response.headers().firstValue("Content-Type")).contains("image/png");

        media.delete(ADMIN, image.id());

        assertThat(get(image.url()).statusCode()).isNotEqualTo(200);
        assertThat(media.hotelImages(hotel.getId())).isEmpty();
    }

    @Test
    void rejectsTextFileRegardlessOfName() {
        byte[] text = "bu dosyanın adı foto.jpg ama içi metin".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> media.uploadHotelImage(ADMIN, hotel.getId(), new ByteArrayInputStream(text)))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo(DomainException.UNSUPPORTED_FILE);
        assertThat(mediaCount()).isZero();
    }

    @Test
    void rejectsFilesOverFiveMegabytesAndEmptyFiles() {
        byte[] large = png((int) MediaFile.MAX_SIZE_BYTES + 1);

        assertThatThrownBy(() -> media.uploadHotelImage(ADMIN, hotel.getId(), new ByteArrayInputStream(large)))
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo(DomainException.FILE_TOO_LARGE);
        assertThatThrownBy(() -> media.uploadHotelImage(ADMIN, hotel.getId(), new ByteArrayInputStream(new byte[0])))
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo(DomainException.VALIDATION_FAILED);

        MediaImage exact = media.uploadHotelImage(ADMIN, hotel.getId(), new ByteArrayInputStream(png((int) MediaFile.MAX_SIZE_BYTES)));
        assertThat(exact.sizeBytes()).isEqualTo(MediaFile.MAX_SIZE_BYTES);
    }

    @Test
    void limitsImagesPerHotelAndPerRoomTypeSeparately() {
        for (int i = 0; i < MediaFile.MAX_PER_OWNER; i++) {
            media.uploadHotelImage(ADMIN, hotel.getId(), new ByteArrayInputStream(png(100)));
        }

        assertThatThrownBy(() -> media.uploadHotelImage(ADMIN, hotel.getId(), new ByteArrayInputStream(png(100))))
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo(DomainException.MEDIA_LIMIT);
        MediaImage roomImage = media.uploadRoomTypeImage(ADMIN, suite.getId(), new ByteArrayInputStream(png(100)));

        assertThat(roomImage.cover()).as("oda tipinin kendi kapağı").isTrue();
        assertThat(roomImage.url()).contains("/room-types/" + suite.getId() + "/");
        assertThat(media.hotelImages(hotel.getId())).hasSize(MediaFile.MAX_PER_OWNER)
                .extracting(MediaImage::sortOrder).containsExactly(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(media.roomTypeImages(suite.getId())).containsExactly(roomImage);
    }

    @Test
    void deletingCoverPromotesNextImageAndRenumbers() {
        MediaImage first = upload();
        MediaImage second = upload();
        MediaImage third = upload();

        media.delete(ADMIN, first.id());

        List<MediaImage> images = media.hotelImages(hotel.getId());
        assertThat(images).extracting(MediaImage::id).containsExactly(second.id(), third.id());
        assertThat(images).extracting(MediaImage::sortOrder).containsExactly(0, 1);
        assertThat(images).extracting(MediaImage::cover).containsExactly(true, false);
    }

    @Test
    void switchesCoverAndReorders() {
        MediaImage first = upload();
        MediaImage second = upload();
        MediaImage third = upload();

        assertThat(media.setCover(ADMIN, third.id()).cover()).isTrue();
        List<MediaImage> reordered = media.reorder(ADMIN, first.id(), List.of(third.id(), first.id(), second.id()));

        assertThat(reordered).extracting(MediaImage::id).containsExactly(third.id(), first.id(), second.id());
        assertThat(media.hotelImages(hotel.getId())).extracting(MediaImage::id, MediaImage::cover).containsExactly(
                org.assertj.core.groups.Tuple.tuple(third.id(), true),
                org.assertj.core.groups.Tuple.tuple(first.id(), false),
                org.assertj.core.groups.Tuple.tuple(second.id(), false));
        assertThatThrownBy(() -> media.reorder(ADMIN, first.id(), List.of(first.id(), second.id())))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> media.reorder(ADMIN, first.id(), List.of(first.id(), first.id(), second.id())))
                .isInstanceOf(DomainException.class);
    }

    /** Veritabanı tarafı geri alınırsa MinIO'ya yazılan dosya da silinir; sahipsiz nesne kalmaz. */
    @Test
    void removesStoredFileWhenTransactionRollsBack() throws Exception {
        MediaImage image = tx.execute(status -> {
            MediaImage uploaded = media.uploadHotelImage(ADMIN, hotel.getId(), new ByteArrayInputStream(png(100)));
            status.setRollbackOnly();
            return uploaded;
        });

        assertThat(mediaCount()).isZero();
        assertThat(get(image.url()).statusCode()).isNotEqualTo(200);
    }

    /** Silme geri alınırsa dosya MinIO'da kalır; kayıt ve dosya tutarlıdır. */
    @Test
    void keepsFileWhenDeleteRollsBack() throws Exception {
        MediaImage image = upload();

        tx.executeWithoutResult(status -> {
            media.delete(ADMIN, image.id());
            status.setRollbackOnly();
        });

        assertThat(mediaCount()).isEqualTo(1);
        assertThat(get(image.url()).statusCode()).isEqualTo(200);
    }

    @Test
    void unknownOwnerOrImageIsNotFound() {
        assertThatThrownBy(() -> media.uploadHotelImage(ADMIN, UUID.randomUUID(), new ByteArrayInputStream(png(100))))
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo(DomainException.NOT_FOUND);
        assertThatThrownBy(() -> media.delete(ADMIN, UUID.randomUUID()))
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo(DomainException.NOT_FOUND);
    }

    @Test
    void onlyStaffOfTheHotelMayChangeImages() {
        Hotel other = hotels.save(new Hotel(chain, "Diğer Otel", "Bursa", "Nilüfer", 3));
        MediaImage image = upload();
        CurrentUser otherManager = user(Grant.hotelManager(chain.getId(), other.getId()));
        CurrentUser receptionist = user(Grant.receptionist(chain.getId(), hotel.getId()));
        CurrentUser manager = user(Grant.hotelManager(chain.getId(), hotel.getId()));
        CurrentUser chainAdmin = user(Grant.chainAdmin(chain.getId()));

        assertThatThrownBy(() -> media.uploadHotelImage(otherManager, hotel.getId(), new ByteArrayInputStream(png(100))))
                .as("başka otelin müdürü: kayıt yokmuş gibi").hasFieldOrPropertyWithValue("code", DomainException.NOT_FOUND);
        assertThatThrownBy(() -> media.delete(otherManager, image.id()))
                .hasFieldOrPropertyWithValue("code", DomainException.NOT_FOUND);
        assertThatThrownBy(() -> media.setCover(receptionist, image.id()))
                .as("resepsiyonun görsel yetkisi yok").hasFieldOrPropertyWithValue("code", DomainException.FORBIDDEN);
        assertThat(media.uploadHotelImage(manager, hotel.getId(), new ByteArrayInputStream(png(100)))).isNotNull();
        assertThat(media.uploadRoomTypeImage(chainAdmin, suite.getId(), new ByteArrayInputStream(png(100)))).isNotNull();
        jdbc.update("DELETE FROM hotel WHERE id = ?", other.getId());
    }

    private static CurrentUser user(Grant grant) {
        return new CurrentUser(UUID.randomUUID(), "personel@test.example", false, List.of(grant));
    }

    private MediaImage upload() {
        return media.uploadHotelImage(ADMIN, hotel.getId(), new ByteArrayInputStream(png(100)));
    }

    private int mediaCount() {
        return jdbc.queryForObject("SELECT count(*) FROM media_file WHERE hotel_id = ?", Integer.class, hotel.getId());
    }

    /** PNG başlığıyla başlayan, istenen boyutta içerik. Görselin çözülmesi gerekmez; tür başlıktan anlaşılır. */
    private static byte[] png(int size) {
        byte[] bytes = new byte[size];
        Arrays.fill(bytes, (byte) 7);
        byte[] header = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        System.arraycopy(header, 0, bytes, 0, Math.min(header.length, size));
        return bytes;
    }

    private static HttpResponse<byte[]> get(String url) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }
}
