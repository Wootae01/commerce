package com.commerce.admin.infra;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.commerce.admin.domain.Admin;
import com.commerce.admin.domain.AdminRepository;

// domain AdminRepository의 구현
public interface JpaAdminRepository extends JpaRepository<Admin, Long>, AdminRepository {

	@Override
	Optional<Admin> findByUsername(String username);
}
