import http from "k6/http";
import { BASE_URL } from "./config.js";

// /api 체인은 CSRF 토큰을 XSRF-TOKEN 쿠키로 내려주고 X-XSRF-TOKEN 헤더로 받는다
export const CSRF_COOKIE = "XSRF-TOKEN";
export const CSRF_HEADER = "X-XSRF-TOKEN";

/**
 * VU의 쿠키 저장소에 든 CSRF 토큰. 로그인하면 토큰이 바뀌어 응답 쿠키로 새로 내려오므로,
 * 매번 저장소에서 꺼내 쓰면 바뀐 값을 따로 챙기지 않아도 된다.
 */
export function csrfToken(baseUrl = BASE_URL) {
    const values = http.cookieJar().cookiesForURL(baseUrl)[CSRF_COOKIE];
    return values && values.length > 0 ? values[values.length - 1] : null;
}

/**
 * 쿠키 저장소에 CSRF 토큰이 없으면 /api 요청을 한 번 보내 받아 둔다.
 * 상품 조회는 로그인 없이 열려 있고, /api 요청이면 어느 것이든 쿠키가 내려온다.
 */
export function ensureCsrfToken(baseUrl = BASE_URL) {
    const existing = csrfToken(baseUrl);
    if (existing) return existing;

    const res = http.get(`${baseUrl}/api/products?size=1`, { tags: { name: "csrf_token" } });
    const token = csrfToken(baseUrl);
    if (!token) {
        throw new Error(`csrf cookie not issued: status=${res.status}`);
    }
    return token;
}

/** POST·PATCH·DELETE에 붙일 CSRF 헤더 */
export function csrfHeaders(baseUrl = BASE_URL) {
    return { [CSRF_HEADER]: csrfToken(baseUrl) };
}
