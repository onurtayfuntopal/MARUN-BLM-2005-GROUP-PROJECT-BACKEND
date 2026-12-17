package com.marun.hotel.service;

import com.marun.hotel.domain.media.MediaFile;
import java.util.UUID;

/** Görselin dışarıya gösterilen hali: veritabanı kaydı ve tarayıcının okuyacağı adres. */
public record MediaImage(UUID id, String url, String contentType, long sizeBytes, int sortOrder, boolean cover) {

    static MediaImage of(MediaFile file, String url) {
        return new MediaImage(file.getId(), url, file.getContentType(), file.getSizeBytes(), file.getSortOrder(),
                file.isCover());
    }
}
