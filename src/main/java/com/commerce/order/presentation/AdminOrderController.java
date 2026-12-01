package com.commerce.order.presentation;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriUtils;

import com.commerce.global.domain.ApiException;
import com.commerce.order.domain.OrderStatus;
import com.commerce.order.application.dto.AdminOrderListResponseDTO;
import com.commerce.order.application.dto.AdminOrderSearchCond;
import com.commerce.order.application.OrderCommandService;
import com.commerce.order.application.OrderQueryService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/orders")
@Slf4j
public class AdminOrderController {

	private final OrderQueryService orderQueryService;
	private final OrderCommandService orderCommandService;

	@GetMapping
	public String orderList(AdminOrderSearchCond cond, @RequestParam(defaultValue = "0") int page, Model model) {
		page = Math.max(page, 0);
		log.info("search cond => keyword={}, status={}, paymentType={}, start={}, end={}",
			cond.getKeyword(), cond.getOrderStatus(), cond.getPaymentType(),
			cond.getStartDate(), cond.getEndDate());

		int size = 20; // page size
		Page<AdminOrderListResponseDTO> pageOrder = orderQueryService.getOrderList(cond, PageRequest.of(page, size));
		model.addAttribute("orders", pageOrder.getContent());
		model.addAttribute("page", pageOrder);

		String qs = buildQs(cond);
		model.addAttribute("qs", qs);

		return "admin/order-list";
	}

	@PostMapping("/status")
	public String changeStatus(@RequestParam(value = "orderIds", required = false) List<Long> orderIds,
							   @RequestParam(value = "status", required = false) OrderStatus status,
							   @RequestParam(defaultValue = "") String qs,
							   @RequestParam(defaultValue = "0") int page,
							   RedirectAttributes redirectAttributes) {
		// 보던 검색 조건·페이지로 돌아간다
		String redirect = "redirect:/admin/orders?page=" + Math.max(page, 0) + (qs.isBlank() ? "" : "&" + qs);
		if (orderIds == null || orderIds.isEmpty() || status == null) {
			return redirect;
		}
		try {
			orderCommandService.changeStatus(orderIds, status);
		} catch (ApiException e) {
			log.warn("주문 상태 변경 거절: orderIds={}, status={}, message={}", orderIds, status, e.getMessage());
			redirectAttributes.addFlashAttribute("statusChangeError", e.getMessage());
		}

		return redirect;
	}

	private static String buildQs(AdminOrderSearchCond cond) {
		List<String> parts = new ArrayList<>();
		if (cond.getKeyword() != null && !cond.getKeyword().isBlank()) {
			parts.add("keyword=" + UriUtils.encodeQueryParam(cond.getKeyword(), StandardCharsets.UTF_8));
		}
		if (cond.getStartDate() != null) {
			parts.add("startDate=" + cond.getStartDate()); // yyyy-MM-dd면 그대로 OK
		}
		if (cond.getEndDate() != null) {
			parts.add("endDate=" + cond.getEndDate());
		}
		if (cond.getOrderStatus() != null) {
			parts.add("orderStatus=" + cond.getOrderStatus().name());
		}
		if (cond.getPaymentType() != null) {
			parts.add("paymentType=" + cond.getPaymentType().name());
		}

		return String.join("&", parts);
	}

}
