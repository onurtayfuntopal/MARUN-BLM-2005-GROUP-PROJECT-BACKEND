package com.marun.hotel.security;

import com.marun.hotel.domain.common.DomainException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Şifre kuralları, BCrypt hash'i ve geçici şifre üretimi. */
@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    /** BCrypt yalnızca ilk 72 baytı kullanır; daha uzun şifre sessizce kesilmesin diye reddedilir. */
    public static final int MAX_BYTES = 72;

    private static final String TEMP_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PasswordEncoder encoder;
    /** Kayıtlı olmayan e-postada da aynı sürede yanıt vermek için karşılaştırılan sahte hash. */
    private final String dummyHash;

    public PasswordPolicy(PasswordEncoder encoder) {
        this.encoder = encoder;
        this.dummyHash = encoder.encode("timing-equalizer-" + RANDOM.nextLong());
    }

    public String hash(String rawPassword) {
        validate(rawPassword);
        return encoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String hash) {
        if (rawPassword == null || rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return false;
        }
        return encoder.matches(rawPassword, hash);
    }

    /** Kullanıcı bulunamadığında çağrılır; sonucu her zaman false'tur. */
    public boolean matchesNothing(String rawPassword) {
        matches(rawPassword == null ? "" : rawPassword, dummyHash);
        return false;
    }

    public void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < MIN_LENGTH) {
            throw DomainException.invalid("Şifre en az " + MIN_LENGTH + " karakter olmalı");
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw DomainException.invalid("Şifre en fazla " + MAX_BYTES + " bayt olabilir");
        }
        if (rawPassword.isBlank()) {
            throw DomainException.invalid("Şifre yalnızca boşluktan oluşamaz");
        }
    }

    /** Personel hesapları için; ilk girişte değiştirilmesi zorunludur. */
    public String temporaryPassword() {
        StringBuilder value = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            value.append(TEMP_ALPHABET.charAt(RANDOM.nextInt(TEMP_ALPHABET.length())));
        }
        return value.toString();
    }
}
