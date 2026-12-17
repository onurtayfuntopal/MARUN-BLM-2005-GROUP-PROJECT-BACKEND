package com.marun.hotel.storage;

/** MinIO'ya erişilemedi veya işlem başarısız oldu. İş kuralı hatası değildir; API 503 döndürür. */
public class StorageException extends RuntimeException {

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
