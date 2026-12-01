package com.commerce.product.application;

import static org.assertj.core.api.Assertions.*;

import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;

import com.commerce.config.IntegrationTest;

@IntegrationTest
class ProductHomeCacheClearTest {

	private static final String OTHER_KEY = "commerce:test:other";

	@Autowired ProductCommandService productCommandService;
	@Autowired RedisTemplate<String, String> redisTemplate;

	@BeforeEach
	@AfterEach
	void clean() {
		Set<String> keys = redisTemplate.keys("commerce:product:home:*");
		if (keys != null && !keys.isEmpty()) {
			redisTemplate.delete(keys);
		}
		redisTemplate.delete(OTHER_KEY);
	}

	@Test
	@DisplayName("홈 노출 상품과 인기 상품 캐시를 모두 지우고 지운 개수를 돌려준다. 다른 키는 남는다")
	void clearsFeaturedAndAllPopular() {
		redisTemplate.opsForValue().set(ProductCachePolicy.FEATURED_KEY, "[]");
		redisTemplate.opsForValue().set(ProductCachePolicy.PREFIX_POPULAR_KEY + ":days7:top10", "[]");
		redisTemplate.opsForValue().set(ProductCachePolicy.PREFIX_POPULAR_KEY + ":days30:top5", "[]");
		redisTemplate.opsForValue().set(OTHER_KEY, "x");

		long deleted = productCommandService.clearHomeCache();

		assertThat(deleted).isEqualTo(3);
		assertThat(redisTemplate.keys("commerce:product:home:*")).isEmpty();
		assertThat(redisTemplate.hasKey(OTHER_KEY)).isTrue();
	}

	@Test
	@DisplayName("지울 캐시가 없으면 0을 돌려준다")
	void nothingToClear() {
		assertThat(productCommandService.clearHomeCache()).isZero();
	}
}
