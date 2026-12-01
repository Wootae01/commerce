package com.commerce.admin.domain;

import com.commerce.global.domain.BaseUpdatableEntity;
import com.commerce.global.domain.RoleType;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class Admin extends BaseUpdatableEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String username;
	private String password;

	@Enumerated(value = EnumType.STRING)
	private RoleType role = RoleType.ROLE_ADMIN;
}
