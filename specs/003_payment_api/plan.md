---
type: SDD Plan
spec: SPEC-003
status: draft
---

## 구현 순서

- [ ] [P] `payment/**`에 결제 승인 포트(`PaymentAuthorizer`)와 기본 동기 Mock 구현체(기본 성공 반환)를 작성한다.
- [ ] [P] `payment/**`에 `orders` 조회·조건부 `PAID` 갱신, `payments` 저장·조회, `outbox_events` 삽입 리포지토리를 구현한다.
- [ ] [P] `payment/**`에 결제 서비스(기존 멱등 키 조회·비교 우선, 동시 삽입 충돌 재조회, 성공 시 원자적 커밋 및 이벤트 실패 롤백, 실패 시 `FAILED` 기록)와 REST 컨트롤러(`POST /api/v1/payments`, `GET /api/v1/payments/{paymentId}`)를 구현한다.
- [ ] [S] `backend/src/test/java/com/joypeb/backend/payment/`에 Testcontainers PostgreSQL 통합 테스트로 `SPEC-003-AC1`~`SPEC-003-AC20`, 동시성 경합, `payment-succeeded.v1.json` 스키마 및 필드 일치를 검증한다.
- [ ] [S] `./scripts/sdd-gate.sh SPEC-003`를 통과하고 하단 구현 사실 메모를 기록한다.
- [ ] [L] Lead는 `SPEC-003` 머지 전 `--pre-merge` 게이트를 확인하고 `SPEC-002`와 연동해 주문→결제 E2E, 취소 선확정 시 결제 롤백, 결제 선확정 시 재고 미복원을 통합 테스트로 검증한다.

## 게이트

- [ ] 각 `SPEC-003-AC1`~`SPEC-003-AC20`를 테스트 이름 또는 주석에 넣고 테스트를 통과했다.
- [ ] 하단 구현 사실 메모(3~5줄)를 작성했다.
- [ ] `./scripts/sdd-gate.sh SPEC-003`의 필수 항목을 모두 통과했다.
  - 통과 시각 —
  - 결과 —

## 구현 사실 메모 (Worker 작성, 3~5줄)

- 핵심 변경 —
- 검증 근거 —
- 제약·남은 통합 —
- `sdd-gate.sh` 통과 시각 —
