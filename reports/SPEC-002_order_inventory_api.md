---
type: Understanding Report
spec: SPEC-002
tier: L
worker_model: "codex/gpt-6.3-astra"
reviewer_model: "google/gemini-4-neon-high"
---

# SPEC-002 · 주문·재고 기본 REST API와 비관적 락 재고 예약 브리핑 리포트

## 1. 3줄 TL;DR

- **Before** — 데이터베이스 스키마만 동결되어 있어 실제로 주문을 만들거나 조회·취소하고 재고를 안전하게 차감·복원하는 API가 없었다.
- **After** — 같은 멱등 키 재전송을 막으면서 마지막 재고 1개에 동시 요청이 몰려도 초과 예약을 차단하고, 취소 시 예약 수량을 한 번만 되돌리는 주문 API가 동작한다.
- **핵심 결정** — 낙관적 락 재시도나 캐시 대신 데이터베이스 행 잠금과 단일 트랜잭션 경계를 먼저 택해, 경합이 잦은 재고 차감과 멱등성 보장을 단순하게 굳혔다.

## 2. 핵심 변경 지도

| 파일 | 역할 | 핵심 변경 |
| --- | --- | --- |
| [`OrderController.java`](../backend/src/main/java/com/joypeb/backend/order/OrderController.java) | HTTP 입구와 식별자 검증 | 주문 생성·조회·취소 3개 엔드포인트를 열고 멱등 키와 8-4-4-4-12 UUID 형식을 먼저 검사한다. |
| [`CreateOrderRequest.java`](../backend/src/main/java/com/joypeb/backend/order/CreateOrderRequest.java) | 요청 본문 엄격 파싱 | 통화 생략 시 `GBP`를 채우고 명시적 `null`, 숫자 문자열·소수, 허용 외 필드, 64자 초과 상품 ID를 400으로 거른다. |
| [`OrderService.java`](../backend/src/main/java/com/joypeb/backend/order/OrderService.java) | 멱등성·트랜잭션 조율 | 재고 잠금 전후에 멱등 키를 비교하고, 삽입 충돌 시 예약을 롤백한 뒤 별도 트랜잭션에서 기존 주문을 재조회한다. |
| [`Inventory.java`](../backend/src/main/java/com/joypeb/backend/inventory/Inventory.java) | 재고 차감·복원 엔티티 | 수량 부족 시 409 충돌 예외를 내고, 복원 시 정수 오버플로를 막으며 버전과 갱신 시각을 함께 올린다. |
| [`OrderApiTest.java`](../backend/src/test/java/com/joypeb/backend/order/OrderApiTest.java) | 실DB 통합·경합 검증 | Testcontainers PostgreSQL에서 수용 기준 22개와 마지막 재고 경합, 동시 취소, 복원 실패 롤백을 확인한다. |

## 3. 실행 흐름도

```mermaid
flowchart LR
  A["주문 생성 요청 진입"] --> B{"헤더·본문 유효?"}
  B -- 아니오 --> E1["400 INVALID_REQUEST"]
  B -- 예 --> C{"기존 멱등 키 존재?"}
  C -- 예 --> D{"입력 4개 필드 일치?"}
  D -- 예 --> OK200["200 기존 주문 반환"]
  D -- 아니오 --> E409K["409 IDEMPOTENCY_KEY_CONFLICT"]
  C -- 아니오 --> L["재고 행 잠금 후 키 재조회"]
  L -- 재고 없음·부족 --> E404["404 또는 409 반환"]
  L -- 차감 후 삽입 성공 --> OK201["201 신규 주문 반환"]
  L -- 타 상품 동시 삽입 충돌 --> RB["예약 롤백 후 새 트랜잭션 재조회"]
  RB --> D
```

## 4. 실제 값으로 따라가는 데이터 여정

예시 입력 — 멱등 키 `key-101`, 상품 `prod-001` (잔여 재고 1개, 버전 0), 요청 수량 `1`, 총액 `2000`, 통화 생략

1. **입구 검증 (`OrderController.java:25-29`, `CreateOrderRequest.java:14-27`)** — 헤더의 멱등 키가 공백이 아닌 1~128자인지 먼저 확인한다. 본문에 통화가 빠져 있으므로 `GBP`로 채우고, 수량과 총액이 양의 정수인지 확인한 뒤 서비스로 넘긴다.
2. **잠금 전후 멱등 키 확인 (`OrderService.java:28-39`)** — 먼저 멱등 키로 기존 주문이 있는지 찾는다. 없으면 `prod-001` 재고 행에 쓰기 잠금을 건 뒤 같은 멱등 키를 한 번 더 찾는다. 잠금을 기다리는 사이 같은 키의 요청이 마지막 재고 1개를 이미 예약했더라도 여기서 바로 잡아 200으로 돌려준다.
3. **차감·삽입과 충돌 복구 (`Inventory.java:22-27`, `OrderService.java:40-54`, `OrderRepository.java:15-21`)** — 잔여 수량을 `1`에서 `0`으로 줄이고 주문을 넣는다. 만약 다른 상품을 잠근 동시 요청이 같은 `key-101`을 먼저 커밋했다면 삽입 결과가 `0`이 되므로 현재 트랜잭션을 롤백해 재고 차감을 되돌리고, 새 트랜잭션에서 기존 주문을 다시 읽어 409 충돌을 반환한다.
4. **응답과 취소 복원 (`OrderService.java:76-85`, `OrderRepository.java:23-28`)** — 생성이 커밋되면 `PENDING` 주문과 버전 `1`의 재고가 남는다. 이후 취소 요청이 오면 한 트랜잭션에서 `PENDING`인 경우에만 상태를 `CANCELLED`로 바꾸고 같은 상품 재고 행을 잠가 수량을 `1`로 복원한다. 복원 도중 예외가 나면 주문 상태도 함께 `PENDING`으로 되돌아간다.

