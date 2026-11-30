package com.commerce.admin.controller;

import java.io.IOException;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import com.commerce.admin.domain.Admin;
import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductOption;
import com.commerce.admin.dto.AdminProductListDTO;
import com.commerce.admin.dto.ProductOptionDTO;
import com.commerce.product.dto.FeaturedItem;
import com.commerce.product.dto.FeaturedUpdateForm;
import com.commerce.product.dto.ProductDTO;
import com.commerce.product.dto.ProductResponseDTO;
import com.commerce.product.dto.ProductMapper;
import com.commerce.product.service.ProductCommandService;
import com.commerce.product.service.ProductQueryService;
import com.commerce.common.util.SecurityUtil;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/products")
@Slf4j
public class AdminProductController {

	private final ProductQueryService productQueryService;
	private final ProductCommandService productCommandService;
	private final ProductMapper productMapper;
	private final SecurityUtil securityUtil;

	@GetMapping
	public String productManagement(@RequestParam(defaultValue = "0") int page, Model model) {
		int size = 20; // 페이지 사이즈
		page = Math.max(0, page);

		Page<AdminProductListDTO> pages = productQueryService.findAdminProductListDTO(PageRequest.of(page, size));

		model.addAttribute("page", pages);
		return "admin/products";
	}

	// 상품 등록
	@GetMapping("/new")
	public String registerPage(Model model) {
		model.addAttribute("product", new ProductDTO());
		return "admin/product-new";
	}

	@PostMapping("/new")
	public String registerProduct(@Valid @ModelAttribute("product") ProductDTO productDTO, BindingResult bindingResult,
		@RequestParam(value = "mainImage", required = false) MultipartFile mainFile,
		@RequestParam(value = "images", required = false) List<MultipartFile> files) throws
		IOException {
		if (bindingResult.hasErrors()) {
			log.warn("상품 등록 검증 오류: {}", bindingResult.getAllErrors());
			return "admin/product-new";
		}
		log.debug("POST /admin/products/new productDTO={}, mainImage={}, images={}", productDTO, mainFile, files);

		Admin admin = securityUtil.getCurrentAdmin();
		Product product = new Product(admin, productDTO.getPrice(), productDTO.getName(), productDTO.getDescription());

		// 이름을 비워둔 옵션 입력란은 등록하지 않는다.
		if (productDTO.getProductOptionDTOList() != null) {
			for (ProductOptionDTO optionDTO : productDTO.getProductOptionDTOList()) {
				if (optionDTO.getName() != null && !optionDTO.getName().isBlank()) {
					product.addOption(ProductOption.createOption(optionDTO.getName(), optionDTO.getStock(),
						optionDTO.getAdditionalPrice()));
				}
			}
		}

		// 재고가 옵션에 있으므로 옵션을 1개 이상 등록해야 한다.
		if (product.getOptions().isEmpty()) {
			bindingResult.rejectValue("productOptionDTOList", "required", "옵션을 1개 이상 입력해주세요.");
			return "admin/product-new";
		}

		productCommandService.saveProduct(product, mainFile, files);
		return "redirect:/admin/products";
	}

	// 상품 수정
	@GetMapping("/edit/{id}")
	public String editPage(@PathVariable Long id, Model model) {
		Product product = productQueryService.findByIdWithOptions(id);
		ProductResponseDTO dto = productMapper.toProductResponseDTO(product);
		model.addAttribute("product", dto);
		model.addAttribute("productId", id);

		return "admin/product-edit";
	}

	@PostMapping("/edit/{id}")
	public String update(@PathVariable Long id, @Valid @ModelAttribute("product") ProductResponseDTO updatedProduct, BindingResult bindingResult,
		@RequestParam(value = "mainImage", required = false) MultipartFile mainFile,
		@RequestParam(value = "newImages", required = false) List<MultipartFile> files,
		@RequestParam(value = "deleteImageIds", required = false) List<Long> deleteImageIds,
		Model model) throws
		IOException {

		if (bindingResult.hasErrors()) {
			log.info("edit product{}", bindingResult);
			Product product = productQueryService.findById(id);
			ProductResponseDTO original = productMapper.toProductResponseDTO(product);

			updatedProduct.setMainImageUrl(original.getMainImageUrl());
			updatedProduct.setImages(original.getImages());
			model.addAttribute("productId", id);
			return  "redirect:/admin/products/edit/" + id;
		}

		productCommandService.updateProduct(id, updatedProduct, deleteImageIds, mainFile, files);

		return "redirect:/admin/products";
	}

	@PostMapping("/featured")
	public String featured(FeaturedUpdateForm form) {
		List<FeaturedItem> items = form.getItems();
		productCommandService.updateFeatured(items);
		return "redirect:/admin/products";
	}

	// 상품 삭제
	@PostMapping("/delete/{id}")
	public String delete(@PathVariable Long id) {

		productCommandService.deleteProduct(id);

		return "redirect:/admin/products";
	}
}
