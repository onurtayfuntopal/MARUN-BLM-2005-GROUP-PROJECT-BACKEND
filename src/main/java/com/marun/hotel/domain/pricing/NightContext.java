package com.marun.hotel.domain.pricing;

import java.time.LocalDate;

/** @param occupancyPercent o gece otelin doluluğu, yapılmakta olan rezervasyon hariç (0–100) */
public record NightContext(LocalDate night, int occupancyPercent) {
}
