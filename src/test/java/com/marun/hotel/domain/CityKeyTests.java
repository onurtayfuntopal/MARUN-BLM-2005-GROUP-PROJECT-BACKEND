package com.marun.hotel.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.marun.hotel.domain.hotel.CityKey;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CityKeyTests {

    @ParameterizedTest
    @CsvSource({
            "İzmir, izmir",
            "izmir, izmir",
            "IZMIR, izmir",
            "İSTANBUL, istanbul",
            "Muğla, mugla",
            "ÇANAKKALE, canakkale",
            "Şanlıurfa, sanliurfa",
            "'  Afyon   Karahisar ', afyon karahisar"
    })
    void normalizesTurkishCityNames(String city, String key) {
        assertThat(CityKey.of(city)).isEqualTo(key);
    }
}
