package com.commerce.global.infra;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Component
@RequiredArgsConstructor
@Slf4j
public class RedisCacheClient {
    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;

    // 캐시 읽기
    public <T> Optional<T> get(String cacheKey, TypeReference<T> typeRef) {
        String serialized = redisTemplate.opsForValue().get(cacheKey);
        if (serialized == null) return Optional.empty();

        try {
            return Optional.of(objectMapper.readValue(serialized, typeRef));
        } catch (JsonProcessingException e) {
            log.warn("캐시 역직렬화 실패. cacheKey={}, 캐시 삭제", cacheKey, e);
            redisTemplate.delete(cacheKey);
            return Optional.empty();
        }
    }

    // 캐시 쓰기
    public void set(String cacheKey, Object value, Duration ttl) {
        try {
            Duration jitterTtl = jitterTtl(ttl);
            redisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(value), jitterTtl);
        } catch (JsonProcessingException ex) {
            log.warn("fallback 캐시 저장 실패. cacheKey={}", cacheKey, ex);
        }
    }

    // 캐시 삭제. 지웠으면 true
    public boolean delete(String cacheKey) {
        return Boolean.TRUE.equals(redisTemplate.delete(cacheKey));
    }

    // 접두사로 시작하는 키를 모두 지운다. KEYS는 키 전체를 훑으므로 관리자 수동 작업에만 쓴다
    public long deleteByPrefix(String prefix) {
        Set<String> keys = redisTemplate.keys(prefix + "*");
        if (keys == null || keys.isEmpty()) {
            return 0;
        }
        Long deleted = redisTemplate.delete(keys);
        return deleted != null ? deleted : 0;
    }

    // apply jitter
    public Duration jitterTtl(Duration baseTtl) {
        long baseMs = baseTtl.toMillis();
        long rangeMs = (long) (baseMs * 0.10);
        rangeMs = Math.min(rangeMs, Duration.ofMinutes(10).toMillis());


        long extraMs = ThreadLocalRandom.current().nextLong(0, rangeMs + 1); // 0 ~ range
        long resultMs = baseMs + extraMs;

        return Duration.ofMillis(Math.max(1_000, resultMs)); // 최소 1초
    }
}
