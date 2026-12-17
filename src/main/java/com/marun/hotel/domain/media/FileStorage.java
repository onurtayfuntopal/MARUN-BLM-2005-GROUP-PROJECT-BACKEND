package com.marun.hotel.domain.media;

import java.io.InputStream;

/**
 * Nesne depolama soyutlaması. Business katmanı yalnızca bu arayüzü bilir;
 * MinIO uygulaması {@code storage} paketindedir (Faz 3).
 */
public interface FileStorage {

    void store(String objectKey, InputStream content, long sizeBytes, String contentType);

    void delete(String objectKey);

    /** Tarayıcının görseli doğrudan okuyacağı adres. */
    String publicUrl(String objectKey);
}
