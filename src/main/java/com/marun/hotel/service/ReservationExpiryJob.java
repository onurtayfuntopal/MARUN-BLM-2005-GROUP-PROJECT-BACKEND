package com.marun.hotel.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Her dakika ödeme süresi dolan rezervasyonları iptal eder; oda yeniden satılabilir. Testlerde kapalıdır. */
@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class ReservationExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryJob.class);

    private final ReservationService reservations;

    public ReservationExpiryJob(ReservationService reservations) {
        this.reservations = reservations;
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    public void expireHolds() {
        int expired = reservations.expireDueHolds();
        if (expired > 0) {
            log.info("Ödeme süresi dolan {} rezervasyon iptal edildi", expired);
        }
    }
}