```java
// OrderService.java:34-49 — 잠금 뒤 재조회로 동일 상품 경합을 흡수하고, 삽입 충돌 시 롤백 후 재조회한다.
Inventory stock = lockInventory(request.productId());
// 잠금을 기다리는 동안 같은 키의 주문이 마지막 재고를 예약했을 수 있다.
existing = orders.findByIdempotencyKey(key);
if (existing.isPresent()) {
    return replay(existing.get(), request);
}
stock.reserve(request.quantity());
UUID id = UUID.randomUUID();
int inserted = orders.insert(id, key, request.productId(), request.quantity(),
        request.totalAmount(), request.currency());
if (inserted == 0) {
    // 다른 상품을 잠근 요청이 같은 키를 먼저 사용했다. 재고 예약을 롤백한다.
    tx.setRollbackOnly();
    return null;
}
return new Creation(get(id), true);
```

```java
// OrderService.java:76-85 — 조건부 상태 전이와 재고 복원을 한 트랜잭션으로 묶는다.
@Transactional
OrderResponse cancel(UUID id) {
    int updated = orders.cancelPending(id);
    OrderResponse order = get(id);
    if (updated == 0) {
        throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_CANCELLABLE", "현재 상태에서는 주문을 취소할 수 없습니다.");
    }
    lockInventory(order.productId()).restore(order.quantity());
    return order;
}
```

## 5. Review Hotspots

1. **다른 상품 동시 삽입 충돌 시 롤백 후 재조회 (`OrderService.java:44-54`)** — `inserted == 0` 분기는 기존 주문 행이 삭제되지 않는다는 전제로 새 트랜잭션에서 즉시 재조회한다. 운영에서 주문 물리 삭제를 도입하지 않는 한 안전하며, `OrderApiTest`의 동시 삽입 테스트로 재고 원복(잔여 1, 버전 0)과 409 응답을 실제 DB에서 확인했다.
2. **취소 복원 실패 시 예외 응답 형태 (`OrderService.java:83`, `Inventory.java:29-31`)** — 재고 복원 중 정수 오버플로가 나면 트랜잭션이 롤백되어 주문 `PENDING` 상태와 재고·버전이 그대로 남는다(`SPEC-002-AC19`). 다만 공유 차단 경로인 공통 예외 처리기에 범용 500 JSON 변환기가 없어 비도메인 런타임 예외는 Spring 기본 500으로 나간다.
3. **Worker 단독 검증과 남은 통합 절차 (`specs/002_order_inventory_api/plan.md:15`)** — 이번 감사는 `spec/002-order-inventory-api` 워크트리에서 단독으로 통과했다. 머지 전 Lead가 `--pre-merge` 게이트와 결제 API 등 병렬 브랜치와의 `main` 통합 테스트를 반드시 실행해야 한다.

## 6. What-if 퀴즈

1. 만약 재고가 1개뿐인 상품에 대해 주문을 성공해 재고가 0이 된 뒤, 같은 멱등 키에 존재하지 않는 상품 ID를 담아 다시 요청하면 404와 409 중 무엇이 돌아오고 재고는 어떻게 되는가?
2. 만약 주문 취소 처리 도중 재고 수량을 더하다가 정수 최댓값을 넘어 예외가 발생하면, 직전에 실행한 주문 상태 변경과 재고 버전은 데이터베이스에 어떤 값으로 남는가?
3. 만약 앞으로 취소된 주문을 일정 기간 뒤 데이터베이스에서 물리 삭제하는 배치를 추가한다면, 현재 주문 생성 코드의 어느 지점이 깨질 수 있는가?

<details>
<summary>정답과 해설</summary>

1. 409 `IDEMPOTENCY_KEY_CONFLICT`가 돌아오고 재고는 그대로 0(버전 1)으로 남는다. 유효한 요청은 재고 조회보다 멱등 키 조회와 입력 비교를 먼저 수행하기 때문이다(`OrderService.java:29-32`, `SPEC-002-AC6`, `RULE-004`).
2. 주문은 `PENDING` 상태로 되돌아가고 재고 수량과 버전도 취소 전 값 그대로 남는다. 조건부 상태 갱신과 재고 복원이 하나의 트랜잭션에 묶여 있어 런타임 예외 시 전체가 롤백되기 때문이다(`OrderService.java:76-85`, `Inventory.java:29-31`, `SPEC-002-AC19`, `RULE-007`).
3. 삽입 충돌 후 새 트랜잭션에서 기존 주문을 다시 찾는 줄(`OrderService.java:54`)이 비어 있는 결과를 만나 예외를 낼 수 있다. 물리 삭제 대신 보존 정책이나 소프트 삭제를 유지해야 하며, 불가피하다면 재조회 누락 시 재시도 또는 별도 충돌 처리가 필요하다.

</details>
