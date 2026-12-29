package com.platform.inventory.auth;

import com.platform.inventory.common.error.ApiException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Redis-backed brute-force protection for /api/v1/auth/login.
 * Tracks failed login attempts per client IP inside a 15-minute window.
 * Fails open with a WARN log if Redis is temporarily unavailable.
 */
@Service
public class LoginRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiter.class);
    private static final String KEY_PREFIX = "ratelimit:auth:";
    private static final int MAX_FAILED_ATTEMPTS = 10;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final StringRedisTemplate redisTemplate;

    public LoginRateLimiter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void checkAllowed(String clientKey) {
        try {
            String raw = redisTemplate.opsForValue().get(KEY_PREFIX + clientKey);
            if (raw != null && Long.parseLong(raw) >= MAX_FAILED_ATTEMPTS) {
                Long ttlSeconds = redisTemplate.getExpire(KEY_PREFIX + clientKey);
                long retryAfter = (ttlSeconds != null && ttlSeconds > 0) ? ttlSeconds : WINDOW.toSeconds();
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "rate-limit-exceeded",
                        "Too Many Login Attempts",
                        "Too many failed login attempts. Try again in %d seconds.".formatted(retryAfter)
                );
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Redis rate limit check unavailable (failing open): {}", ex.getMessage());
        }
    }

    public void recordFailure(String clientKey) {
        String key = KEY_PREFIX + clientKey;
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, WINDOW);
            }
        } catch (Exception ex) {
            log.warn("Redis rate limit increment failed: {}", ex.getMessage());
        }
    }

    public void clear(String clientKey) {
        try {
            redisTemplate.delete(KEY_PREFIX + clientKey);
        } catch (Exception ex) {
            log.warn("Redis rate limit reset failed: {}", ex.getMessage());
        }
    }
}
