package com.commerce;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.commerce.config.IntegrationTest;
import com.commerce.order.infra.JpaOrderProductRepository;

@IntegrationTest
public class StudyTest {

	@Autowired
	private JpaOrderProductRepository orderProductRepository;

	@Test
	void test() {

	}
}
