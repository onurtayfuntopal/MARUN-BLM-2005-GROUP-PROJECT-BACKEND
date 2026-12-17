package com.marun.hotel.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.common.StayPeriod;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StayPeriodTests {

    private static final LocalDate JUNE_10 = LocalDate.of(2027, 6, 10);

    @Test
    void countsNightsWithoutCheckOutDay() {
        StayPeriod stay = new StayPeriod(JUNE_10, JUNE_10.plusDays(3));

        assertThat(stay.nights()).isEqualTo(3);
        assertThat(stay.nightDates()).containsExactly(JUNE_10, JUNE_10.plusDays(1), JUNE_10.plusDays(2));
        assertThat(stay.includesNight(JUNE_10.plusDays(2))).isTrue();
        assertThat(stay.includesNight(JUNE_10.plusDays(3))).isFalse();
    }

    @Test
    void crossesMonthAndYearBoundaries() {
        StayPeriod stay = new StayPeriod(LocalDate.of(2027, 12, 30), LocalDate.of(2028, 1, 2));

        assertThat(stay.nightDates()).containsExactly(
                LocalDate.of(2027, 12, 30), LocalDate.of(2027, 12, 31), LocalDate.of(2028, 1, 1));
    }

    @ParameterizedTest
    @CsvSource({"0", "-1"})
    void rejectsZeroOrNegativeLength(int nights) {
        assertThatThrownBy(() -> new StayPeriod(JUNE_10, JUNE_10.plusDays(nights)))
                .isInstanceOf(DomainException.class);
    }

    @ParameterizedTest
    @CsvSource({
            "0, 3, true",
            "1, 2, true",
            "-2, 1, true",
            "2, 5, true",
            "3, 5, false",  // çıkış günü giriş
            "-2, 0, false"  // giriş günü çıkış
    })
    void detectsOverlaps(int startOffset, int endOffset, boolean expected) {
        StayPeriod booked = new StayPeriod(JUNE_10, JUNE_10.plusDays(3));
        StayPeriod other = new StayPeriod(JUNE_10.plusDays(startOffset), JUNE_10.plusDays(endOffset));

        assertThat(booked.overlaps(other)).isEqualTo(expected);
        assertThat(other.overlaps(booked)).isEqualTo(expected);
    }
}
