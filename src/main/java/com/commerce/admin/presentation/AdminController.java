package com.commerce.admin.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import com.commerce.product.application.ProductCommandService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

	private final ProductCommandService productCommandService;

	@GetMapping("/dashboard")
	public String dashboard() {
		return "admin/dashboard";
	}

	@DeleteMapping("/cache/products")
	@ResponseBody
	public ResponseEntity<String> clearProductCache() {
		long deleted = productCommandService.clearHomeCache();
		return ResponseEntity.ok("Deleted " + deleted + " cache entries");
	}
}
