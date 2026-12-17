package com.marun.hotel.domain.common;

/** İş kuralı ihlali. {@code code}, API'nin istemciye döndüreceği sabit hata kodudur. */
public class DomainException extends RuntimeException {

    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    public static final String INVALID_STATUS = "INVALID_STATUS";
    public static final String HOLD_EXPIRED = "HOLD_EXPIRED";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String UNSUPPORTED_FILE = "UNSUPPORTED_FILE";
    public static final String FILE_TOO_LARGE = "FILE_TOO_LARGE";
    public static final String MEDIA_LIMIT = "MEDIA_LIMIT";
    public static final String UNAUTHENTICATED = "UNAUTHENTICATED";
    public static final String FORBIDDEN = "FORBIDDEN";
    public static final String TOO_MANY_ATTEMPTS = "TOO_MANY_ATTEMPTS";
    public static final String EMAIL_TAKEN = "EMAIL_TAKEN";
    public static final String LAST_SUPER_ADMIN = "LAST_SUPER_ADMIN";
    public static final String NO_ROOM_AVAILABLE = "NO_ROOM_AVAILABLE";
    public static final String PRICE_CHANGED = "PRICE_CHANGED";
    public static final String PAYMENT_DECLINED = "PAYMENT_DECLINED";
    /** Geçici şifreli hesap şifresini değiştirmeden başka işlem yapamaz. */
    public static final String PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED";

    private final String code;

    public DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    public static DomainException invalid(String message) {
        return new DomainException(VALIDATION_FAILED, message);
    }

    public static DomainException notFound(String what) {
        return new DomainException(NOT_FOUND, what + " bulunamadı");
    }

    public String getCode() {
        return code;
    }
}
