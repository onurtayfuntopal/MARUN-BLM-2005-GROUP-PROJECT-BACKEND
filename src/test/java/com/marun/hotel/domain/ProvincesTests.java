package com.marun.hotel.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.CityKey;
import com.marun.hotel.domain.hotel.Provinces;
import org.junit.jupiter.api.Test;

class ProvincesTests {

    @Test
    void listsTheEightyOneProvincesInTurkishOrder() {
        assertThat(Provinces.ALL).hasSize(81).doesNotHaveDuplicates();
        assertThat(Provinces.ALL.stream().map(CityKey::of).distinct()).hasSize(81);
        assertThat(Provinces.ALL).startsWith("Adana", "Adıyaman", "Afyonkarahisar", "Ağrı");
        // Türkçe alfabe: C < Ç, I < İ, S < Ş
        assertThat(Provinces.ALL.indexOf("Çanakkale")).isGreaterThan(Provinces.ALL.indexOf("Bursa"));
        assertThat(Provinces.ALL.indexOf("Iğdır")).isLessThan(Provinces.ALL.indexOf("İstanbul"));
        assertThat(Provinces.ALL.indexOf("Şanlıurfa")).isGreaterThan(Provinces.ALL.indexOf("Sivas"));
        assertThat(Provinces.ALL).endsWith("Zonguldak");
    }

    @Test
    void findsTheOfficialNameRegardlessOfSpelling() {
        assertThat(Provinces.find("istanbul")).contains("İstanbul");
        assertThat(Provinces.find("ISPARTA")).contains("Isparta");
        assertThat(Provinces.find(" afyonkarahisar ")).contains("Afyonkarahisar");
        assertThat(Provinces.find("Hakkâri")).contains("Hakkari");
        assertThat(Provinces.find("Bodrum")).isEmpty();
        assertThat(Provinces.find(null)).isEmpty();
        assertThatThrownBy(() -> Provinces.require("Bodrum")).isInstanceOf(DomainException.class);
    }
}
