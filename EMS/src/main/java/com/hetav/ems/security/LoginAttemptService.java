package com.hetav.ems.security;

import com.hetav.ems.config.SecurityProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Throttles repeated failed sign-ins.
 *
 * <p>Counted per <em>e-mail + client IP</em> rather than per e-mail alone: keying
 * on the e-mail by itself would let anyone lock a colleague out of their account
 * by guessing badly on purpose, turning a defence into a denial of service. A
 * successful sign-in clears the counter immediately.
 *
 * <p>State is held in memory, which is the right trade-off for a single
 * instance: it costs nothing, survives no restart (deliberately - a restart is
 * not an attack vector), and the map is bounded by a scheduled sweep plus a hard
 * cap. Behind a load balancer across several instances this belongs in Redis;
 * see the README's scale-out note.
 */
@Service
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);

    /**
     * Hard ceiling on tracked keys. Reaching it means someone is spraying
     * addresses; dropping the whole map is safe because the only consequence is
     * that attackers get their allowance reset, and the alternative - unbounded
     * growth - is worse.
     */
    private static final int MAX_TRACKED_KEYS = 20_000;

    private final Map<String, Attempts> attemptsByKey = new ConcurrentHashMap<>();
    private final int maxAttempts;
    private final Duration window;

    public LoginAttemptService(SecurityProperties properties) {
        this.maxAttempts = properties.loginMaxAttempts();
        this.window = properties.loginLockout();
    }

    /**
     * @return remaining lockout, or empty when the caller may attempt a sign-in
     */
    public Optional<Duration> blockedFor(String email, String clientIp) {
        Attempts attempts = attemptsByKey.get(key(email, clientIp));
        if (attempts == null || attempts.count < maxAttempts) {
            return Optional.empty();
        }
        Duration elapsed = Duration.between(attempts.lastFailureAt, Instant.now());
        if (elapsed.compareTo(window) >= 0) {
            attemptsByKey.remove(key(email, clientIp));
            return Optional.empty();
        }
        return Optional.of(window.minus(elapsed));
    }

    public void recordFailure(String email, String clientIp) {
        if (attemptsByKey.size() >= MAX_TRACKED_KEYS) {
            log.warn("Login attempt tracker hit {} keys; clearing to bound memory", MAX_TRACKED_KEYS);
            attemptsByKey.clear();
        }
        Instant now = Instant.now();
        attemptsByKey.compute(key(email, clientIp), (ignored, existing) -> {
            // Failures older than the window do not count towards the limit.
            if (existing == null || Duration.between(existing.lastFailureAt, now).compareTo(window) >= 0) {
                return new Attempts(1, now);
            }
            return new Attempts(existing.count + 1, now);
        });
    }

    public void recordSuccess(String email, String clientIp) {
        attemptsByKey.remove(key(email, clientIp));
    }

    /** Drops entries whose window has elapsed so the map does not creep upwards. */
    @Scheduled(fixedDelayString = "PT10M")
    void evictExpired() {
        Instant cutoff = Instant.now().minus(window);
        int before = attemptsByKey.size();
        attemptsByKey.entrySet().removeIf(entry -> entry.getValue().lastFailureAt.isBefore(cutoff));
        int removed = before - attemptsByKey.size();
        if (removed > 0) {
            log.debug("Evicted {} expired login-attempt entries", removed);
        }
    }

    private static String key(String email, String clientIp) {
        return (email == null ? "" : email.trim().toLowerCase()) + '|' + clientIp;
    }

    private record Attempts(int count, Instant lastFailureAt) {
    }
}
