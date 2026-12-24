---
type: SDD Review
spec: SPEC-003
worker_model: "codex/gpt-6.3-astra"
reviewer_model: "google/gemini-4-neon-high"
verdict: PASS
---

## 1. 구현 전 스펙·계약 리뷰 (L · main)

1차 작성 모델 — `antigravity/gemini-4-neon` / 1차 리뷰 모델 — `openai/gpt-6`

계약 동결 전 판정 — PASS

### 1차 최종 확인

모든 지적 사항을 해소했다. [명세](spec.md) 81행의 SPEC-003-AC17은 교체안과 일치하며 본문은 18어절이다.

- [x] 요구사항과 수용 기준 33개 모두 20어절 이내이며 [계획](plan.md)의 AC1~20 범위와 일치한다.
- [x] 재전송, 실패 후 재시도, 동시 결제와 성공 이벤트의 원자적 커밋 조건이 RULE-001~004 및 RULE-008~010과 일치한다.
- [x] 선행 계약과 Mock을 대조했다. OpenAPI 세 파일의 Redocly lint와 결제 오류 매핑 6개 검증을 통과했다.
- [x] 구현·테스트 소유 경로는 SPEC-002의 소유 경로 및 공유 차단 경로와 겹치지 않는다.

### 문장 수정 전 검토 이력

판정 — CHANGES_REQUESTED

동작과 계약에 관한 지적은 모두 해소됐다. 남은 수정은 [명세](spec.md) 81행 AC17의 문장 길이 한 건이다.

- [ ] AC17는 AC 표기와 `(MUST)`를 제외해도 22어절이다. [문장 표준](../../.sdd/guides/writing-style.md) 21행에 따라 20어절 이내로 줄인다.
- [x] 경합·재전송·롤백 조건이 도메인 규칙과 일치한다.
- [x] 선행 계약과 Mock이 연결되고 OpenAPI 세 파일이 Redocly lint를 통과했다.
- [x] 구현·테스트 소유 경로와 차단 경로가 겹치지 않는다.

AC17 교체안은 다음과 같다. AC 번호와 계획은 유지한다.

> 서로 다른 미사용 키로 결제 두 건을 동시에 보내면 서버는 반드시 201과 409 `ORDER_NOT_PAYABLE`을 한 건씩 반환해야 한다 (MUST).

#### 해소 확인

- [명세](spec.md) 63행과 AC12~13·AC17~18은 같은 `PENDING` 주문과 승인 성공을 전제로 한다. 미사용 키가 같으면 201·200, 다르면 201·409를 반환한다. 두 경우 모두 성공 결제와 이벤트가 한 건씩 남는다.
- AC4~5는 이벤트 삽입 실패 시 주문 상태 유지와 행 저장 금지를 분리했다. AC7~9·AC16은 실패 후 동일 키 재전송과 새 키 재시도를 구분한다. 새 키로 재결제할 수 있는 주문은 `PENDING`으로 한정했다.
- [계획](plan.md) 12·18행 모두 AC1~20과 일치한다. 결제·루트 계약의 경로와 결제 Mock의 오류 매핑 6개를 확인했다.

### 이전 재검토 이력

아래 판정과 줄 번호는 최종 수정 전 문서 기준이다.

판정 — CHANGES_REQUESTED

기존 키 비교와 이벤트 검증 기준은 보완됐다. AC10의 성공 이벤트 조건과 AC7의 재시도 가능 상태가 다른 수용 기준과 충돌한다.

- [ ] 수용 기준의 전제와 결과가 명확하고 [문장 표준](../../.sdd/guides/writing-style.md)을 충족한다.
- [ ] 동일 키 재전송과 실패 후 재시도 조건이 모든 주문 상태에서 일관된다.
- [x] 선행 SQL·이벤트 스키마, 결제·루트 계약과 정상·오류 Mock이 연결된다.
- [x] 구현·테스트 소유 경로가 SPEC-002 및 차단 경로와 겹치지 않는다.

#### 남은 수정 사항

