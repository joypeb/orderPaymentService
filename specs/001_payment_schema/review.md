---
type: SDD Review
spec: SPEC-001
author_model: "openai/gpt-6"
reviewer_model: "google/gemini-4-neon-high"
verdict: PASS
---

## 1. 구현 전 스펙·계약 리뷰 (L · main)

계약 동결 전 판정 — PASS

### 최초 검토 (openai/gpt-5.6-luna)

판정 — CHANGES_REQUESTED

- [ ] 요구사항과 수용 기준이 RFC 2119와 ASD-STE100에 맞고 모호하지 않다.
- [x] 요구사항이 `domain/rules.md`의 불변식과 충돌하지 않는다.
- [ ] `depends_on`의 선행 계약과 필요한 계약 파일·Mock이 빠짐없이 연결된다.
- [ ] `x-sdd.owns`와 `x-sdd.shared_files_blocked`에 누락이나 충돌이 없다.

### 발견 사항 (Findings)

| 심각도 | 위치 | 문제와 근거 | 요청 사항 |
| --- | --- | --- | --- |
| 동결 차단 | `spec.md:59-60,62`, `spec.md:10-18` | AC10·AC11·AC13은 폴링·상태 제외·선점 토큰 조건을 요구하지만, `x-sdd.contracts`에는 SQL 스키마와 이벤트 예시만 있고 쿼리 계약이 없다. `x-sdd.owns`도 테스트만 허용하고 구현 경로를 지정하지 않아 요구사항의 실제 담당자가 없다. | 선택 조건, 정렬, 선점·완료 UPDATE의 조건과 기대 행 수를 계약으로 명시하고 구현·테스트 소유 경로를 배정한다. 계약을 만들 수 없으면 해당 AC를 이 스펙에서 제거하고 후속 스펙으로 이동한다. |
| 권고 (구현 착수 전) | `specs/001_payment_schema/plan.md` (없음) | AGENTS.md는 L에 `plan.md`를 요구하지만, Lead 절차는 계약 동결 후 Worker를 분기하고 Worker 규칙은 Worker 워크트리에서 `plan.md`를 갱신하도록 한다. 따라서 현재 동결의 차단 사유는 아니지만 구현 시작 전에 계획이 필요하다. | 계약 동결 후 Worker 워크트리에서 템플릿에 따라 `plan.md`를 만들고 AC, 소유 경로, 게이트 명령, Lead 통합 범위를 연결한다. |
| 권고 | `spec.md:28-29,38-46,50-62` | 한 문장에 여러 조건을 묶은 항목이 많고 `검출한다`, `식별한다`, `즉시`처럼 판정 기준이 없는 표현이 있다. 예를 들어 AC4는 주문 부재·금액 불일치·통화 불일치를 한 문장에 묶고 AC10은 시간 기준을 정의하지 않는다. ASD-STE100의 단일 요구사항·수치 기준을 충족하지 못한다. | 요구사항과 AC를 한 항목당 한 동작으로 분리한다. 오류 상태/SQL 예외, 폴링의 `next_attempt_at` 기준·정렬·허용 지연, 검증 결과를 명시한다. |

도메인 대조 결과: `V1__init.sql:11-16,25-34,46-48,55-66`의 키·외래 키·부분 유일 인덱스·상태 제약은 RULE-001, RULE-006, RULE-008, RULE-009, RULE-011과 충돌하지 않는다.

### Neon 1차 재검토 (google/gemini-4-neon-high)
판정 — PASS

- [x] 요구사항과 수용 기준이 RFC 2119와 ASD-STE100에 맞고 모호하지 않다.
  - 근거: `specs/001_payment_schema/spec.md:40-51`의 요구사항 12개와 `spec.md:59-77`의 `SPEC-001-AC1`~`AC19`가 모두 단일 요구사항, 20어절 이내, 조건 선행, 능동태, RFC 2119 고정 표현(`반드시 ~해야 한다 (MUST)`)을 준수한다. 기존 1차 리뷰에서 지적된 복합 조건(구 AC4)은 AC4(주문 부재), AC16(금액 불일치), AC17(통화 불일치)로 분리되었고, 수량·결제 멱등 키·활성 상태 `next_attempt_at` NULL·`format` 검증이 AC14·AC15·AC18·AC19로 분리되어 `23514`·`23505`·`23503` 및 `transaction_timestamp()`(`now()`) 기준이 수치·상태 코드로 명확해졌다. `spec.md:55-57`의 공통 전제에서 활성(`PENDING`, `RETRYING`)·종료(`DELIVERED`, `DEAD`) 상태와 상태별 독립 검증 기준도 명시했다.
