-- Migration script: 주문에 결제 완료 시각(paid_at)을 채운다. (#43)
-- 판매량(인기 상품, 판매량순 검색)을 order가 결제(payment)를 조인하지 않고 주문 상태 + paid_at으로 세게 바꿨다.
-- paid_at은 주문이 결제 완료(PAID)가 된 시각이고, 결제 성공을 반영할 때 결제 승인 시각(payment.approved_at)과 같은 값으로 한 번만 적는다.
-- 취소돼도 지우지 않는다(판매 여부는 상태로 거른다).

-- 순서: 새 코드를 배포한 뒤 실행한다. 배포하면 ddl-auto=update가 orders.paid_at 컬럼(datetime NULL)을 만든다.
--       실행하기 전까지는 기존 주문의 paid_at이 비어 있어 인기 상품·판매량순 검색에서 배포 전 주문이 빠진다.
--       paid_at이 빈 주문만 고치므로 다시 실행해도 결과가 같다.

-- Step 1: 결제가 승인된 주문의 paid_at을 결제 승인 시각으로 채운다. 그 뒤 취소된 주문도 결제 완료가 된 적은 있으므로 채운다.
UPDATE orders o
JOIN payment p ON p.order_id = o.order_id
SET o.paid_at = p.approved_at
WHERE o.paid_at IS NULL
  AND p.approved_at IS NOT NULL;

-- Step 2: 확인. 아래 숫자가 0이어야 한다.
--         sold_without_paid_at: 판매로 치는 상태(PAID·PREPARING·SHIPPING·DELIVERED)인데 paid_at이 빈 주문.
--         0이 아니면 그 주문의 payment 행과 approved_at을 직접 확인한다.
SELECT COUNT(*) AS sold_without_paid_at
FROM orders
WHERE order_status IN ('PAID', 'PREPARING', 'SHIPPING', 'DELIVERED')
  AND paid_at IS NULL;
