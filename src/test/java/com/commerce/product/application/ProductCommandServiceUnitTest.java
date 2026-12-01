package com.commerce.product.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.util.ReflectionTestUtils;

import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.domain.ApiException;
import com.commerce.global.domain.FileStorage;
import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductOption;
import com.commerce.product.domain.ProductRepository;

@ExtendWith(MockitoExtension.class)
class ProductCommandServiceUnitTest {

	@InjectMocks
	private ProductCommandService productCommandService;

	@Mock
	private ProductRepository productRepository;
	@Mock
	private FileStorage fileStorage;

	private static final Long PRODUCT_ID = 1L;

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	@Nested
	@DisplayName("deleteProduct - 상품 삭제")
	class DeleteProduct {

		@Test
		@DisplayName("상품과 옵션을 soft delete하고 이미지 파일은 지우지 않는다")
		void softDeletesProductAndOptions() {
			// given
			SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(
				User.withUsername("admin").password("pw").roles("ADMIN").build(), null, "ROLE_ADMIN"));
			Product product = createProduct(PRODUCT_ID);
			ProductOption m = createOption(10L, product);
			ProductOption l = createOption(11L, product);
			given(productRepository.findById(PRODUCT_ID)).willReturn(Optional.of(product));

			// when
			productCommandService.deleteProduct(PRODUCT_ID);

			// then
			assertThat(product.isDeleted()).isTrue();
			assertThat(product.getDeletedBy()).isEqualTo("admin");
			assertThat(m.isDeleted()).isTrue();
			assertThat(l.isDeleted()).isTrue();
			// 물리 삭제는 domain 저장소에 없다. 조회 말고 저장소를 부르지 않는다
			verify(productRepository).findById(PRODUCT_ID);
			verifyNoMoreInteractions(productRepository);
			verifyNoInteractions(fileStorage);
		}

		@Test
		@DisplayName("이미 삭제된 상품이면 PRODUCT_NOT_FOUND 예외가 발생한다")
		void alreadyDeleted() {
			// given
			Product product = createProduct(PRODUCT_ID);
			product.softDelete("admin");
			given(productRepository.findById(PRODUCT_ID)).willReturn(Optional.of(product));

			// when & then
			assertThatThrownBy(() -> productCommandService.deleteProduct(PRODUCT_ID))
				.isInstanceOf(ApiException.class)
				.extracting("responseCode").isEqualTo(GeneralResponseCode.PRODUCT_NOT_FOUND);
		}
	}

	private Product createProduct(Long productId) {
		Product product = new Product();
		ReflectionTestUtils.setField(product, "id", productId);
		return product;
	}

	private ProductOption createOption(Long optionId, Product product) {
		ProductOption option = new ProductOption("옵션" + optionId, 50, 0);
		product.addOption(option);
		ReflectionTestUtils.setField(option, "id", optionId);
		return option;
	}
}
