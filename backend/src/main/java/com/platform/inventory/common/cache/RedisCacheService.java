package com.platform.inventory.common.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Reusable JSON Cache-Aside helper backed by Redis.
 *
 * RESILIENCE RULE: Redis is disposable acceleration, never the source of truth.
 * If Redis is down or slow, every method logs a WARN and degrades gracefully
 * so PostgreSQL keeps serving requests without throwing 500 errors.
 */
@Service
public class RedisCacheService {

    private static final Logger log = LoggerFactory.getLogger(RedisCacheService.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisCacheService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public <T> Optional<T> get(String key, Class<T> type) {
        try {
            String raw = redisTemplate.opsForValue().get(key);
            if (raw == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(raw, type));
        } catch (Exception ex) {
            log.warn("Redis GET failed for key '{}' (falling back to DB): {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    public void set(String key, Object value, Duration ttl) {
        try {
            String json = objectMapper.writeValueAsString(value);
            redisTemplate.opsForValue().set(key, json, ttl);
        } catch (Exception ex) {
            log.warn("Redis SET failed for key '{}': {}", key, ex.getMessage());
        }
    }

    public void evict(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception ex) {
            log.warn("Redis DEL failed for key '{}': {}", key, ex.getMessage());
        }
    }

    /**
     * Uses non-blocking Redis SCAN instead of KEYS * (KEYS * blocks the single-threaded
     * Redis event loop and can freeze production traffic on large keyspaces!).
     */
    public void evictByPrefix(String prefix) {
        try {
            Set<String> keysToDelete = new HashSet<>();
            ScanOptions options = ScanOptions.scanOptions().match(prefix + "*").count(100).build();
            try (Cursor<String> cursor = redisTemplate.scan(options)) {
                while (cursor.hasNext()) {
                    keysToDelete.add(cursor.next());
                }
            }
            if (!keysToDelete.isEmpty()) {
                redisTemplate.delete(keysToDelete);
                log.debug("Evicted {} Redis cache keys for prefix '{}'", keysToDelete.size(), prefix);
            }
        } catch (Exception ex) {
            log.warn("Redis SCAN/evict failed for prefix '{}': {}", prefix, ex.getMessage());
        }
    }
}
