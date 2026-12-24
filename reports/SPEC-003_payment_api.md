---
type: Understanding Report
spec: SPEC-003
tier: L
worker_model: "codex/gpt-6.3-astra"
reviewer_model: "google/gemini-4-neon-high"
---

# SPEC-003 · 결제 기본 REST API와 Transactional Outbox 기록 브리핑 리포트

## 1. 3줄 TL;DR

- **Before** — 주문과 결제 테이블만 준비돼 있었고 결제를 만들거나 조회할 HTTP 입구가 없었다.
- **After** — 같은 요청을 여러 번 보내도 승인은 한 번만 일어난다. 결제가 성공하면 주문 완료와 성공 이벤트 기록이 한 번에 저장되고, 중간에 실패하면 아무 흔적도 남지 않는다.
- **핵심 결정** — 중복 결제 차단을 메모리 잠금이나 캐시 대신 데이터베이스 유일 제약과 조건부 갱신에 맡겼다. Redis 캐시와 외부 결제사 연동은 다음 단계로 미뤘다.

## 2. 핵심 변경 지도

| 파일 | 역할 | 핵심 변경 |
| --- | --- | --- |
| `backend/src/main/java/com/joypeb/backend/payment/PaymentController.java` | 입구 검사기 | 멱등 키, 주문 ID 단일 필드, 정규 UUID 형식을 DB 조회 전에 검증하고 201/200 응답을 가른다. |
| `backend/src/main/java/com/joypeb/backend/payment/PaymentService.java` | 결제 흐름 제어 | 기존 키 우선 조회 → 트랜잭션 내 삽입·승인·완료·이벤트 기록 → 삽입 실패 시 재조회 순서를 조율한다. |
| `backend/src/main/java/com/joypeb/backend/payment/PaymentRepository.java` | 핵심 SQL 계층 | 주문 금액·통화 복사 삽입, 대기 주문 조건부 완료, 결제 행 기반 이벤트 payload 삽입을 처리한다. |
| `backend/src/main/java/com/joypeb/backend/payment/PaymentAuthorizer.java` | 동기 Mock 승인기 | 기본적으로 성공을 돌려주는 승인 포트다. 테스트에서 실패·경합 상황을 주입하는 지점이다. |
| `backend/src/test/java/com/joypeb/backend/payment/PaymentApiTest.java` | 통합 검증 스위트 | PostgreSQL 컨테이너에서 AC1~AC20, 두 가지 동시성 경합, 이벤트 JSON 스키마를 11개 테스트로 확인한다. |

## 3. 실행 흐름도

```mermaid
flowchart LR
  A["결제 생성 요청"] --> B{"키·본문·UUID 정상?"}
  B -- 아니오 --> X["400 INVALID_REQUEST"]
  B -- 예 --> C{"같은 멱등 키 존재?"}
  C -- 있음 --> R{"주문 ID 일치?"}
  R -- 예 --> R200["200 기존 결제 반환"]
  R -- 아니오 --> R409["409 IDEMPOTENCY_KEY_CONFLICT"]
  C -- 없음 --> D["PENDING 주문에서 금액 복사 삽입"]
  D -- 삽입 0건 --> G["롤백 후 키 재조회: 200/409 또는 주문 상태별 404/409"]
  D -- 승인 실패 --> F["결제 FAILED 커밋 후 201 반환"]
  D -- 승인 성공 --> E["주문 PAID + 결제 SUCCEEDED + 이벤트 1건 커밋 후 201"]
  E -- 주문 선점 실패 또는 이벤트 오류 --> H["트랜잭션 전체 롤백"]
```

## 4. 실제 값으로 따라가는 데이터 여정

예시 입력 — 멱등 키 `key-abc`, 주문 `1111…1111`(대기 상태, 금액 `4,000,000,001`, 통화 `USD`)

1. **입구 검증 (`PaymentController.java:28-34`)** — 멱등 키가 비었거나 128자를 넘으면 DB를 보지 않고 400을 돌려준다. 요청 본문은 문자열 주문 ID 한 개만 받고 금액 같은 추가 필드가 섞여도 400으로 막는다.
2. **기존 키 우선 조회 (`PaymentService.java:31-34`)** — 주문 상태를 보기 전에 `key-abc`로 저장된 결제가 있는지 먼저 찾는다. 이미 있으면 주문 ID만 비교해 같으면 200, 다르면 409를 반환하므로 주문이 이미 완료된 뒤 재전송해도 200이 나온다.
3. **금액 복사 삽입 (`PaymentRepository.java:33-42`)** — 새 요청은 주문이 대기 상태일 때만 주문 테이블의 금액(`4,000,000,001`)과 통화(`USD`)를 그대로 복사해 결제 행을 넣는다. 클라이언트가 금액을 조작할 경로가 없으며, 같은 키가 먼저 들어갔으면 삽입을 건너뛴다.
4. **승인과 원자적 확정 (`PaymentService.java:58-67`)** — 승인이 거절되면 결제만 실패로 저장하고 주문과 재고는 건드리지 않는다. 승인이 통과하면 주문을 완료로 바꾼 뒤 결제 성공과 이벤트 1건을 같은 트랜잭션에 넣고, 주문 갱신이 0건이거나 이벤트 삽입이 깨지면 앞선 삽입까지 통째로 되돌린다.
5. **삽입 0건 복구 (`PaymentService.java:47-55`)** — 삽입이 비어 있으면 트랜잭션을 롤백하고 멱등 키를 다시 조회한다. 방금 다른 요청이 같은 키를 커밋했다면 2번 규칙으로 200/409를 주고, 키가 끝내 없으면 주문 부재 시 404, 결제 불가 상태면 409를 돌려준다.

