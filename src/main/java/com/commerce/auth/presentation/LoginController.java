package com.commerce.auth.presentation;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// 사용자 로그인 화면은 React(/signin)가 맡는다. 서버 렌더링 로그인 화면은 관리자용만 남는다
@Controller
public class LoginController {

	@GetMapping("/admin/login")
	public String adminLoginPage() {
		return "admin/login";
	}
}
