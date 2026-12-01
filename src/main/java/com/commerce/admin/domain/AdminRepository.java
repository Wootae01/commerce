package com.commerce.admin.domain;

import java.util.Optional;

/**
 * 관리자 저장소. 구현은 infra의 Spring Data 인터페이스(JpaAdminRepository)다.
 */
public interface AdminRepository {

	Optional<Admin> findByUsername(String username);
}
