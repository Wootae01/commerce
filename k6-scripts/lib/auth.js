import http from "k6/http";
import { check } from "k6";
import { Trend, Rate } from "k6/metrics";
import { BASE_URL, USER_COUNT, PASSWORD } from "./config.js";
import { CSRF_HEADER, ensureCsrfToken } from "./csrf.js";

export const loginDuration = new Trend("login_duration", true);
export const loginFail = new Rate("login_fail");

/**
 * local 프로필의 개발용 계정(user0~user999)으로 POST /api/login 한다. 성공 204, 실패 401.
 * 로그인 세션(JSESSIONID)과 새 CSRF 토큰은 응답 쿠키로 VU의 쿠키 저장소에 남는다.
 */
export function login(username, baseUrl = BASE_URL) {
    const res = http.post(
        `${baseUrl}/api/login`,
        { username, password: PASSWORD },
        { headers: { [CSRF_HEADER]: ensureCsrfToken(baseUrl) }, tags: { name: "login" } }
    );

    const ok = res.status === 204;
    check(res, { "login 204": () => ok });
    loginDuration.add(res.timings.duration);
    loginFail.add(!ok);
    return res;
}

/**
 * VU마다 처음 한 번만 로그인한다. 쿠키를 반복마다 지우지 않도록 스크립트 options에 noCookiesReset: true가 필요하다.
 * @param {{loggedIn:boolean}} state - VU별 로그인 상태 객체
 */
export function ensureLoggedIn(state) {
    if (state.loggedIn) return;

    const username = `user${(__VU - 1) % USER_COUNT}`;
    const res = login(username);
    if (res.status !== 204) {
        throw new Error(`login failed: ${username}, status=${res.status}, body=${res.body}`);
    }
    state.loggedIn = true;
}
