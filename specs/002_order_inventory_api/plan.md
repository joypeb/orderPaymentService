---
type: SDD Plan
spec: SPEC-002
status: draft
---

## 구현 순서

- [x] [P] `inventory/**`에 재고 엔티티와 비관적 락(`PESSIMISTIC_WRITE`) 조회·차감·복원 리포지토리를 작성한다.
- [x] [P] `order/**`에 주문 엔티티, 요청·응답 DTO, 주문 서비스, REST 컨트롤러(`POST /api/v1/orders`, `GET /api/v1/orders/{orderId}`, `POST /api/v1/orders/{orderId}/cancel`)를 구현한다.
- [x] [P] 유효한 주문 생성 요청에서 기존 멱등 키 조회·비교를 재고 검사보다 우선 수행하고, 동시 삽입 충돌 시 별도 트랜잭션에서 기존 주문을 재조회해 200 또는 409를 반환한다.
- [x] [P] 주문 취소 시 단일 트랜잭션에서 `PENDING` 조건부 갱신과 예약 수량 복원을 묶고, 복원 실패 시 전체 롤백을 보장한다.
- [x] [S] `backend/src/test/java/com/joypeb/backend/order/`에 Testcontainers PostgreSQL 통합 테스트로 `SPEC-002-AC1`~`SPEC-002-AC22`와 재고·취소 동시성 경합을 검증한다.
- [x] [S] `./scripts/sdd-gate.sh SPEC-002`를 통과하고 하단 구현 사실 메모를 기록한다.
- [ ] [L] Lead는 `SPEC-002` 머지 전 `--pre-merge` 게이트를 확인하고 `main` 통합 테스트를 실행한다.

## 게이트

- [x] 각 `SPEC-002-AC1`~`SPEC-002-AC22`를 테스트 이름 또는 주석에 넣고 테스트를 통과했다.
- [x] 하단 구현 사실 메모(3~5줄)를 작성했다.
- [x] `./scripts/sdd-gate.sh SPEC-002`의 필수 항목을 모두 통과했다.
  - 통과 시각 — `2026-12-24T17:44:07+09:00`
  - 결과 — 소유권, AC 마커, Gradle `test`·`check`·`compileJava`, Redocly 검사를 통과했다. 프론트엔드 `package.json`이 없어 게이트가 pnpm 검사를 생략했다.

## 구현 사실 메모 (Worker 작성, 3~5줄)

- `OrderService`는 재고 잠금 전후에 멱등 키를 조회한다. 삽입 충돌 시 예약을 롤백하고 별도 트랜잭션에서 기존 주문을 비교한다.
- `OrderRepository`는 `PENDING` 주문만 취소한다. `Inventory`는 같은 트랜잭션에서 재고를 복원하고 버전과 갱신 시각을 변경한다.
- `OrderApiTest`는 PostgreSQL에서 수용 기준 22개와 상품 간 멱등 키 충돌, 재고 복원 실패를 검증한다.
- Lead는 병합 전 게이트와 `main` 통합 테스트를 실행한다.
- `sdd-gate.sh` 통과 시각 — `2026-12-24T17:44:07+09:00`