| 심각도 | 위치 | 문제와 근거 | 수정 기준 |
| --- | --- | --- | --- |
| 동결 차단 | [명세](spec.md) 49·65~66·70행 | AC10은 같은 키의 동시 요청이면 항상 성공 이벤트 한 건을 요구한다. AC5처럼 승인을 실패로 지정하면 AC6은 이벤트 생성을 금지한다. 기존 키 재전송 두 건에는 49행에 따라 200만 반환해야 한다. | AC10의 전제를 미사용 키 하나, 같은 `PENDING` 주문, 승인 성공으로 한정한다. 이때 같은 결제 ID로 201·200을 반환하고 성공 이벤트 한 건을 남긴다. 승인 실패 시 같은 키 재전송은 재승인 없이 기존 `FAILED`를 200으로 반환하고 성공 이벤트는 0건임을 명시한다. |
| 동결 차단 | `spec.md:67,73`, [SPEC-001 ADR](../001_payment_schema/adr.md) 31~34행 | 승인 실패 후 주문을 취소해도 해당 주문에는 실패 결제만 남는다. 새 키로 재시도하면 AC7은 성공을 허용하고 AC13은 409를 요구한다. | AC7을 실패 결제만 있는 `PENDING` 주문으로 한정한다. 취소·만료한 주문에는 실패 이력과 무관하게 AC13의 409 `ORDER_NOT_PAYABLE`을 적용한다. |
| 수정 필요 | `spec.md:48,52,64,68,70,74` | 48·52·68·70·74행은 표시와 RFC 키워드를 빼도 각각 22·24·23·25·32어절이다. AC4는 상태 유지와 행 저장 금지를 MUST 하나로 묶었다. | 전제·응답·저장 결과를 분리하고 문장당 20어절 이내로 쓴다. AC4는 주문 상태 유지에 MUST를 쓰고 해당 시도의 결제·이벤트 저장 금지에 MUST NOT을 쓴다. AC 번호가 바뀌면 계획의 두 범위도 갱신한다. |

#### 해소 확인

- [명세](spec.md) 47~54행과 AC8·9·12~14는 키 비교 우선순위, 기존 결제 반환, 다른 키 간 경합의 201·409 및 롤백을 정한다. [계획](plan.md) 14행은 취소와 결제 중 어느 쪽이 먼저 확정되는지에 따른 통합 검증을 포함한다.
- 55행과 AC2~4는 이벤트 삽입 실패 시 전체 롤백과 식별자·금액·통화 대조를 명시한다. DB 대조 대상은 다섯 필드다. [이벤트 스키마](../../contracts/schema/payment-succeeded.v1.json)는 나머지 `eventType`의 상수값과 `occurredAt`의 형식을 규정한다.
- [결제 계약](../../contracts/api/payments.openapi.yaml) 133~142·178~182행에 키 비공백과 금액 단위가 반영됐다. Redocly lint가 결제·주문·루트 계약을 통과했다. [결제 Mock](../../contracts/mocks/payments.v1.json) 8건의 필드와 오류의 연산·상태·코드 조합 6개가 일치했다. [계획](plan.md) 11·12·18행의 경로와 AC1~16 범위도 일치했다.

### 최초 검토 이력

판정 — CHANGES_REQUESTED. 아래 줄 번호와 검증 결과는 수정 전 문서 기준이다.

성공한 결제를 재전송할 때 적용할 응답과 결제 성공 이벤트가 실제 결제와 일치하는지 판정할 기준이 필요하다.

- [ ] 요구사항과 수용 기준이 RFC 2119·ASD-STE100에 맞고 결과가 명확하다.
- [ ] 재전송·동시 승인·실패 경로에서 RULE-001~004 및 RULE-008~010을 보장한다.
- [ ] 선행 계약과 각 연산의 정상·오류 Mock이 빠짐없이 연결된다.
- [x] 계획에 필요한 구현·테스트 경로가 `owns`에 있고 다른 Worker 및 차단 경로와 겹치지 않는다.

#### 발견 사항 (Findings)

