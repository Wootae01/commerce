package com.commerce.global.domain;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

import com.fasterxml.jackson.core.type.TypeReference;

/**
 * 목록 캐시. 캐시에 없으면 한 요청만 loader로 채우고, 나머지는 채워질 때까지 기다렸다가 캐시에서 읽는다.
 * 저장 기술(Redis)은 구현(global.infra.RedisCacheTemplate)만 안다.
 */
public interface CacheTemplate {

	/**
	 * @param lockKey   캐시를 채우는 한 요청만 고르는 락 키
	 * @param lockTtlMs 락을 잡고 있을 최대 시간
	 * @param ttl       채운 값의 캐시 시간. 빈 결과는 이보다 짧게 둔다
	 * @return 캐시 값, 또는 loader가 읽은 값. 끝내 락을 못 잡으면 빈 목록
	 */
	<T> List<T> execute(String cacheKey, String lockKey, long lockTtlMs, Duration ttl, TypeReference<List<T>> typeRef,
		Supplier<List<T>> loader);

	// 지웠으면 true
	boolean delete(String cacheKey);

	// 이 접두사로 시작하는 키를 모두 지운다. 지운 개수를 돌려준다
	long deleteByPrefix(String prefix);
}
