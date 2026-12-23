---
type: SDD Plan
spec: SPEC-001
status: done
---

## 구현 순서

Worker는 [명세](spec.md)의 소유 경로인 `backend/src/test/java/com/joypeb/backend/schema/`에 테스트를 작성한다.

- [x] [P] Worker는 Testcontainers PostgreSQL 18에서 Flyway V1과 업무 테이블을 확인한다(AC1).
- [x] [P] Worker는 주문·재고·결제 제약별 SQLSTATE와 첫 성공 결제를 검증한다(AC2~5, AC14~17).
- [x] [P] Worker는 독립 트랜잭션 두 개로 성공 결제의 경합을 재현한다(AC6).
- [x] [P] Worker는 주문·결제·이벤트의 롤백 전후 상태를 비교한다(AC7).
- [x] [P] Worker는 이벤트와 전달 작업의 유일성, 예약 시각, 종료 토큰 제약을 검증한다(AC8~11, AC13, AC18).
- [x] [P] Worker는 동결한 JSON Schema로 정상 예시와 잘못된 UUID를 검증한다(AC12, AC19).
- [x] [S] Worker는 PostgreSQL 테스트와 이벤트 계약 테스트를 실행한 뒤 게이트를 확인한다.
- [ ] [L] Lead는 병합 전에 동결 SQL과 Flyway V1의 일치 여부를 확인하고 통합 테스트를 실행한다.

## 게이트

- [x] Worker는 19개 수용 기준 마커와 테스트 결과를 확인한다.
- [x] Worker는 `reports/SPEC-001_payment_schema.md`를 작성한다.
- [x] Worker는 `./scripts/sdd-gate.sh SPEC-001`의 필수 항목을 모두 통과한다.

- PR #1 수정 후 통과 시각 — 2026-12-23T22:26:31+09:00
- Worker는 소유권, AC 마커 19개, Gradle test·check·compileJava, OpenAPI 검증을 통과했다.
- Worker는 테스트 23개를 재실행했다. 실패하거나 생략한 테스트는 없다.
- Redocly는 루트 계약의 라이선스 경고 한 건을 표시했다.
- [변경 요청](change-request.md) 승인 후 게이트는 프론트엔드 package.json이 없어 pnpm 세 검사를 생략했다.
