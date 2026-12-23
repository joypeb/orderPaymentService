---
type: SDD Spec
status: stable
verified:
  - by: human:joypeb
    at: "2026-12-23T21:44:11+09:00"
  - by: human:joypeb
    at: "2026-12-23T22:21:50+09:00"
x-sdd:
  id: SPEC-001
  tier: L
  phase: 리뷰완료
  depends_on: []
  contracts:
    - contracts/schema/V1__init.sql
    - contracts/schema/payment-succeeded.v1.json
    - contracts/mocks/payment-succeeded.v1.json
  owns:
    - backend/src/test/java/com/joypeb/backend/schema/**
  shared_files_blocked:
    - backend/build.gradle
    - backend/src/main/resources/db/migration/**
    - backend/src/main/resources/application.yaml
    - backend/src/test/resources/application.properties
---

# SPEC-001 · 주문·결제 V1 저장 계약과 Kafka 결제 성공 이벤트

이 명세의 MUST, MUST NOT, SHOULD, SHOULD NOT, MAY는 RFC 2119에 따라 해석한다.

## 목표

PostgreSQL은 주문당 성공 결제를 한 건으로 제한한다.
PostgreSQL은 결제당 성공 이벤트와 이벤트당 전달 작업을 각각 한 건으로 제한한다.
Worker는 스키마 통합 테스트에서 [저장 규칙](../../domain/rules.md)과 이벤트 예시를 검증한다.

## 범위 외 (Non-Goals)

후속 구현은 HTTP API, Redis 캐시, 락 성능 비교, Kafka 송수신, 웹훅 전송을 담당한다.
후속 워커 명세는 [ADR](adr.md)의 폴링, 선점, 임대 회수, 완료 쿼리를 검증한다.
이 명세는 실제 결제 승인 연동, 무료 주문, 분할 결제, 환불, 다중 수신처를 제외한다.

## 요구사항

- 계약 동결 시 Lead는 반드시 [SQL](../../contracts/schema/V1__init.sql)을 Flyway V1에 그대로 반영해야 한다 (MUST).
- 데이터베이스는 반드시 각 테이블 안에서 멱등 키의 유일성을 보장해야 한다 (MUST).
- 데이터베이스는 반드시 음수 재고를 거부해야 한다 (MUST).
- 데이터베이스는 반드시 양수인 주문 수량만 허용해야 한다 (MUST).
- 데이터베이스는 반드시 결제의 주문 ID·금액·통화 조합을 주문의 복합 키로 참조해야 한다 (MUST).
- 데이터베이스는 반드시 주문당 성공 결제를 최대 한 건만 허용해야 한다 (MUST).
- 데이터베이스는 반드시 결제당 성공 이벤트를 최대 한 건만 허용해야 한다 (MUST).
- 데이터베이스는 반드시 이벤트당 전달 작업을 최대 한 건만 허용해야 한다 (MUST).
- 데이터베이스는 반드시 활성 전달 작업에 다음 시도 시각을 요구해야 한다 (MUST).
- 데이터베이스는 반드시 종료한 전달 작업의 다음 시도 시각을 NULL로 제한해야 한다 (MUST).
- 데이터베이스는 반드시 종료한 전달 작업의 선점 토큰을 NULL로 제한해야 한다 (MUST).
- Worker는 반드시 [이벤트 계약](../../contracts/schema/payment-succeeded.v1.json)의 format 검사를 활성화해야 한다 (MUST).

## 수용 기준

각 실패 사례에서 Worker는 대상 조건 외의 모든 제약을 만족하는 입력을 사용한다.
활성 상태는 PENDING과 RETRYING이다. 종료 상태는 DELIVERED와 DEAD다.
Worker는 상태별로 각 기준을 독립적으로 검증한다.

- **SPEC-001-AC1** 빈 PostgreSQL에 V1을 적용하면 Flyway는 반드시 업무 테이블 다섯 개를 생성해야 한다 (MUST).
- **SPEC-001-AC2** 재고가 음수이면 데이터베이스는 반드시 SQLSTATE 23514로 저장을 거부해야 한다 (MUST).
- **SPEC-001-AC3** 주문 멱등 키가 중복되면 데이터베이스는 반드시 SQLSTATE 23505로 삽입을 거부해야 한다 (MUST).
- **SPEC-001-AC4** 주문이 없으면 데이터베이스는 반드시 SQLSTATE 23503로 결제 저장을 거부해야 한다 (MUST).
- **SPEC-001-AC5** 주문에 실패 결제만 있으면 데이터베이스는 반드시 첫 성공 결제를 허용해야 한다 (MUST).
- **SPEC-001-AC6** 서로 다른 키로 같은 주문에 성공 결제를 동시에 삽입하면 데이터베이스는 반드시 한 건만 커밋해야 한다 (MUST).
- **SPEC-001-AC7** 결제 성공 트랜잭션을 롤백하면 데이터베이스는 반드시 주문·결제·이벤트의 변경 전 상태를 복원해야 한다 (MUST).
- **SPEC-001-AC8** 같은 결제에 새 ID로 성공 이벤트를 추가하면 데이터베이스는 반드시 SQLSTATE 23505로 삽입을 거부해야 한다 (MUST).
- **SPEC-001-AC9** 같은 이벤트에 전달 작업을 추가하면 데이터베이스는 반드시 SQLSTATE 23505로 중복 삽입을 거부해야 한다 (MUST).
- **SPEC-001-AC10** 새 전달 작업의 next_attempt_at을 생략하면 데이터베이스는 반드시 트랜잭션 시작 시각을 저장해야 한다 (MUST).
- **SPEC-001-AC11** 종료 상태에 next_attempt_at 값이 있으면 데이터베이스는 반드시 SQLSTATE 23514로 저장을 거부해야 한다 (MUST).
- **SPEC-001-AC12** 검증기는 반드시 [예시](../../contracts/mocks/payment-succeeded.v1.json)를 유효한 결제 성공 이벤트로 판정해야 한다 (MUST).
- **SPEC-001-AC13** 종료 상태에 claim_token 값이 있으면 데이터베이스는 반드시 SQLSTATE 23514로 저장을 거부해야 한다 (MUST).
- **SPEC-001-AC14** 주문 수량이 0이면 데이터베이스는 반드시 SQLSTATE 23514로 저장을 거부해야 한다 (MUST).
- **SPEC-001-AC15** 결제 멱등 키가 중복되면 데이터베이스는 반드시 SQLSTATE 23505로 삽입을 거부해야 한다 (MUST).
- **SPEC-001-AC16** 주문 금액과 결제 금액이 다르면 데이터베이스는 반드시 SQLSTATE 23503로 결제 저장을 거부해야 한다 (MUST).
- **SPEC-001-AC17** 주문 통화와 결제 통화가 다르면 데이터베이스는 반드시 SQLSTATE 23503로 결제 저장을 거부해야 한다 (MUST).
- **SPEC-001-AC18** 활성 상태에 next_attempt_at이 NULL이면 데이터베이스는 반드시 SQLSTATE 23514로 저장을 거부해야 한다 (MUST).
- **SPEC-001-AC19** 예시의 eventId를 문자열 invalid로 바꾸면 검증기는 반드시 해당 이벤트를 거부해야 한다 (MUST).
