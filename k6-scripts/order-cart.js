import http from "k6/http";
import { check, sleep } from "k6";
import { Trend, Rate } from "k6/metrics";
import { ensureLoggedIn } from "./lib/auth.js";
import { BASE_URL } from "./lib/config.js";
import { csrfHeaders } from "./lib/csrf.js";

// 부하 패턴
export const options = {
    scenarios: {
        buy_once: {
            executor: "per-vu-iterations",
            vus: Number(__ENV.VUS || 100),
            iterations: 1,      // VU당 딱 1번만 실행
            maxDuration: "5m",
        },
    },
    noCookiesReset: true,
};

const state = { loggedIn: false };
const prepareDuration = new Trend('prepare_duration');
const prepareFail = new Rate('prepare_fail');
const payConfirmDuration = new Trend('confirm_duration');
const payConfirmFail = new Rate('confirm_fail');

const CART_PRODUCT_COUNT = Number(__ENV.CART_PRODUCT_COUNT || 30); // 주문할 장바구니 상품 개수

export default function () {
    sleep(Math.random() * 3); // 0~3초 랜덤 지연으로 접속 분산
    // 1. 로그인
    ensureLoggedIn(state);

    // 2. 장바구니 상품 id 조회 (장바구니는 미리 채워 둔다)
    const cartRes = http.get(`${BASE_URL}/api/cart`, { tags: { name: "cart" } });
    if (cartRes.status !== 200) {
        console.log(`VU=${__VU} cart failed: status=${cartRes.status} body=${cartRes.body}`);
        prepareFail.add(true);
        return;
    }
    const ids = cartRes.json("data.items").map((item) => item.id).slice(0, CART_PRODUCT_COUNT);

    // 3. 장바구니 주문 준비
    const prepareRes = http.post(
        `${BASE_URL}/api/orders`,
        JSON.stringify({
            name: "kim",
            phone: "01012345678",
            address: "충북대학교",
            addressDetail: "전자정보대학",
            requestNote: "fdsaf",
            orderType: "CART",
            cartProductIds: ids,
        }),
        {
            tags: { name: "pay_prepare" },
            headers: { ...csrfHeaders(), "Content-Type": "application/json" },
        }
    );
    prepareDuration.add(prepareRes.timings.duration);

    const prepared = prepareRes.status === 201;
    check(prepareRes, { "prepare 201": () => prepared });
    prepareFail.add(!prepared);
    if (!prepared) {
        console.log(`VU=${__VU} prepare failed status=${prepareRes.status} body=${prepareRes.body}`);
        return;
    }

    // 4. 결제 확정
    const order = prepareRes.json("data");
    const confirmRes = http.post(
        `${BASE_URL}/api/payments/confirm`,
        JSON.stringify({
            orderId: order.orderId,
            paymentKey: `test-payment-key-${__VU}-${Date.now()}`,
            amount: order.amount,
        }),
        {
            tags: { name: "pay_confirm" },
            headers: { ...csrfHeaders(), "Content-Type": "application/json" },
        }
    );
    payConfirmDuration.add(confirmRes.timings.duration);

    const confirmed = confirmRes.status === 200;
    check(confirmRes, { "confirm 200": () => confirmed });
    payConfirmFail.add(!confirmed);
    if (!confirmed) {
        console.log(`VU=${__VU} confirm failed status=${confirmRes.status} body=${confirmRes.body}`);
    }
    sleep(1);
}
