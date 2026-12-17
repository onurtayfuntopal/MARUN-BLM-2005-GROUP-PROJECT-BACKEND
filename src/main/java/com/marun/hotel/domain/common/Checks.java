package com.marun.hotel.domain.common;

import java.math.BigDecimal;

/** Entity yapıcılarında tekrar eden doğrulamalar. */
public final class Checks {

    private Checks() {
    }

    public static <T> T required(T value, String message) {
        if (value == null) {
            throw DomainException.invalid(message);
        }
        return value;
    }

    public static String text(String value, int maxLength, String field) {
        if (value == null || value.isBlank()) {
            throw DomainException.invalid(field + " boş olamaz");
        }
        String trimmed = value.strip();
        if (trimmed.length() > maxLength) {
            throw DomainException.invalid(field + " en fazla " + maxLength + " karakter olabilir");
        }
        return trimmed;
    }

    /** Boş bırakılabilen metin: boşsa {@code null} döner. */
    public static String optionalText(String value, int maxLength, String field) {
        return value == null || value.isBlank() ? null : text(value, maxLength, field);
    }

    public static BigDecimal positiveMoney(BigDecimal value, String field) {
        required(value, field + " boş olamaz");
        if (value.signum() <= 0) {
            throw DomainException.invalid(field + " pozitif olmalı");
        }
        return money(value);
    }

    /** Para kuruş hassasiyetinde tutulur. */
    public static BigDecimal money(BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public static int range(int value, int min, int max, String field) {
        if (value < min || value > max) {
            throw DomainException.invalid(field + " " + min + " ile " + max + " arasında olmalı");
        }
        return value;
    }
}
