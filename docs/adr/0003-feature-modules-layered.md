# 코드를 기능 모듈과 그 안의 presentation / application / domain / infra 계층으로 나누고, 모듈 사이 순환을 금지한다

controller/service/repository로만 나누던 때는 서비스가 JPA·JDBC·토스 클라이언트·Redis를 직접 알았고, 모듈끼리 서로를 참조했다(order↔payment 등). 그래서 패키지를 기능 먼저(`order`, `payment`, `product`, `cart`, `user`, `auth`, `admin`, 공통 `global`) 나누고, 각 모듈 안을 `presentation / application / domain / infra`로 나눈다(#69). 업무 로직이 기술을 모르고, 모듈 의존이 한쪽으로만 흐르게 해서 고칠 곳을 찾기 쉽고 나중에 모듈을 떼어 내기 쉽게 하려는 것이다.

## 규칙

**모듈 안**: `presentation → application → domain ← infra`. infra는 domain(또는 application)의 인터페이스를 구현한다.

**모듈 사이**
- 다른 모듈은 `application`·`domain`까지만 참조한다. `presentation`·`infra`는 참조하지 않는다. 단, 공통 API 응답 형식(`GeneralResponse`·`ErrorResponse`·`PageResponse`)은 `global.presentation`에 있고 모든 모듈의 presentation이 쓴다.
- 순환은 금지한다. 방향은 `payment → order → cart → product`, `order·cart → user`, `auth → user·admin`, `admin → product`(상품 캐시 비우기)이다.
- 컨트롤러는 현재 사용자를 user의 `CurrentUserService`로 찾는다. username만 필요하면(감사 필드, soft delete) global의 `CurrentUsername`을 쓴다. `CurrentUsername`은 auth의 로그인 객체를 모르고, 로그인 객체가 global의 `LoginPrincipal`을 구현한다(#81). auth가 로그인할 때 사용자를 만드니 user가 auth를 알면 순환이다.
- 거꾸로 알아야 할 때는 **필요한 쪽의 application에 인터페이스를 두고, 정보를 가진 쪽이 구현한다.** 예: 주문 상세가 결제 수단을 보여 줘야 하지만 order는 payment를 모르므로, `order.application.PaymentInfoReader`를 payment의 `PaymentInfoReaderImpl`이 구현한다(#76).

**저장소** (#78~#81)
- aggregate 저장·조회는 domain의 `XxxRepository`, 화면용 조회(Row 반환)는 application의 `XxxQueryRepository`로 나눈다. 구현은 infra의 Spring Data 인터페이스로, 저장은 `JpaXxxRepository extends JpaRepository, XxxRepository`, 조회는 `JpaXxxQueryRepository extends Repository, XxxQueryRepository`로 따로 둔다(구현 클래스는 없다). 조회를 따로 두면 빈이 나뉘어 조회만 가짜로 바꿀 수 있고, 조회 쪽에 save·delete가 아예 없다(#78). `@Query`·`@Lock`은 infra에서 다시 선언한다.
- JDBC가 필요한 곳(batch INSERT, 재고 차감)은 Spring Data fragment(`XxxImpl`)로 같은 인터페이스 뒤에 둔다.
- Row는 저장소가 주고받는 쿼리 모양이다. 위치는 그 타입이 나오는 인터페이스를 따른다. 조회 결과는 `application/row`, batch INSERT·UPDATE 입력은 `domain/row`.
- 엔티티는 JPA 어노테이션을 단 채 domain에 둔다. 매핑 전용 클래스를 따로 두는 비용이 얻는 것보다 크다.

**외부 기술**: 토스는 application의 `PaymentGateway`, 캐시는 Redis를 모르는 인터페이스(`CacheTemplate`)로 두고 구현은 infra에 둔다(#79, #80). 관리자 캐시 비우기도 `CacheTemplate`을 쓴다(#81). PG 응답의 해석(결제 상태, 오류 응답 분류, 결제 수단, 승인 시각)은 infra(`TossPaymentClient`)가 하고, application은 우리 분류(`PgStatus`, `PgApiException.Kind`)로만 분기한다. 같은 오류 응답도 승인·취소에서 분류가 다를 수 있어 분류는 요청 종류별로 한다. PG를 바꾸면 infra만 새로 쓴다.

**DTO**: 서비스 파라미터·반환에 나오면 `application/dto`, 컨트롤러만 쓰면 `presentation/dto`. Mapper는 쓰는 쪽을 따른다. 하위 패키지는 `dto/`·`row/`만 둔다.

**결제 서비스 조합**: `PaymentFacade`는 트랜잭션 없이 토스 호출과 반영 순서를 엮고, `PaymentTxService`·`CancelTxService`가 락을 잡고 한 트랜잭션으로 반영한다. 토스 HTTP 호출이 DB 트랜잭션과 락을 붙잡지 않게 하려는 것이다.

## Considered Options

- **계층 먼저 나누기**(`presentation/order`, `application/order` …): 한 기능을 고치려면 네 곳을 오가야 하고, 모듈 경계가 보이지 않는다.
- **조회 Row를 domain 저장소 인터페이스에 함께 두기**: 처음엔 이렇게 정했다(11-30). 하지만 Row는 화면용 쿼리 모양이지 도메인 개념이 아니고, 구현은 Spring Data 인터페이스 하나로 둘 다 할 수 있어 나누는 비용이 작아 바꿨다(12-01).
- **조회 인터페이스 이름을 `XxxQueryDao`로**: 뜻은 더 정확하지만, 이미 `XxxQueryService`/`XxxCommandService`로 "Query = 읽기"라는 이름 규칙이 있어 `XxxQueryRepository`로 맞췄다.

## Consequences

- **패키지를 옮기기 전에 작은 순환을 먼저 끊었다(#77 준비 커밋).** User가 auth의 OAuth 응답 타입을 받던 것을 값으로 바꿨고, 읽는 곳 없이 product→admin 순환만 만들던 `Product.admin`을 지웠다(등록자는 `created_by`에 남는다. `V7__drop_product_admin_id.sql`). `CacheTemplate`이 상품 캐시 정책에서 가져다 쓰던 재시도 상수는 `CacheTemplate` 안으로 옮겼다.
- **알려진 예외(아직 규칙을 어기는 곳)**
  - 다른 모듈의 aggregate를 객체로 참조한다(`Orders → User`, `OrderProduct → Product`, `Payment → Orders` 등). 목표는 ID 참조지만 #69 범위 밖이다.
- **관리자 주문 목록의 결제 수단은 조인하지 않고 `PaymentInfoReader`로 한 페이지 분을 받아 붙인다(#78).** 조인하려면 order가 `Payment`와 결제 수단 타입을 알아야 했다. 그 대가로 결제 수단 필터를 뺐다(옵션 두 개뿐이고 쓰이지 않았다). 다시 필요하면 결제 내역 화면(payment)에서 거르거나, 승인할 때 주문에 결제 수단을 적어 둔다. `PaymentType`은 `payment.domain`에 있다.
- **판매량은 order가 센다(#43).** 어떤 주문을 판매로 칠지는 주문의 규칙이라, product는 `ProductSalesReader`만 두고 order(`JpaProductSalesReader`)가 인기 상품과 판매량순 검색을 구현한다. 판매는 판매로 치는 상태(`OrderStatus.SOLD`)이고 결제 완료 시각(`Orders.paidAt`)이 기간 안인 주문이다. 기간을 결제 승인 시각(`Payment.approvedAt`)으로 따지면 order가 payment를 조인해야 해서, 주문이 결제 완료가 된 시각을 주문에 따로 적는다. 결제 성공 반영(`PaymentTxService.applyPaymentSuccess`) 한 곳에서 같은 트랜잭션에 같은 값으로 한 번만 적고, 취소돼도 지우지 않는다(`V8__add_orders_paid_at.sql`). 판매량순 검색은 키워드·가격 조건까지 order 쿼리에 들어간다.
  - payment가 구현하면 시각을 두 번 적지 않아도 되지만, 결제 모듈이 상품 검색을 구현하게 된다.
  - 주문 생성 시각으로 따지면 컬럼이 필요 없지만, "결제 완료가 언제였나"와 기준이 달라진다.
  - 결제 승인 때 상품별 판매 집계를 따로 쌓으면 product가 주문을 전혀 모르게 되지만, 취소 반영·날짜별 집계·기존 데이터 채우기까지 일이 커서 성능이나 분리가 필요할 때 다시 본다.
- **규칙은 ArchUnit 테스트로 막는다(#82).** `src/test/java/com/commerce/architecture/ArchitectureTest.java`에 규칙 네 개가 있다. 계층 방향(`layers`), 다른 모듈은 application·domain까지(`otherModulesOnlyThroughApplicationOrDomain`), 모듈 순환 금지(`noModuleCycles`), presentation·application·domain에서 JPA 저장소·JDBC·Redis·HTTP 클라이언트·`EntityManager` 금지(`noInfraTechOutsideInfra`)다. config 계층(`auth.config`, `global.config`)은 조립하는 곳이라 모든 계층을 볼 수 있고, 아무도 config를 보지 않는다.
  - JPQL 문자열 안의 엔티티 이름(예: 다른 모듈 엔티티 조인)은 import가 아니라 잡지 못한다. 쿼리를 리뷰할 때 본다.
