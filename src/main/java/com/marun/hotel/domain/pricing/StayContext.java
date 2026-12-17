package com.marun.hotel.domain.pricing;

/**
 * @param nights         gece sayısı
 * @param daysInAdvance  rezervasyon gününden giriş gününe kalan gün
 * @param completedStays misafirin aynı zincirde tamamladığı konaklama sayısı
 */
public record StayContext(int nights, long daysInAdvance, long completedStays) {
}
