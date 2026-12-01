package com.commerce.product.presentation;

import java.util.List;

import com.commerce.product.application.dto.ProductOptionDTO;
import com.commerce.product.domain.ProductOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.commerce.product.domain.Product;
import com.commerce.product.application.ProductImageUtil;

import lombok.RequiredArgsConstructor;
import com.commerce.product.application.dto.ImageResponseDTO;
import com.commerce.product.application.dto.ProductResponseDTO;
import com.commerce.product.presentation.dto.ProductDetailDTO;

@Component
@RequiredArgsConstructor
public class ProductMapper {

	@Value("${file.url-path}")
	private String baseUrl;
	private final ProductImageUtil productImageUtil;

	public ProductResponseDTO toProductResponseDTO(Product product) {
		ProductResponseDTO dto = new ProductResponseDTO();
		dto.setId(product.getId());
		dto.setName(product.getName());
		dto.setPrice(product.getPrice());
		dto.setCreatedAt(product.getCreatedAt());
		dto.setMainImageUrl(productImageUtil.getMainImageUrl(product));
		dto.setImages(
			product.getActiveImages().stream()
				.map(image -> new ImageResponseDTO(image.getId(), baseUrl + image.getStoreFileName()))
				.toList()
		);
		dto.setProductOptionDTOList(
			product.getActiveOptions().stream()
				.map(o -> new ProductOptionDTO(o.getId(), o.getName(), o.getStock(), o.getAdditionalPrice()))
				.toList()
		);
		return dto;
	}


	public ProductDetailDTO toProductDetailDTO(Product product, List<ProductOption> options) {
		String mainImageUrl = productImageUtil.getMainImageUrl(product);
		List<String> images = productImageUtil.getSubImagesUrl(product);
		List<ProductOptionDTO> optionDTOs = options.stream()
			.map(o -> new ProductOptionDTO(o.getId(), o.getName(), o.getStock(), o.getAdditionalPrice()))
			.toList();

		return new ProductDetailDTO(
			product.getId(), product.getPrice(), product.getName(), mainImageUrl, images, product.getDescription(), optionDTOs);
	}


}
