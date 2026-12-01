package com.commerce.global.domain;

/**
 * 로그인한 사람(principal)에서 username을 꺼내는 창구. auth의 로그인 객체가 구현한다.
 * global과 다른 모듈이 auth의 로그인 객체 타입을 몰라도 username을 얻게 하려는 것이다.
 */
public interface LoginPrincipal {

	String getUsername();
}
