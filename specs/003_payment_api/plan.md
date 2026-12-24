---
type: SDD Plan
spec: SPEC-003
status: draft
---

## 구현 순서

- [x] [P] `payment/**`에 결제 승인 포트(`PaymentAuthorizer`)와 기본 동기 Mock 구현체(기본 성공 반환)를 작성한다.
- [x] [P] `payment/**`에 `orders` 조회·조건부 `PAID` 갱신, `payments` 저장·조회, `outbox_events` 삽입 리포지토리를 구현한다.
- [x] [P] `payment/**`에 결제 서비스(기존 멱등 키 조회·비교 우선, 동시 삽입 충돌 재조회, 성공 시 원자적 커밋 및 이벤트 실패 롤백, 실패 시 `FAILED` 기록)와 REST 컨트롤러(`POST /api/v1/payments`, `GET /api/v1/payments/{paymentId}`)를 구현한다.
- [x] [S] `backend/src/test/java/com/joypeb/backend/payment/`에 Testcontainers PostgreSQL 통합 테스트로 `SPEC-003-AC1`~`SPEC-003-AC20`, 동시성 경합, `payment-succeeded.v1.json` 스키마 및 필드 일치를 검증한다.
- [x] [S] `./scripts/sdd-gate.sh SPEC-003`를 통과하고 하단 구현 사실 메모를 기록한다.
- [ ] [L] Lead는 `SPEC-003` 머지 전 `--pre-merge` 게이트를 확인하고 `SPEC-002`와 연동해 주문→결제 E2E, 취소 선확정 시 결제 롤백, 결제 선확정 시 재고 미복원을 통합 테스트로 검증한다.

## 게이트

- [x] 각 `SPEC-003-AC1`~`SPEC-003-AC20`를 테스트 이름 또는 주석에 넣고 테스트를 통과했다.
- [x] 하단 구현 사실 메모(3~5줄)를 작성했다.
- [x] `./scripts/sdd-gate.sh SPEC-003`의 필수 항목을 모두 통과했다.
  - 통과 시각 — 2026-12-24T17:43:46+09:00
  - 결과 — 소유권, AC 마커, Gradle `test`(34건)·`check`·`compileJava`, Redocly 검증을 통과했다. 게이트는 `package.json`이 없어 프론트엔드 검증을 생략했다.

## 구현 사실 메모 (Worker 작성, 3~5줄)

- 핵심 변경 — `PaymentController`는 결제 생성·조회를 제공한다. `PaymentService`와 `PaymentRepository`는 승인 성공, 주문 결제 완료, 이벤트 삽입을 함께 커밋한다.
- 검증 근거 — `PaymentApiTest`는 PostgreSQL에서 `SPEC-003-AC1`~`SPEC-003-AC20`을 검증했다. 테스트는 멱등 키 경합, 승인 실패, 이벤트 중복 삽입 롤백과 이벤트 스키마를 확인했다.
- 제약·남은 통합 — Lead는 [L] 단계에서 SPEC-002와 주문·결제 흐름, 취소 경합과 재고 복원을 검증한다.
- `sdd-gate.sh` 통과 시각 — 2026-12-24T17:43:46+09:00 (Worker 필수 항목 PASS)
