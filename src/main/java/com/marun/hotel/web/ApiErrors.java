package com.marun.hotel.web;

import com.marun.hotel.domain.common.DomainException;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/**
 * RFC 9457 hata gövdesi. Her hata arayüzün kullanacağı sabit bir {@code code} taşır (docs/phases/06-api.md,
 * "Hata Biçimi").
 */
public final class ApiErrors {

    public static final String CODE = "code";
    public static final String ERRORS = "errors";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    public static final String CONFLICT = "CONFLICT";
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
    public static final String REQUEST_FAILED = "REQUEST_FAILED";

    private ApiErrors() {
    }

    public static HttpStatus status(String code) {
        return switch (code) {
            case DomainException.VALIDATION_FAILED -> HttpStatus.BAD_REQUEST;
            case DomainException.UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case DomainException.FORBIDDEN, DomainException.PASSWORD_CHANGE_REQUIRED -> HttpStatus.FORBIDDEN;
            case DomainException.NOT_FOUND -> HttpStatus.NOT_FOUND;
            case DomainException.INVALID_STATUS, DomainException.HOLD_EXPIRED, DomainException.NO_ROOM_AVAILABLE,
                 DomainException.PRICE_CHANGED, DomainException.EMAIL_TAKEN, DomainException.LAST_SUPER_ADMIN,
                 DomainException.MEDIA_LIMIT -> HttpStatus.CONFLICT;
            case DomainException.FILE_TOO_LARGE -> HttpStatus.CONTENT_TOO_LARGE;
            case DomainException.UNSUPPORTED_FILE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            case DomainException.PAYMENT_DECLINED -> HttpStatus.UNPROCESSABLE_CONTENT;
            case DomainException.TOO_MANY_ATTEMPTS -> HttpStatus.TOO_MANY_REQUESTS;
            default -> HttpStatus.BAD_REQUEST;
        };
    }

    /** Spring'in kendi ürettiği hatalar için durumdan kod. */
    public static String codeFor(int status) {
        return switch (status) {
            case 400 -> DomainException.VALIDATION_FAILED;
            case 401 -> DomainException.UNAUTHENTICATED;
            case 403 -> DomainException.FORBIDDEN;
            case 404 -> DomainException.NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 409 -> CONFLICT;
            case 413 -> DomainException.FILE_TOO_LARGE;
            case 415 -> DomainException.UNSUPPORTED_FILE;
            case 500 -> INTERNAL_ERROR;
            default -> REQUEST_FAILED;
        };
    }

    public static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("about:blank"));
        problem.setProperty(CODE, code);
        return problem;
    }
}