| 심각도 | 위치 | 문제와 근거 | 수정 기준 |
| --- | --- | --- | --- |
| 동결 차단 | `spec.md:49-53,65-70`, `plan.md:11`, RULE-003·004 | 성공 직후 주문은 `PAID`다. 같은 키와 주문으로 재전송하면 AC6은 200, AC10은 409를 요구한다. 기존 키에 없는 주문 ID를 보내면 AC7과 AC9도 겹친다. 주문 검사를 먼저 끝내면 키 충돌 재조회가 실행되지 않는다. | 유효한 요청은 기존 키와 주문 ID 비교를 신규 결제의 주문 검사보다 우선한다. 같은 키·같은 주문이면 재승인 없이 기존 `SUCCEEDED` 또는 `FAILED`를 200으로 반환한다. 다른 주문이면 409 `IDEMPOTENCY_KEY_CONFLICT`를 반환한다. 승인이 성공하면 같은 키·같은 주문의 동시 요청 두 건은 같은 결제 ID로 201과 200을 반환해야 한다. 이때 성공 이벤트는 한 건만 남아야 한다. |
| 동결 차단 | `spec.md:52-54,61-62`, `plan.md:12`, SPEC-001 ADR 35~37행 | AC3은 스키마와 `eventId`만 대조한다. 다른 주문의 UUID나 실제 결제보다 1 큰 금액도 형식 검사를 통과한다. SQL은 JSON 내부 값과 결제 행의 일치를 강제하지 않는다. | `payload.paymentId`가 `outbox_events.payment_id` 및 성공 결제 ID와 같은지 검증한다. `orderId`, `amount`, `currency`도 성공 결제 행과 각각 대조한다. 주문 금액·통화와의 일치 및 이벤트 삽입 실패 시 세 변경의 일괄 롤백을 AC에 포함한다. |
| 수정 필요 | `spec.md:53,69-70`, `plan.md:14`, `V1__init.sql:25,34,46` | AC11은 승자만 확인한다. 다른 키 간 경합에서 주문당 성공 유일 제약과 멱등 키 유일 제약은 의미가 다르다. 패자가 500을 반환하거나 결제 행을 남겨도 성공 건수만으로 검출할 수 없다. | 두 승인 모두 성공하는 조건을 고정한다. 승자는 201, 패자는 409 `ORDER_NOT_PAYABLE`로 정한다. 패자 변경은 롤백하고 주문 `PAID`, 성공 결제 한 건, 이벤트 한 건을 확인한다. Lead 통합 테스트에는 취소가 먼저 확정된 경우의 결제 롤백과 결제가 먼저 확정된 경우의 재고 미복원도 포함한다. |
| 수정 필요 | `spec.md:55,63-64,71`, `plan.md:9,11-12,18`, `payments.openapi.yaml:90-98` | AC4는 201 반환 의무와 상태 변경 금지를 하나의 MUST로 묶었다. 기본 성공 Mock으로 실패를 재현할 조건도 빠졌다. AC12는 두 결과를 묶고 ‘반드시’를 생략했다. 계획은 목록 경로에 GET을 배정했다. | 테스트에서 승인 실패를 지정하고 201·`FAILED` 저장과 주문·예약 재고·이벤트 불변을 분리한다. 금지는 MUST NOT으로 쓴다. 조회 성공과 실패를 각각 MUST로 작성한다. 계획의 조회 경로를 `GET /api/v1/payments/{paymentId}`로 맞추고 AC 범위를 갱신한다. |
| 수정 필요 | `payments.openapi.yaml:63-71,113-121,133-141,177-180`, `payments.v1.json:23-40`, `spec.md:67` | 400 `INVALID_REQUEST`가 Mock에 없다. 헤더 길이만 검사하면 공백만 있는 키도 스키마를 통과한다. 응답의 `amount`에 화폐 단위 설명이 없다. | 400 오류 픽스처를 추가하고 잘못된 본문·조회 UUID·멱등 키에 연결한다. 키에 비공백 문자를 요구한다. `amount`가 주문과 같은 최소 화폐 단위임을 명시한다. |

#### 확인 근거

- [결제 계약](../../contracts/api/payments.openapi.yaml)과 [루트 계약](../../contracts/api/root.openapi.yaml)은 Redocly lint를 통과했다. 루트의 결제 경로 두 개는 해당 도메인의 경로를 참조한다.
- [결제 Mock](../../contracts/mocks/payments.v1.json)에 있는 요청·응답 7건의 필수 필드, 타입, 형식과 값 제약을 대조했다. [이벤트 스키마](../../contracts/schema/payment-succeeded.v1.json)는 개별 값의 형식을 검증한다.
- `SPEC-001#contract`와 `SPEC-002#contract`가 선언되어 있다. [계획](plan.md) 10행은 [SQL](../../contracts/schema/V1__init.sql)로 주문을 조회·갱신한다. Worker는 `payment/**`에서 수행할 수 있고 주문 API 연동 검증은 Lead가 담당한다.

## 2. 구현 후 코드·메모 감사 (M/L · Worker 워크트리)

`spec/003-payment-api`에서 `git diff main...HEAD`를 직접 읽고 독립 검증했다.

감사 대상 커밋 — `c64afc0` / 판정 — PASS
브리핑 리포트 (PASS 시 필수) — [SPEC-003 이해 리포트](../../reports/SPEC-003_payment_api.md)

