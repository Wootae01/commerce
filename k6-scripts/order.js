import http from "k6/http";
import { check, sleep } from "k6";
import { Trend, Rate } from "k6/metrics";
import { ensureLoggedIn } from "./lib/auth.js";
import { BASE_URL } from "./lib/config.js";
import { csrfHeaders } from "./lib/csrf.js";

const prepareDuration = new Trend("prepare_duration", true);
const payPrepareFail = new Rate("pay_prepare_fail");

const payConfirmDuration = new Trend("pay_confirm_duration", true);
const payConfirmFail = new Rate("pay_confirm_fail");

export const options = {
    noCookiesReset: true,
    scenarios: {
        order_1k: {
            executor: "constant-vus",
            vus: Number(__ENV.VUS || 400),
            duration: __ENV.DURATION || "5m",
            gracefulStop: "10s",
        },
    },
};

const state = { loggedIn: false };

// 바로구매할 상품과 옵션. 옵션은 반드시 골라야 한다
const PRODUCT_ID = Number(__ENV.PRODUCT_ID || 1);
const OPTION_ID = Number(__ENV.OPTION_ID || 1);

export default function () {
    // 0) 로그인 최초 1회만
    ensureLoggedIn(state);

    // 1) 주문 준비(바로구매)
    const prepareRes = http.post(
        `${BASE_URL}/api/orders`,
        JSON.stringify({
            name: "kim",
            phone: "01012345678",
            address: "충북대학교",
            addressDetail: "전자정보대학",
            requestNote: "fdsaf",
            orderType: "BUY_NOW",
            productId: PRODUCT_ID,
            optionId: OPTION_ID,
            quantity: 1,
        }),
        {
            tags: { name: "pay_prepare" },
            headers: { ...csrfHeaders(), "Content-Type": "application/json" },
        }
    );

    prepareDuration.add(prepareRes.timings.duration);

    const prepared = prepareRes.status === 201;
    check(prepareRes, { "prepare 201": () => prepared });
    payPrepareFail.add(!prepared);
    if (!prepared) {
        console.log(`VU=${__VU} prepare failed status=${prepareRes.status} body=${prepareRes.body}`);
        return;
    }

    const order = prepareRes.json("data");

    // 2) 결제 확정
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
    payConfirmFail.add(confirmRes.status !== 200);

    check(confirmRes, { "confirm 200": (r) => r.status === 200 });

    sleep(1);
}
