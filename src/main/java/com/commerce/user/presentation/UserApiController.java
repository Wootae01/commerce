package com.commerce.user.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.presentation.dto.GeneralResponse;
import com.commerce.user.application.CurrentUserService;
import com.commerce.user.domain.User;
import com.commerce.user.presentation.dto.UserDTO;
import com.commerce.user.application.UserService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/users/me")
public class UserApiController {

	private final CurrentUserService currentUserService;
	private final UserService userService;

	@GetMapping
	public ResponseEntity<GeneralResponse<UserDTO>> getMyInfo() {
		User user = currentUserService.getCurrentUser();
		return GeneralResponse.toResponseEntity(GeneralResponseCode.OK, UserDTO.from(user));
	}

	@PutMapping
	public ResponseEntity<GeneralResponse<UserDTO>> updateMyInfo(@Valid @RequestBody UserDTO request) {
		User user = currentUserService.getCurrentUser();
		user.updateInfo(request.getName(), request.getPhone(), request.getAddress(), request.getAddressDetail(),
			request.getEmail());
		userService.save(user);
		return GeneralResponse.toResponseEntity(GeneralResponseCode.OK, UserDTO.from(user));
	}
}