- [x] `git diff main...HEAD`의 변경 파일은 7개(`payment/**` 구현 5개, `payment/**` 테스트 1개, 자기 `plan.md`)뿐이다. `common/**`, `order/**`, `build.gradle`, 마이그레이션 등 차단 경로 수정이나 우회가 없다.
- [x] 구현이 [결제 계약](../../contracts/api/payments.openapi.yaml), [이벤트 스키마](../../contracts/schema/payment-succeeded.v1.json), [불변식](../../domain/rules.md)(RULE-001~004, RULE-008~010)과 일치한다. 결제 금액·통화는 주문 행에서 복사하고, 주문 `PAID` 전이는 `PENDING` 조건부 갱신으로 제한한다.
- [x] `SPEC-003-AC1`~`SPEC-003-AC20` 모두 테스트 마커와 실질적인 HTTP·DB 어설션에 연결돼 있다. 빈 어설션이나 항상 통과하는 검증이 없다.
- [x] 경계값(누락·공백·128/129자 키, 비정규 UUID `0-0-0-0-0`, 추가 필드, 꼬리 토큰, 32비트 초과 금액)과 오류·동시성 분기를 검증하며 보안·권한 회귀나 불필요한 복잡성이 없다.
- [x] `plan.md` 하단 구현 사실 메모(4줄)가 실제 diff 및 검증 결과와 일치한다. 결함 누락이나 동작 왜곡이 없다.

### 확인 근거

- 테스트 재실행: `(cd backend && ./gradlew test --rerun-tasks)`를 캐시 없이 직접 실행해 전체 34건 통과(실패 0건)를 확인했다. 이 중 `PaymentApiTest`는 11건이다.
- 게이트 검증: `./scripts/sdd-gate.sh --pre-merge SPEC-003` 실행 결과 소유권(9개 파일: Worker 7개 + Reviewer `review.md`·리포트 2개), AC 마커, Gradle(`test`·`check`·`compileJava`), Redocly OpenAPI 린트가 모두 PASS였다.
- 우선순위·충돌 처리: `PaymentController.java:28-34`가 DB 접근 전 멱등 키·단일 문자열 필드·정규 UUID를 검증하고, `PaymentService.java:31-55`가 기존 멱등 키 조회를 주문 존재 검사보다 먼저 수행한다. `PaymentRepository.java:33-42`의 `INSERT ... SELECT ... WHERE status = 'PENDING' ON CONFLICT (idempotency_key) DO NOTHING` 덕분에 같은 키 동시 요청은 선행 트랜잭션 종료 후 재조회로 결정적 201·200 또는 201·409가 된다.
- 원자성·경합 직렬화: `PaymentService.java:58-67`이 한 `TransactionTemplate` 안에서 승인·주문 `PAID` 조건부 갱신(`markPaid`)·결제 `SUCCEEDED`·이벤트 삽입을 묶는다. `orders.status`는 비키 컬럼이라 외래 키의 `FOR KEY SHARE`와 `UPDATE`의 `FOR NO KEY UPDATE`가 데드락 없이 직렬화되며, 패자는 0건 갱신 → `ORDER_NOT_PAYABLE` 예외로 결제 행까지 롤백된다(`PaymentApiTest.java:241-253`).
- 이벤트 계약 대조: `PaymentRepository.java:56-64`가 결제 행에서 `jsonb_build_object`로 payload를 직접 생성한다. `PaymentApiTest.java:121-134`는 Draft 2020-12 `formatAssertionsEnabled(true)`와 다섯 필드(`eventId`·`paymentId`·`orderId`·`amount`·`currency`)의 DB 일치를 검증한다.

### 발견 사항 (Findings)

| 심각도 | 위치 | 문제와 근거 | 요청 사항 |
| --- | --- | --- | --- |
| Low (비차단) | `PaymentService.java:36-41,58-59` | 승인 호출(`authorizer.authorize`)이 DB 트랜잭션 안에서 실행된다. 동기 Mock 범위에서는 문제가 없으나 외부 PG 호출 시 DB 커넥션과 결제 행을 오래 점유한다. | 실제 PG 연동 명세에서 승인 호출을 트랜잭션 밖으로 분리하는 2단계 설계를 다룬다. |
| Low (비차단) | `PaymentService.java:66`, `common/GlobalExceptionHandler.java` | 이벤트 삽입 실패나 승인기 런타임 예외는 전용 처리기가 없어 스프링 기본 500 응답이 반환된다. 계약에 5xx 스키마가 없고 AC4·AC5는 DB 롤백 상태만 요구하므로 위반은 아니다. | Lead가 공통 5xx `ErrorResponse` 계약 도입 여부를 결정한다. |
| Low (비차단) | `PaymentApiTest.java:113-114` | 응답 `createdAt`·`updatedAt`은 `isNotEmpty()`만 단언해 ISO-8601 `date-time` 형식 검증을 Jackson 3 기본 직렬화에 의존한다. | 후속 작업에서 응답 JSON도 `PaymentResponse` 스키마 형식으로 검증하는 테스트를 보강할 수 있다. |
