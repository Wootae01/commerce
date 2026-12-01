package com.commerce.product.presentation.dto;

import com.commerce.product.application.dto.ProductOptionDTO;
import jakarta.validation.Valid;
import org.hibernate.validator.constraints.Range;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;


import java.util.List;

@Getter
@Setter
public class ProductDTO {
	@NotNull
	@Range(min = 100, max = 1000000000)
	private int price;

	@NotBlank
	private String name;

	@Valid
	List<ProductOptionDTO> productOptionDTOList;

	private String description;
}
