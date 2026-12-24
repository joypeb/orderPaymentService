---
type: SDD Plan
spec: SPEC-002
status: draft
---

## 구현 순서

- [ ] [P] `inventory/**`에 재고 엔티티와 비관적 락(`PESSIMISTIC_WRITE`) 조회·차감·복원 리포지토리를 작성한다.
- [ ] [P] `order/**`에 주문 엔티티, 요청·응답 DTO, 주문 서비스, REST 컨트롤러(`POST /api/v1/orders`, `GET /api/v1/orders/{orderId}`, `POST /api/v1/orders/{orderId}/cancel`)를 구현한다.
- [ ] [P] 유효한 주문 생성 요청에서 기존 멱등 키 조회·비교를 재고 검사보다 우선 수행하고, 동시 삽입 충돌 시 별도 트랜잭션에서 기존 주문을 재조회해 200 또는 409를 반환한다.
- [ ] [P] 주문 취소 시 단일 트랜잭션에서 `PENDING` 조건부 갱신과 예약 수량 복원을 묶고, 복원 실패 시 전체 롤백을 보장한다.
- [ ] [S] `backend/src/test/java/com/joypeb/backend/order/`에 Testcontainers PostgreSQL 통합 테스트로 `SPEC-002-AC1`~`SPEC-002-AC22`와 재고·취소 동시성 경합을 검증한다.
- [ ] [S] `./scripts/sdd-gate.sh SPEC-002`를 통과하고 하단 구현 사실 메모를 기록한다.
- [ ] [L] Lead는 `SPEC-002` 머지 전 `--pre-merge` 게이트를 확인하고 `main` 통합 테스트를 실행한다.

## 게이트

- [ ] 각 `SPEC-002-AC1`~`SPEC-002-AC22`를 테스트 이름 또는 주석에 넣고 테스트를 통과했다.
- [ ] 하단 구현 사실 메모(3~5줄)를 작성했다.
- [ ] `./scripts/sdd-gate.sh SPEC-002`의 필수 항목을 모두 통과했다.
  - 통과 시각 —
  - 결과 —

## 구현 사실 메모 (Worker 작성, 3~5줄)

- 핵심 변경 —
- 검증 근거 —
- 제약·남은 통합 —
- `sdd-gate.sh` 통과 시각 —