```java
// PaymentRepository.java:33-42 — 대기 주문의 금액·통화를 그대로 복사하고 같은 키 충돌은 무시한다
Optional<Payment> insertPending(String key, UUID orderId) {
    return db.sql("""
            INSERT INTO payments (id, order_id, idempotency_key, amount, currency)
            SELECT gen_random_uuid(), id, ?, total_amount, currency FROM orders
            WHERE id = ? AND status = 'PENDING'
            ON CONFLICT (idempotency_key) DO NOTHING
            RETURNING %s
            """.formatted(COLUMNS))
            .params(key, orderId).query(Payment.class).optional();
}
```

```java
// PaymentService.java:58-67 — 승인 성공 시 주문 완료·결제 성공·이벤트 삽입을 한 트랜잭션으로 묶는다
private Payment authorize(Payment payment) {
    if (!authorizer.authorize(payment)) {
        return repository.finish(payment.paymentId(), "FAILED");
    }
    if (!repository.markPaid(payment.orderId())) {
        throw notPayable();
    }
    Payment success = repository.finish(payment.paymentId(), "SUCCEEDED");
    repository.insertEvent(success.paymentId());
    return success;
}
```

## 5. Review Hotspots

1. **DB 트랜잭션 내부의 승인 호출 (`PaymentService.java:36-41,58-59`)** — 지금은 즉시 끝나는 동기 Mock이라 문제가 없다. 실제 외부 PG 연동으로 바뀌어 응답이 수 초 걸리면 DB 커넥션과 결제 행을 오래 붙잡게 되므로, PG 연동 스펙에서 트랜잭션 밖으로 분리해야 한다.
2. **이벤트 삽입 실패 시 500 응답 형식 (`PaymentService.java:66`)** — 이벤트 중복 삽입 실패가 나면 주문·결제·이벤트 모두 깨끗하게 롤백되는 것을 테스트로 확인했다(AC4·AC5). 다만 공통 5xx 처리기가 없어 응답 본문은 계약의 오류 JSON이 아닌 스프링 기본 500이다. 계약에 5xx 정의가 없어 비차단이며, Lead가 공통 5xx 응답 정책을 정할 지점이다.
3. **주문 API(SPEC-002) 미통합 `[L]` 구간 (`PaymentApiTest.java:59-68`)** — 이번 테스트는 주문 행을 SQL로 직접 넣어 결제 API를 검증했다. 실제 주문 생성→결제 E2E와 주문 취소·결제가 동시에 들어올 때의 재고 복원 경합은 Lead 통합 단계에서 확인해야 한다.

## 6. What-if 퀴즈

1. 만약 같은 멱등 키 `key-abc`로 요청 두 건이 동시에 들어왔는데, 먼저 삽입한 요청이 이벤트 저장에서 실패해 롤백되면 뒤따른 요청은 어떤 결과를 받는가?
2. 만약 서로 다른 멱등 키를 가진 요청 두 건이 같은 대기 주문에 동시에 승인 성공을 받으면, 패자 요청의 HTTP 상태와 데이터베이스에 남는 행은 어떻게 되는가?
3. 만약 추후 승인기를 3초 걸리는 외부 PG 호출로 교체하면서 현재 트랜잭션 구조를 그대로 두면, 가장 먼저 터지는 운영 병목과 고쳐야 할 지점은 어디인가?

<details>
<summary>정답과 해설</summary>

1. 뒤따른 요청은 처음 키 조회에서 비어 있어 삽입으로 진입하고, PostgreSQL이 선행 트랜잭션 종료까지 대기시킨다. 선행 트랜잭션이 롤백되면 키가 비므로 뒤따른 요청이 직접 삽입·승인·커밋을 끝내고 HTTP 201을 받는다. 반대로 선행 요청이 커밋됐다면 삽입 0건 → 재조회 → HTTP 200을 받는다 (`PaymentRepository.java:38`, `PaymentService.java:47-50`, `SPEC-003-AC5`, `SPEC-003-AC12`).
2. 두 요청 모두 결제 행을 먼저 넣지만 `markPaid`의 주문 행 갱신 잠금에서 직렬화된다. 승자가 주문을 완료하고 커밋하면 패자는 조건부 갱신 0건을 받아 예외를 던지고, 같은 트랜잭션의 패자 결제 행까지 롤백돼 HTTP 409 `ORDER_NOT_PAYABLE`을 받는다. DB에는 주문 완료 상태, 성공 결제 1건, 이벤트 1건만 남는다 (`PaymentService.java:62-63`, `RULE-009`, `RULE-010`, `SPEC-003-AC17`, `SPEC-003-AC18`).
3. 외부 PG 응답을 기다리는 3초 동안 요청마다 DB 커넥션과 결제 행 잠금을 점유해 커넥션 풀이 빠르게 고갈된다. 같은 키 재전송도 선행 트랜잭션이 끝날 때까지 삽입 단계에서 블로킹된다. `PaymentService.java:36-41`에서 결제 대기 행만 먼저 커밋하고 승인은 트랜잭션 밖에서 수행한 뒤 결과만 짧은 트랜잭션으로 반영하도록 2단계로 나누어야 하며, 대기 중 재전송 응답 규칙도 결제 계약에 추가해야 한다.

</details>
