import http from "k6/http";
import { check, sleep } from "k6";
import { BASE_URL } from "./lib/config.js";

// 부하 패턴
export const options = {
    stages: [
        { duration: '15s', target: 50 },
        { duration: '1m', target: 500 },
        { duration: '15s', target: 0 },
    ],
}

// 각 VU가 계속 반복 실행하는 “유저 행동”: 홈 화면의 추천 상품 조회
export default function () {
    const res = http.get(`${BASE_URL}/api/products/featured`);

    check(res, { "status is 200": (r) => r.status === 200 });
    sleep(1);
}
