package com.marun.hotel.domain.hotel;

import com.marun.hotel.domain.common.DomainException;
import java.text.Collator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Türkiye'nin 81 ili. Otellerin şehri bunlardan biri olmalıdır; yazım farkı ("izmir", "IZMIR")
 * {@link CityKey} ile giderilir ve resmi adla saklanır.
 */
public final class Provinces {

    /** Plaka sırasıyla. */
    private static final List<String> BY_PLATE = List.of(
            "Adana", "Adıyaman", "Afyonkarahisar", "Ağrı", "Amasya", "Ankara", "Antalya", "Artvin", "Aydın",
            "Balıkesir", "Bilecik", "Bingöl", "Bitlis", "Bolu", "Burdur", "Bursa", "Çanakkale", "Çankırı", "Çorum",
            "Denizli", "Diyarbakır", "Edirne", "Elazığ", "Erzincan", "Erzurum", "Eskişehir", "Gaziantep", "Giresun",
            "Gümüşhane", "Hakkari", "Hatay", "Isparta", "Mersin", "İstanbul", "İzmir", "Kars", "Kastamonu",
            "Kayseri", "Kırklareli", "Kırşehir", "Kocaeli", "Konya", "Kütahya", "Malatya", "Manisa",
            "Kahramanmaraş", "Mardin", "Muğla", "Muş", "Nevşehir", "Niğde", "Ordu", "Rize", "Sakarya", "Samsun",
            "Siirt", "Sinop", "Sivas", "Tekirdağ", "Tokat", "Trabzon", "Tunceli", "Şanlıurfa", "Uşak", "Van",
            "Yozgat", "Zonguldak", "Aksaray", "Bayburt", "Karaman", "Kırıkkale", "Batman", "Şırnak", "Bartın",
            "Ardahan", "Iğdır", "Yalova", "Karabük", "Kilis", "Osmaniye", "Düzce");

    /** Türkçe alfabe sırasıyla; seçim listeleri için. */
    public static final List<String> ALL = BY_PLATE.stream()
            .sorted(Collator.getInstance(Locale.forLanguageTag("tr")))
            .toList();

    private static final Map<String, String> BY_KEY = BY_PLATE.stream()
            .collect(Collectors.toUnmodifiableMap(CityKey::of, Function.identity()));

    private Provinces() {
    }

    /** Yazım farkı gözetmeden ilin resmi adı. */
    public static Optional<String> find(String city) {
        return city == null ? Optional.empty() : Optional.ofNullable(BY_KEY.get(CityKey.of(city)));
    }

    public static String require(String city) {
        return find(city).orElseThrow(() -> DomainException.invalid("Şehir Türkiye'nin 81 ilinden biri olmalı"));
    }
}
