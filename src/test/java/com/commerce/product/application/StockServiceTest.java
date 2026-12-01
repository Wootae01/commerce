package com.commerce.product.application;

import static org.mockito.BDDMockito.verify;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.commerce.product.domain.ProductOptionRepository;

@ExtendWith(MockitoExtension.class)
class StockServiceTest {

	@InjectMocks
	private StockService stockService;

	@Mock
	private ProductOptionRepository productOptionRepository;

	@Test
	@DisplayName("차감은 옵션별 수량만큼 재고를 줄인다")
	void deduct() {
		stockService.deduct(Map.of(10L, 2, 11L, 1));

		verify(productOptionRepository).updateOptionStock(Map.of(10L, 2, 11L, 1), false);
	}

	@Test
	@DisplayName("복원은 옵션별 수량만큼 재고를 늘린다")
	void restore() {
		stockService.restore(Map.of(10L, 5));

		verify(productOptionRepository).updateOptionStock(Map.of(10L, 5), true);
	}
}
