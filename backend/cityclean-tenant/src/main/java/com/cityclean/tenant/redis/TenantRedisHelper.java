package com.cityclean.tenant.redis;

import com.cityclean.tenant.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class TenantRedisHelper {
    private final StringRedisTemplate redisTemplate;

    public String tenantKey(String module, String key) {
        Long tenantId = TenantContextHolder.getTenantId();
        String scope = tenantId != null ? "t:" + tenantId : "global";
        return "cc:" + scope + ":" + module + ":" + key;
    }

    public void set(String module, String key, String value, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(tenantKey(module, key), value, ttl);
        } catch (Exception e) {
            log.warn("Redis set skipped due to connectivity issue: {}", e.getMessage());
        }
    }

    public String get(String module, String key) {
        try {
            return redisTemplate.opsForValue().get(tenantKey(module, key));
        } catch (Exception e) {
            log.warn("Redis get skipped due to connectivity issue: {}", e.getMessage());
            return null;
        }
    }

    public void delete(String module, String key) {
        try {
            redisTemplate.delete(tenantKey(module, key));
        } catch (Exception e) {
            log.warn("Redis delete skipped due to connectivity issue: {}", e.getMessage());
        }
    }

    /**
     * Acquires a short-lived tenant-scoped distributed lock (used e.g. for employee dispatch conflict check).
     */
    public String tryLock(String module, String key, Duration ttl) {
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(tenantKey(module, key), token, ttl);
            return Boolean.TRUE.equals(acquired) ? token : null;
        } catch (Exception e) {
            log.warn("Redis lock fallback (Redis unavailable): {}", e.getMessage());
            return token;
        }
    }

    public void unlock(String module, String key, String token) {
        if (token == null) return;
        try {
            String fullKey = tenantKey(module, key);
            String current = redisTemplate.opsForValue().get(fullKey);
            if (token.equals(current)) {
                redisTemplate.delete(fullKey);
            }
        } catch (Exception e) {
            log.warn("Redis unlock skipped: {}", e.getMessage());
        }
    }
}
