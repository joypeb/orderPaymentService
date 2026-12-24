---
type: SDD Spec
status: stable
verified:
  - by: human:joypeb
    at: "2026-12-24T17:38:29+09:00"
  - by: human:joypeb
    at: "2026-12-24T18:13:05+09:00"
x-sdd:
  id: SPEC-003
  tier: L
  phase: 완료
  depends_on:
    - SPEC-001#contract
    - SPEC-002#contract
  contracts:
    - contracts/api/payments.openapi.yaml
    - contracts/api/root.openapi.yaml
    - contracts/mocks/payments.v1.json
    - contracts/schema/V1__init.sql
    - contracts/schema/payment-succeeded.v1.json
  owns:
    - backend/src/main/java/com/joypeb/backend/payment/**
    - backend/src/test/java/com/joypeb/backend/payment/**
  shared_files_blocked:
    - backend/build.gradle
    - backend/src/main/java/com/joypeb/backend/common/**
    - backend/src/main/resources/db/migration/**
    - backend/src/main/resources/application.yaml
    - backend/src/test/resources/application.properties
---

# SPEC-003 · 결제 기본 REST API와 Transactional Outbox 기록

이 명세의 MUST, MUST NOT, SHOULD, SHOULD NOT, MAY는 RFC 2119에 따라 해석한다.

## 목표

서버는 멱등 키와 동기 Mock 결제 승인을 사용해 결제를 생성·조회하는 HTTP API를 제공한다.
결제가 성공하면 서버는 결제 성공, 주문 `PAID` 전이, 결제 성공 이벤트 삽입을 한 트랜잭션으로 커밋한다.
Worker는 Testcontainers PostgreSQL 통합 테스트로 [불변식](../../domain/rules.md)과 [결제 계약](../../contracts/api/payments.openapi.yaml)을 검증한다.

## 범위 외 (Non-Goals)

- Redis 멱등성 캐시와 캐시 장애 복구는 후속 명세에서 다룬다.
- 실제 PG사 연동과 2단계 비동기 승인 콜백은 범위 밖이다.
- Kafka 이벤트 발행 워커와 웹훅 전달 워커는 후속 명세에서 다룬다.

## 요구사항

- 결제 생성 요청을 받으면 서버는 반드시 `Idempotency-Key` 비공백 여부와 요청 본문을 먼저 검증해야 한다 (MUST).
- 유효한 결제 생성 요청을 받으면 서버는 반드시 주문 검사보다 기존 멱등 키 조회를 먼저 수행해야 한다 (MUST).
- 기존 멱등 키와 주문 ID가 일치하면 서버는 반드시 재승인 없이 기존 결제를 HTTP 200으로 반환해야 한다 (MUST).
- 기존 멱등 키와 주문 ID가 다르면 서버는 반드시 HTTP 409와 `IDEMPOTENCY_KEY_CONFLICT`를 반환해야 한다 (MUST).
- 신규 결제를 생성할 때 서버는 반드시 주문 테이블에서 금액과 통화를 읽어 결제를 생성해야 한다 (MUST).
- 신규 결제 삽입 중 멱등 키가 충돌하면 서버는 반드시 실패 트랜잭션을 롤백한 뒤 기존 결제 행을 재조회해야 한다 (MUST).
- 충돌 후 기존 결제 행을 재조회하면 서버는 반드시 기존 입력 비교 규칙에 따라 200 또는 409를 반환해야 한다 (MUST).
- 결제 승인이 성공하면 서버는 반드시 주문 `PAID` 전이, 결제 성공, `outbox_events` 삽입을 한 트랜잭션으로 커밋해야 한다 (MUST).
- 주문 `PENDING` 조건부 갱신 건수가 0이거나 이벤트 삽입이 실패하면 서버는 반드시 결제 성공 트랜잭션을 롤백해야 한다 (MUST).
- 결제 성공 이벤트를 저장할 때 서버는 반드시 `outbox_events.id`를 `payload.eventId`로 기록해야 한다 (MUST).
- 결제 성공 이벤트를 저장할 때 서버는 반드시 결제·주문 행의 `paymentId`·`orderId`·`amount`·`currency`를 payload에 동일하게 기록해야 한다 (MUST).
- 결제 승인이 실패하면 서버는 반드시 주문 상태를 변경하거나 결제 성공 이벤트를 삽입해서는 안 된다 (MUST NOT).
- 결제 모듈은 반드시 `order/**` 패키지를 수정하지 않고 데이터베이스 계약으로 주문 행을 조회·갱신해야 한다 (MUST).

## 수용 기준

동시 결제 경합 테스트는 같은 `PENDING` 주문과 두 요청 모두 승인 성공을 전제로 한다.

- **SPEC-003-AC1** `PENDING` 주문에 유효한 멱등 키로 결제 승인이 성공하면 서버는 반드시 HTTP 201로 `SUCCEEDED` 결제를 반환해야 한다 (MUST).
- **SPEC-003-AC2** 결제 승인이 성공하면 데이터베이스는 반드시 주문 상태를 `PAID`로 갱신하고 `outbox_events`에 이벤트 한 건을 저장해야 한다 (MUST).
- **SPEC-003-AC3** 저장한 `outbox_events.payload`는 반드시 [이벤트 계약](../../contracts/schema/payment-succeeded.v1.json)을 통과하고 `eventId`·`paymentId`·`orderId`·`amount`·`currency`가 DB 행과 일치해야 한다 (MUST).
- **SPEC-003-AC4** 이벤트 삽입이 실패하면 데이터베이스는 반드시 주문 `PENDING` 상태를 유지해야 한다 (MUST).
- **SPEC-003-AC5** 이벤트 삽입이 실패하면 데이터베이스는 반드시 해당 시도의 결제 행과 이벤트 행을 남겨서는 안 된다 (MUST NOT).
- **SPEC-003-AC6** 테스트에서 결제 승인 실패를 지정하면 서버는 반드시 HTTP 201로 `FAILED` 결제를 반환해야 한다 (MUST).
- **SPEC-003-AC7** 결제 승인이 실패하면 서버는 반드시 주문 상태와 예약 재고를 변경하거나 결제 성공 이벤트를 생성해서는 안 된다 (MUST NOT).
- **SPEC-003-AC8** 승인 실패 후 같은 멱등 키와 주문 ID를 재전송하면 서버는 반드시 재승인 없이 기존 `FAILED`를 HTTP 200으로 반환해야 한다 (MUST).
- **SPEC-003-AC9** 실패 결제만 있는 `PENDING` 주문에 새 멱등 키로 결제를 생성하면 서버는 반드시 새 성공 결제를 허용해야 한다 (MUST).
- **SPEC-003-AC10** 성공 결제로 주문이 `PAID`가 된 뒤 같은 키와 주문 ID를 재전송하면 서버는 반드시 HTTP 200으로 기존 결제를 반환해야 한다 (MUST).
- **SPEC-003-AC11** 기존 멱등 키에 없는 주문 ID 등 다른 주문 ID를 보내면 서버는 반드시 HTTP 409와 `IDEMPOTENCY_KEY_CONFLICT`를 반환해야 한다 (MUST).
- **SPEC-003-AC12** 미사용 키 하나로 동시 결제 두 건을 보내면 서버는 반드시 같은 결제 ID로 201과 200을 반환해야 한다 (MUST).
- **SPEC-003-AC13** AC12 경합이 끝나면 데이터베이스는 반드시 성공 결제 한 건과 결제 성공 이벤트 한 건만 남겨야 한다 (MUST).
- **SPEC-003-AC14** 공백뿐인 멱등 키나 잘못된 요청 본문·조회 UUID를 보내면 서버는 반드시 HTTP 400과 `INVALID_REQUEST`를 반환해야 한다 (MUST).
- **SPEC-003-AC15** 신규 멱등 키로 없는 주문 ID를 요청하면 서버는 반드시 HTTP 404와 `ORDER_NOT_FOUND`를 반환해야 한다 (MUST).
- **SPEC-003-AC16** 신규 멱등 키로 `PAID`, `CANCELLED`, `EXPIRED` 주문에 결제를 요청하면 서버는 반드시 HTTP 409와 `ORDER_NOT_PAYABLE`을 반환해야 한다 (MUST).
- **SPEC-003-AC17** 서로 다른 미사용 키로 결제 두 건을 동시에 보내면 서버는 반드시 201과 409 `ORDER_NOT_PAYABLE`을 한 건씩 반환해야 한다 (MUST).
- **SPEC-003-AC18** AC17 경합이 끝나면 데이터베이스는 반드시 패자 변경을 롤백하고 주문 `PAID`, 성공 결제 한 건, 이벤트 한 건을 유지해야 한다 (MUST).
- **SPEC-003-AC19** 존재하는 결제 ID를 조회하면 서버는 반드시 HTTP 200으로 결제 상세를 반환해야 한다 (MUST).
- **SPEC-003-AC20** 없는 결제 ID를 조회하면 서버는 반드시 HTTP 404와 `PAYMENT_NOT_FOUND`를 반환해야 한다 (MUST).
