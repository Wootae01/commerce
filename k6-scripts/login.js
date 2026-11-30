import { sleep } from "k6";
import exec from "k6/execution";
import { login } from "./lib/auth.js";

export const options = {
    scenarios: {
        login_1k: {
            executor: "ramping-vus",
            startVUs: 0,
            stages: [
                { duration: "30s", target: 100 },
                { duration: "60s", target: 1000 },
                { duration: "60s", target: 1000 },
                { duration: "30s", target: 0 },
            ],
            gracefulRampDown: "30s",
        },
    },
    thresholds: {
        http_req_failed: ["rate<0.01"],
        // 토큰을 받는 GET(csrf_token)은 빼고 로그인 POST만 본다
        "http_req_duration{name:login}": ["p(95)<1000"],
    },
};

// 계정이 1000개라면: user0 ~ user999를 순환 사용
const USER_POOL = Number(__ENV.USER_POOL || 1000);

export default function () {
    const username = `user${(exec.vu.idInTest - 1) % USER_POOL}`;

    // 반복마다 쿠키가 초기화되므로 매번 CSRF 토큰을 새로 받고 로그인한다
    login(username);

    sleep(1);
}
