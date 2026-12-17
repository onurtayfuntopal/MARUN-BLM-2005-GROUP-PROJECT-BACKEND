package com.marun.hotel.domain.hotel;

import java.util.Locale;

/**
 * Şehir aramasında kullanılan anahtar: "İzmir", "izmir" ve "IZMIR" aynı sonucu verir.
 * Örnek verideki {@code city_key} değerleri de bu kurala uymalıdır.
 */
public final class CityKey {

    private static final Locale TURKISH = Locale.forLanguageTag("tr");

    private CityKey() {
    }

    public static String of(String city) {
        if (city == null) {
            return null;
        }
        String key = city.strip().replaceAll("\\s+", " ").toLowerCase(TURKISH);
        StringBuilder result = new StringBuilder(key.length());
        for (char c : key.toCharArray()) {
            result.append(switch (c) {
                case 'ç' -> 'c';
                case 'ğ' -> 'g';
                case 'ı' -> 'i';
                case 'ö' -> 'o';
                case 'ş' -> 's';
                case 'ü' -> 'u';
                case 'â' -> 'a';
                case 'î' -> 'i';
                case 'û' -> 'u';
                default -> c;
            });
        }
        return result.toString();
    }
}
