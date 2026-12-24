---
type: SDD Spec
status: stable
verified:
  - by: human:joypeb
    at: "2026-12-24T17:38:29+09:00"
  - by: human:joypeb
    at: "2026-12-24T18:13:05+09:00"
x-sdd:
  id: SPEC-002
  tier: L
  phase: 완료
  depends_on:
    - SPEC-001#contract
  contracts:
    - contracts/api/orders.openapi.yaml
    - contracts/api/root.openapi.yaml
    - contracts/mocks/orders.v1.json
    - contracts/schema/V1__init.sql
  owns:
    - backend/src/main/java/com/joypeb/backend/inventory/**
    - backend/src/main/java/com/joypeb/backend/order/**
    - backend/src/test/java/com/joypeb/backend/order/**
  shared_files_blocked:
    - backend/build.gradle
    - backend/src/main/java/com/joypeb/backend/common/**
    - backend/src/main/resources/db/migration/**
    - backend/src/main/resources/application.yaml
    - backend/src/test/resources/application.properties
---

# SPEC-002 · 주문·재고 기본 REST API와 비관적 락 재고 예약

이 명세의 MUST, MUST NOT, SHOULD, SHOULD NOT, MAY는 RFC 2119에 따라 해석한다.

## 목표

서버는 멱등 키와 비관적 락 기반 재고 예약을 사용해 주문을 생성·조회·취소하는 HTTP API를 제공한다.
Worker는 Testcontainers PostgreSQL 통합 테스트로 [불변식](../../domain/rules.md)과 [주문 계약](../../contracts/api/orders.openapi.yaml)을 검증한다.

## 범위 외 (Non-Goals)

- Redis 멱등성 캐시와 캐시 장애 복구는 후속 명세에서 다룬다.
- 낙관적 락 재고 예약과 락 성능 비교는 후속 명세에서 다룬다.
- 주문 만료 배치와 결제 처리 API는 범위 밖이다.

## 요구사항

- 주문 생성 요청을 받으면 서버는 반드시 `Idempotency-Key` 비공백 여부와 요청 본문을 먼저 검증해야 한다 (MUST).
- 유효한 주문 생성 요청을 받으면 서버는 반드시 재고 검사보다 기존 멱등 키 조회를 먼저 수행해야 한다 (MUST).
- 통화를 생략한 주문 입력을 받으면 서버는 반드시 통화를 `GBP`로 해석해야 한다 (MUST).
- 기존 멱등 키의 상품 ID·수량·금액·통화가 일치하면 서버는 반드시 HTTP 200으로 현재 주문 상태와 시각을 반환해야 한다 (MUST).
- 기존 멱등 키의 입력 값이 다르면 서버는 반드시 HTTP 409와 `IDEMPOTENCY_KEY_CONFLICT`를 반환해야 한다 (MUST).
- 신규 주문을 생성할 때 서버는 반드시 한 트랜잭션에서 재고 행에 비관적 락을 걸고 재고 예약을 수행해야 한다 (MUST).
- 신규 주문 삽입 중 멱등 키가 충돌하면 서버는 반드시 실패 트랜잭션을 롤백한 뒤 기존 주문 행을 재조회해야 한다 (MUST).
- 충돌 후 기존 주문 행을 재조회하면 서버는 반드시 기존 입력 비교 규칙에 따라 200 또는 409를 반환해야 한다 (MUST).
- 재고 수량을 변경할 때 서버는 반드시 `inventory.version`을 1 증가시키고 `updated_at`을 갱신해야 한다 (MUST).
- 주문 취소 요청을 받으면 서버는 반드시 한 트랜잭션에서 주문 `PENDING` 조건부 갱신과 예약 수량 복원을 수행해야 한다 (MUST).
- 주문 취소 중 재고 복원이 실패하면 서버는 반드시 트랜잭션을 롤백해 주문 `PENDING` 상태와 기존 재고·버전을 유지해야 한다 (MUST).
- 서버는 반드시 판매 가능한 수량을 음수로 변경해서는 안 된다 (MUST NOT).

## 수용 기준

동시 주문 경합 테스트는 판매 가능 수량 1개와 요청 수량 1개를 전제로 한다.

- **SPEC-002-AC1** 재고가 충분한 상태에서 유효한 주문을 생성하면 서버는 반드시 HTTP 201로 `PENDING` 주문을 반환해야 한다 (MUST).
- **SPEC-002-AC2** 신규 주문 생성이 성공하면 데이터베이스는 반드시 주문 수량만큼 재고를 차감하고 `inventory.version`을 1 증가시켜야 한다 (MUST).
- **SPEC-002-AC3** 주문 생성 시 통화를 생략하면 서버는 반드시 주문 통화를 `GBP`로 저장해야 한다 (MUST).
- **SPEC-002-AC4** 재고 1개를 모두 예약한 뒤 같은 멱등 키와 같은 입력을 재전송하면 서버는 반드시 HTTP 200으로 기존 주문을 반환해야 한다 (MUST).
- **SPEC-002-AC5** 취소 또는 결제된 주문의 멱등 키와 같은 입력을 재전송하면 서버는 반드시 HTTP 200으로 현재 상태와 시각을 반환해야 한다 (MUST).
- **SPEC-002-AC6** 기존 멱등 키에 없는 상품 ID 등 다른 입력을 보내면 서버는 반드시 HTTP 409와 `IDEMPOTENCY_KEY_CONFLICT`를 반환해야 한다 (MUST).
- **SPEC-002-AC7** 공백뿐인 멱등 키 또는 2147483647을 초과한 수량을 보내면 서버는 반드시 HTTP 400과 `INVALID_REQUEST`를 반환해야 한다 (MUST).
- **SPEC-002-AC8** 신규 멱등 키로 없는 상품 ID를 요청하면 서버는 반드시 HTTP 404와 `INVENTORY_NOT_FOUND`를 반환해야 한다 (MUST).
- **SPEC-002-AC9** 신규 멱등 키로 잔여 수량보다 큰 수량을 요청하면 서버는 반드시 HTTP 409와 `INSUFFICIENT_STOCK`을 반환해야 한다 (MUST).
- **SPEC-002-AC10** 서로 다른 미사용 키로 주문 두 건을 동시에 보내면 서버는 반드시 201과 409 `INSUFFICIENT_STOCK`을 한 건씩 반환해야 한다 (MUST).
- **SPEC-002-AC11** AC10 경합이 끝나면 데이터베이스는 반드시 잔여 재고 0과 `inventory.version` 1회 증가를 유지해야 한다 (MUST).
- **SPEC-002-AC12** 미사용 키 하나로 같은 입력 두 건을 동시에 보내면 서버는 반드시 같은 주문 ID로 201과 200을 반환해야 한다 (MUST).
- **SPEC-002-AC13** AC12 경합이 끝나면 데이터베이스는 반드시 잔여 재고 0과 `inventory.version` 1회 증가를 유지해야 한다 (MUST).
- **SPEC-002-AC14** 존재하는 주문 ID를 조회하면 서버는 반드시 HTTP 200으로 주문 상세를 반환해야 한다 (MUST).
- **SPEC-002-AC15** 없는 주문 ID를 조회하거나 취소하면 서버는 반드시 HTTP 404와 `ORDER_NOT_FOUND`를 반환해야 한다 (MUST).
- **SPEC-002-AC16** 잘못된 UUID 형식으로 주문을 조회하거나 취소하면 서버는 반드시 HTTP 400과 `INVALID_REQUEST`를 반환해야 한다 (MUST).
- **SPEC-002-AC17** `PENDING` 주문을 취소하면 서버는 반드시 HTTP 200으로 `CANCELLED` 상태를 반환해야 한다 (MUST).
- **SPEC-002-AC18** 주문 취소가 성공하면 데이터베이스는 반드시 예약 수량을 복원하고 `inventory.version`을 1 증가시켜야 한다 (MUST).
- **SPEC-002-AC19** 주문 취소 중 재고 복원이 실패하면 데이터베이스는 반드시 주문 `PENDING` 상태와 기존 재고·버전을 유지해야 한다 (MUST).
- **SPEC-002-AC20** `PAID`, `CANCELLED`, `EXPIRED` 상태의 주문을 취소하면 서버는 반드시 HTTP 409와 `ORDER_NOT_CANCELLABLE`을 반환해야 한다 (MUST).
- **SPEC-002-AC21** `PENDING` 주문에 동시 취소 두 건을 보내면 서버는 반드시 200 한 건과 409 `ORDER_NOT_CANCELLABLE` 한 건을 반환해야 한다 (MUST).
- **SPEC-002-AC22** AC21 동시 취소가 끝나면 데이터베이스는 반드시 예약 수량 복원과 `inventory.version` 증가를 한 번씩만 반영해야 한다 (MUST).