- [x] 요구사항이 `domain/rules.md`의 불변식과 충돌하지 않는다.
  - 근거: `contracts/schema/V1__init.sql`의 제약이 도메인 불변식과 일관된다. `payments` 복합 외래 키(`V1__init.sql:19,31`)가 RULE-001·RULE-008을, `inventory.available_quantity >= 0`(`V1__init.sql:4`)이 RULE-006을, `uq_payments_order_succeeded`(`V1__init.sql:34`)가 RULE-002·RULE-009를, `orders`/`payments`의 `idempotency_key UNIQUE`(`V1__init.sql:11,25`)가 RULE-003·RULE-004의 저장 기반을, `outbox_events`의 `UNIQUE (payment_id, event_type)`(`V1__init.sql:46`)와 트랜잭션 원자성(AC7)이 RULE-010을, `webhook_deliveries.event_id UNIQUE`(`V1__init.sql:55`)가 RULE-011을 뒷받침한다. `specs/001_payment_schema/adr.md`의 상태 전이·재고 예약/복원 정책도 RULE-005·RULE-007 및 `domain/glossary.md`의 금지 동의어 규칙과 충돌하지 않는다.
- [x] `depends_on`의 선행 계약과 필요한 계약 파일·Mock이 빠짐없이 연결된다.
  - 근거: `spec.md:9-13`에서 최선행 스펙(`depends_on: []`)으로 `contracts/schema/V1__init.sql`, `contracts/schema/payment-succeeded.v1.json`, `contracts/mocks/payment-succeeded.v1.json` 3건이 모두 연결되었다. 기존 동결 차단 사유였던 폴링·선점·임대 회수·완료 쿼리는 `spec.md:35`와 `adr.md:40-41`에서 후속 워커 명세로 명확히 이관되었고, AC10·AC11·AC13·AC18이 `webhook_deliveries` 스키마 제약(`V1__init.sql:59,65-66`)으로 재정렬되어 별도 쿼리 계약 누락이 해소되었다. `contracts/mocks/payment-succeeded.v1.json`의 7개 필드는 `contracts/schema/payment-succeeded.v1.json`(Draft 2020-12, `additionalProperties: false`, UUID·RFC 3339 `date-time`·`bigint` 범위·3자리 대문자 통화·`const` 이벤트 타입) 및 `V1__init.sql` 컬럼 정의와 정확히 일치한다.
- [x] `x-sdd.owns`와 `x-sdd.shared_files_blocked`에 누락이나 충돌이 없다.
  - 근거: `spec.md:14-19`의 `owns`(`backend/src/test/java/com/joypeb/backend/schema/**`)와 `shared_files_blocked`(`backend/build.gradle`, `backend/src/main/resources/db/migration/**`, `backend/src/main/resources/application.yaml`) 간 경로 겹침이 없다. Flyway V1 반영 책임이 `spec.md:40`에서 계약 동결 시 Lead로 명시되었고, SPEC-001의 Worker 범위가 스키마 통합 테스트 및 이벤트 계약 검증 테스트로 한정되어 소유 경로 배정이 타당하다.

#### 기존 지적 해소 확인

- 동결 차단(기존 `spec.md` AC10·AC11·AC13 쿼리 계약 및 구현 `owns` 누락): 해소됨. 폴링·선점·완료 쿼리를 후속 워커 명세로 분리(`spec.md:35`, `adr.md:40-41`)하고 SPEC-001을 DB 스키마 제약과 이벤트 계약 검증 범위로 정리함.
- 권고(기존 `spec.md` ASD-STE100 문장 분리 및 판정 기준 구체화): 해소됨. AC4 분리 및 AC14~AC19 신설, SQLSTATE·시각·예외 입력 기준 명시가 완료됨.
- 권고(기존 `specs/001_payment_schema/plan.md` 부재): 비차단 유지. 동결 후 Worker 워크트리 생성 시 템플릿에 따라 작성 필요.

#### 남은 권고 사항 (비차단)

