package com.marun.hotel.security;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Hatalı giriş sınırı: aynı istemciden 15 dakikada 5 hatalı denemeden sonra giriş geçici olarak engellenir.
 *
 * <p>Anahtar istemci adresidir (Faz 6'da Next.js'in ilettiği gerçek IP). E-postaya göre engellemek, başkasının
 * hesabını bilerek kilitlemeye imkân verirdi. Sayaçlar bellektedir; uygulama tek kopya çalıştığı için yeterlidir,
 * birden çok kopyada ortak bir depoya (ör. veritabanı) taşınmalıdır.
 */
@Component
public class LoginAttemptLimiter {

    public static final int MAX_FAILURES = 5;
    public static final Duration WINDOW = Duration.ofMinutes(15);

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    public boolean isBlocked(String clientKey, Instant now) {
        Deque<Instant> attempts = failures.get(key(clientKey));
        if (attempts == null) {
            return false;
        }
        synchronized (attempts) {
            prune(attempts, now);
            return attempts.size() >= MAX_FAILURES;
        }
    }

    public void recordFailure(String clientKey, Instant now) {
        Deque<Instant> attempts = failures.computeIfAbsent(key(clientKey), k -> new ArrayDeque<>());
        synchronized (attempts) {
            prune(attempts, now);
            attempts.addLast(now);
        }
    }

    public void reset(String clientKey) {
        failures.remove(key(clientKey));
    }

    /** Bellek büyümesin diye süresi dolan kayıtları atar; zamanlanmış iş tarafından çağrılabilir. */
    public void evictExpired(Instant now) {
        failures.values().removeIf(attempts -> {
            synchronized (attempts) {
                prune(attempts, now);
                return attempts.isEmpty();
            }
        });
    }

    private static void prune(Deque<Instant> attempts, Instant now) {
        Instant cutoff = now.minus(WINDOW);
        while (!attempts.isEmpty() && !attempts.peekFirst().isAfter(cutoff)) {
            attempts.removeFirst();
        }
    }

    private static String key(String clientKey) {
        return clientKey == null || clientKey.isBlank() ? "unknown" : clientKey;
    }
}
