package com.marun.hotel.domain.common;

/** İş kuralı ihlali. {@code code}, API'nin istemciye döndüreceği sabit hata kodudur. */
public class DomainException extends RuntimeException {

    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    public static final String INVALID_STATUS = "INVALID_STATUS";
    public static final String HOLD_EXPIRED = "HOLD_EXPIRED";

    private final String code;

    public DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    public static DomainException invalid(String message) {
        return new DomainException(VALIDATION_FAILED, message);
    }

    public String getCode() {
        return code;
    }
}