| 심각도 | 위치 | 문제와 근거 | 수정 기준 |
| --- | --- | --- | --- |
| 권고 (동결 시 Lead 선행 조치) | `spec.md:16-19`, `backend/build.gradle` | `backend/build.gradle`이 `shared_files_blocked`에 포함되어 Worker가 테스트 의존성을 추가할 수 없다. `.sdd/roles/lead.md`의 동결 절차에 따라 Lead가 미리 반영하지 않으면 Worker가 `change-request.md`로 중단된다. | 계약 동결 커밋 시 Lead가 `backend/src/main/resources/db/migration/V1__init.sql`과 함께 PostgreSQL JDBC·Flyway PostgreSQL·PostgreSQL 테스트 환경(예: Testcontainers)·JSON Schema Draft 2020-12 `format` 검증 지원 라이브러리를 `backend/build.gradle`에 반영한다. |
| 권고 (구현 착수 전) | `specs/001_payment_schema/plan.md` (미생성) | `AGENTS.md`는 L 트랙에 `plan.md`를 요구한다. 동결 자체의 차단 사유는 아니나 구현 시작 전에 필요하다. | 계약 동결 후 `spec/001-payment-schema` 워크트리에서 `plan.md`를 생성해 AC1~AC19, 소유 경로, 게이트 명령, `[L]` 통합 항목을 연결한다. |
| 권고 (경미) | `contracts/schema/V1__init.sql:1` | 첫 줄 주석이 `-- SPEC-001 draft.`로 남아 있어 동결 후 Flyway V1에 그대로 복사할 경우 상태 표기가 혼동될 수 있다. | 계약 동결 반영 시 `V1__init.sql:1`에서 `draft` 표기를 제거하거나 동결 상태로 갱신한다. |
| 권고 (경미) | `spec.md:29,41,46,64,66` | `spec.md:41`의 "각 테이블 안에서"는 실제로 `orders`·`payments`에만 멱등 키가 존재하며, `spec.md:29,46,66`의 "성공 이벤트"는 `domain/glossary.md`의 표준 용어 "결제 성공 이벤트"의 축약형이다. `spec.md:64`(AC6)는 동시 삽입 시 탈락 트랜잭션의 SQLSTATE `23505` 기대를 명시하지 않았다. | 필요 시 차기 정리에서 "주문·결제 테이블" 및 "결제 성공 이벤트"로 용어를 통일하고, Worker 테스트에서 AC6의 1건 커밋과 함께 나머지 1건의 `23505` 실패를 함께 검증한다. |
| 참고 | `contracts/schema/V1__init.sql:3,11,25,56` | PostgreSQL `btrim(x)`는 ASCII 공백(`' '`)만 제거하고 탭·개행 문자는 통과시킨다. `adr.md:21`의 공백 키 거절 정책과 미세한 차이가 있다. | 스키마 수준에서는 현재 `CHECK`를 유지하되, 후속 애플리케이션 구현(API 계층)에서 `String.isBlank()` 기준으로 모든 공백 문자를 차단하도록 검증한다. |

## 2. 구현 후 코드·리포트 감사 (M/L · Worker 워크트리)
감사 대상 커밋 — 9972c7632b2a9e86efea7e47d32a33fcc96988d7 / 판정 — PASS

### 체크 결과

1. **소유권·차단 경로 준수 — PASS**: diff 5개 파일이 모두 x-sdd.owns(backend/src/test/java/com/joypeb/backend/schema/PaymentSchemaTest.java, PaymentEventContractTest.java)와 Worker 허용 메타 파일(specs/001_payment_schema/plan.md, change-request.md, reports/SPEC-001_payment_schema.md) 범위 안이다. shared_files_blocked 4개 경로는 수정·우회되지 않았고 plan.md의 [L] 항목도 미체크로 유지됐다.
2. **계약·도메인 불변식 일치 — PASS**: V1__init.sql의 5개 테이블·제약·복합 외래 키·부분 고유 인덱스와 payment-succeeded.v1.json(Draft 2020-12, formatAssertionsEnabled(true)) 및 예시 파일에 맞춰 검증했으며 domain/rules.md의 저장 불변식(RULE-001~011) 위반이 없다.
3. **수용 기준 19개·테스트 실효성 — PASS**: SPEC-001-AC1~AC19 마커와 실질 검증이 모두 존재한다. rejects()는 SQLException 루트 원인의 정확한 SQLSTATE(23514·23505·23503)를 단언하고 실패 원인 외 제약을 충족하도록 격리했다. AC6은 가상 스레드 2개·독립 연결·CyclicBarrier로 커밋 1건과 23505 1건을 확인하며, AC7은 커밋 후 롤백 복원을, AC11·AC13·AC18은 상태별(@ValueSource) 독립 검증을 수행한다. 빈 어설션이나 항상 통과하는 검증은 없다.
4. **이해 리포트 대조 — PASS**: reports/SPEC-001_payment_schema.md의 코드 설명, L 트랙 퀴즈 5문항, 상대 링크가 diff와 일치한다. Docker 의존, AC6·AC7 준비 데이터 잔존, AC7의 SQL 경계 한계, DB payload JSON 필드 미검증 등 트레이드오프도 왜곡 없이 기재했다.
5. **경계값·에러 처리·보안·복잡성 — PASS**: 운영 코드 변경이 없어 보안·권한 회귀가 없다. AC6은 queryTimeout(10초), 대기 제한(10·20초), try-with-resources로 자원 누수와 무한 대기를 방지했고 테스트 구조도 간결하다.

### 발견 사항

- **파일**: backend/src/test/java/com/joypeb/backend/schema/PaymentEventContractTest.java / **항목**: AC12·AC19 단일 메서드 결합 및 상대 경로(../contracts) / **차단 여부**: 비차단 / **수정 기준**: backend/ 기준 Gradle 실행에서 두 단언 모두 실효 검증되므로 병합을 차단하지 않는다. 추후 리팩터링 시 AC12·AC19를 별도 @Test로 분리해 실패 원인을 독립 보고하도록 정리하면 좋다.
