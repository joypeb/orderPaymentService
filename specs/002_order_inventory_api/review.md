---
type: SDD Review
spec: SPEC-002
worker_model: "codex/gpt-6.3-astra"
reviewer_model: "google/gemini-4-neon-high"
verdict: PASS
---

## 1. 구현 전 스펙·계약 리뷰 (L · main)

계약 동결 전 판정 — PASS

### 1차 최종 확인

모든 지적 사항을 해소했다. [명세](spec.md) 71행의 SPEC-002-AC10은 교체안과 일치하며 본문은 18어절이다.

- [x] 요구사항과 수용 기준 34개 모두 20어절 이내이며 [계획](plan.md)의 AC1~22 범위와 일치한다.
- [x] 멱등 키 비교, 동시 주문과 취소, 재고 복원 실패 시 롤백 조건이 RULE-003~007과 일치한다.
- [x] 선행 계약과 Mock을 대조했다. OpenAPI 세 파일의 Redocly lint와 주문 오류 매핑 9개 검증을 통과했다.
- [x] 구현·테스트 소유 경로는 SPEC-003의 소유 경로 및 공유 차단 경로와 겹치지 않는다.

### 문장 수정 전 검토 이력

판정 — CHANGES_REQUESTED

동작과 계약에 관한 지적은 모두 해소됐다. 남은 수정은 [명세](spec.md) 71행 AC10의 문장 길이 한 건이다.

- [ ] AC10는 AC 표기와 `(MUST)`를 제외해도 22어절이다. [문장 표준](../../.sdd/guides/writing-style.md) 21행에 따라 20어절 이내로 줄인다.
- [x] 경합·재전송·롤백 조건이 도메인 규칙과 일치한다.
- [x] 선행 계약과 Mock이 연결되고 OpenAPI 세 파일이 Redocly lint를 통과했다.
- [x] 구현·테스트 소유 경로와 차단 경로가 겹치지 않는다.

AC10 교체안은 다음과 같다. AC 번호와 계획은 유지한다.

> 서로 다른 미사용 키로 주문 두 건을 동시에 보내면 서버는 반드시 201과 409 `INSUFFICIENT_STOCK`을 한 건씩 반환해야 한다 (MUST).

#### 해소 확인

- [명세](spec.md) 60행에서 판매 가능 수량과 요청 수량을 각각 1개로 고정했다. AC10~13은 서로 다른 미사용 키와 동일한 미사용 키의 응답을 구분한다. 두 경우 모두 잔량은 0이고 재고 버전은 한 번 증가한다.
- 51~52행은 충돌 후 재조회와 입력 비교를 분리했다. AC19는 복원 실패 시 롤백을, AC21~22는 동시 취소 응답과 한 번의 재고 복원을 명시한다.
- [계획](plan.md) 13·19행 모두 AC1~22와 일치한다. 주문·루트 계약의 경로와 주문 Mock의 오류 매핑 9개를 확인했다.

### 이전 재검토 이력

아래 판정과 줄 번호는 최종 수정 전 문서 기준이다.

판정 — CHANGES_REQUESTED

기존 동결 차단 사항인 재전송 우선순위와 취소 원자성은 해소됐다. AC11의 입력 조건에 따라 기대 응답이 달라져 수정이 필요하다.

- [ ] 수용 기준의 전제와 결과가 명확하고 [문장 표준](../../.sdd/guides/writing-style.md)을 충족한다.
- [x] 기존 키 우선 비교, 한 번의 재고 예약·복원, 복원 실패 시 롤백이 RULE-003~007과 일치한다.
- [x] 선행 SQL, 주문·루트 계약과 정상·오류 Mock이 연결된다.
- [x] 구현·테스트 소유 경로가 SPEC-003 및 차단 경로와 겹치지 않는다.

#### 남은 수정 사항

| 심각도 | 위치 | 문제와 근거 | 수정 기준 |
| --- | --- | --- | --- |
| 동결 차단 | [명세](spec.md) 67~69행, [주문 Mock](../../contracts/mocks/orders.v1.json) 2~7행 | AC11은 재고가 1개일 때 같은 입력 두 건에 201과 200을 요구한다. 제공된 요청의 수량은 2개다. 신규 키로 이 요청을 두 번 보내면 AC9에 따라 두 건 모두 재고 부족이다. 이미 사용한 키와 같은 입력이면 두 건 모두 200이다. | AC11의 전제를 미사용 키 하나, 판매 가능 수량 1개, 각 요청 수량 1개로 고정한다. 같은 주문 ID의 201·200과 잔량 0·버전 1회 증가를 각각 검증한다. AC10에도 서로 다른 미사용 키 두 개를 지정한다. |
| 수정 필요 | `spec.md:51,68-69,77` | 표시와 RFC 키워드를 제외해도 네 문장이 각각 24·28·29·25어절이다. AC10·11·19는 응답과 저장 결과를 한 문장에 묶었다. | 공통 전제를 분리하고 각 문장을 한 요구사항, 20어절 이내로 쓴다. 51행은 롤백 후 재조회와 기존 입력 비교 규칙을 구분한다. AC 번호가 바뀌면 계획의 두 범위도 갱신한다. |

#### 해소 확인

- [명세](spec.md) 45~54행과 AC4~6·AC15~19가 마지막 재고 예약 후 재전송, 취소·결제 후 현재 상태 반환, 동시 취소 200·409 및 복원 실패 시 원상 유지를 명시한다. [계획](plan.md) 11~12행에 같은 정책이 반영됐다.
- [주문 계약](../../contracts/api/orders.openapi.yaml) 190~199행과 218~228행에서 키 비공백, 수량 상한과 금액 단위를 확인했다. AC13·14·18은 없는 주문, 잘못된 UUID, 만료 주문 취소를 다룬다.
- Redocly lint가 주문·결제·루트 계약을 통과했다. 주문 Mock 9건의 필드와 오류의 연산·상태·코드 조합 9개가 일치했다. [계획](plan.md) 10·13·19행의 경로와 AC1~19 범위도 일치했다.

### 최초 검토 이력

판정 — CHANGES_REQUESTED. 아래 줄 번호와 검증 결과는 수정 전 문서 기준이다.

마지막 재고를 예약한 요청의 재전송 결과와 취소 도중 복원에 실패한 주문의 상태를 먼저 확정해야 한다.

- [ ] 요구사항과 수용 기준이 RFC 2119·ASD-STE100에 맞고 결과가 명확하다.
- [ ] 모든 경합·실패 경로에서 RULE-003~007을 보장한다.
- [ ] 선행 계약과 각 연산의 정상·오류 Mock이 빠짐없이 연결된다.
- [x] 계획에 필요한 구현·테스트 경로가 `owns`에 있고 다른 Worker 및 차단 경로와 겹치지 않는다.

#### 발견 사항 (Findings)

| 심각도 | 위치 | 문제와 근거 | 수정 기준 |
| --- | --- | --- | --- |
| 동결 차단 | `spec.md:49-51,59-64`, `plan.md:11`, SPEC-001 ADR 19~26행 | 재고 1개를 모두 예약한 뒤 같은 키와 입력을 다시 보내면 AC3은 200, AC7은 409를 요구한다. 재고를 먼저 검사하면 키 충돌 처리에 도달하지 못한다. 기존 키로 없는 상품을 보내면 AC4와 AC6도 겹친다. | 유효한 요청은 기존 키의 입력 비교를 신규 주문의 재고 판정보다 우선한다. 마지막 1개에 같은 키로 동시 요청하면 201과 200이 같은 주문 ID를 반환해야 한다. 예약과 버전 증가는 한 번만 허용한다. 기존 키로 상품을 바꾸면 409 `IDEMPOTENCY_KEY_CONFLICT`를 반환한다. 취소·결제 후 재전송할 때 반환할 상태와 시각도 명시한다. |
| 동결 차단 | `spec.md:47,52,67-68`, RULE-007, SPEC-001 ADR 27~33행 | 조건부 갱신은 복원할 요청만 결정한다. 취소와 복원을 따로 커밋하면 복원 실패 후 주문만 `CANCELLED`로 남고 재취소도 거절된다. | 주문 전이와 예약 수량 복원을 같은 트랜잭션에 둔다. 복원 실패 시 주문은 `PENDING`이고 재고·버전은 취소 전과 같아야 한다. 동시 취소 두 건은 200과 409로 끝나고 예약 수량 복원과 버전 증가는 한 번씩만 일어나야 한다. |
| 수정 필요 | `orders.openapi.yaml:68-94,119-136,161-187`, `orders.v1.json:28-45`, `spec.md:61-68` | Mock에 400 `INVALID_REQUEST`와 생성 404 `INVENTORY_NOT_FOUND`가 없다. AC10은 조회에만 적용되므로 없는 주문의 취소 결과도 검증하지 않는다. | 두 오류 픽스처와 연산별 상태 코드의 대응을 명시한다. 잘못된 UUID의 조회·취소 400, 없는 주문의 취소 404, `EXPIRED` 취소 409를 검증 대상에 포함한다. |
| 수정 필요 | `orders.openapi.yaml:190-198,213-227`, `V1__init.sql:11-15`, `spec.md:61` | 헤더 스키마는 공백만 있는 문자열도 허용한다. 수량 2147483648은 요청 스키마를 통과하지만 저장할 수 없다. `totalAmount`의 최소 화폐 단위도 HTTP 계약에서 알 수 없다. | 키에 비공백 문자를 요구한다. 수량의 상한을 2147483647로 정하고 초과 시 400을 명시한다. `totalAmount`가 최소 화폐 단위의 주문 총액임을 명시한다. |
| 수정 필요 | `plan.md:10,12,18`, `orders.openapi.yaml:95-102`, `spec.md:47,57,64,67` | 계획은 목록 경로에 GET을 배정했다. AC1·AC11은 응답과 재고 변경을 한 문장에 묶었다. AC8은 나머지 요청이 500이어도 통과할 수 있다. | 조회 경로를 `GET /api/v1/orders/{orderId}`로 맞춘다. 응답과 저장 결과를 분리한다. AC8은 서로 다른 키로 각 1개를 요청하고 201 한 건, 409 `INSUFFICIENT_STOCK` 한 건, 잔량 0을 검증한다. 변경한 AC 범위를 계획에 반영한다. |

#### 확인 근거

- [주문 계약](../../contracts/api/orders.openapi.yaml)과 [루트 계약](../../contracts/api/root.openapi.yaml)은 Redocly lint를 통과했다. 루트의 주문 경로 세 개는 해당 도메인의 경로를 참조한다.
- [주문 Mock](../../contracts/mocks/orders.v1.json)에 있는 요청·응답 7건의 필수 필드, 타입, 형식과 값 제약을 대조했다. 위 누락은 [계약 가이드](../../.sdd/guides/contracts.md)의 연산별 오류 응답 기준에 따른다.
- `SPEC-001#contract`의 [SQL](../../contracts/schema/V1__init.sql)이 연결되어 있다. [계획](plan.md) 12행은 재고 경합 테스트도 `order/**`에 둔다. 별도 재고 테스트 경로는 필요하지 않다.

## 2. 구현 후 코드·메모 감사 (M/L · Worker 워크트리)

감사 시각 — `2026-12-24T17:51:57+09:00`
감사 대상 — 커밋 `023f99ea8b5eb075684a1f6d0ae47098a67870d6` (`spec/002-order-inventory-api`, 구현 모델 `codex/gpt-6.3-astra`, 감사 모델 `google/gemini-4-neon-high`)
판정 — PASS
브리핑 리포트 — [SPEC-002 브리핑 리포트](../../reports/SPEC-002_order_inventory_api.md)

### 체크 결과

1. **소유권·차단 경로 준수 — PASS**: `git diff --name-status main...HEAD` 기준 변경 파일 10건이 모두 `x-sdd.owns`(`inventory/**` 2건, `order/**` 6건, `order/**` 테스트 1건)와 Worker 허용 메타 파일([plan.md](plan.md)) 범위 안에 있다. `shared_files_blocked` 5개 경로는 수정·우회되지 않았고 `plan.md`의 `[L]` 통합 항목도 미체크로 유지됐다. `./scripts/sdd-gate.sh SPEC-002` 재실행에서 소유권 검사 통과를 직접 확인했다.
2. **계약·도메인 불변식 일치 — PASS**: [주문 계약](../../contracts/api/orders.openapi.yaml), [루트 계약](../../contracts/api/root.openapi.yaml), [주문 Mock](../../contracts/mocks/orders.v1.json), [V1 스키마](../../contracts/schema/V1__init.sql)의 경로·상태 코드·오류 코드·필드 제약과 구현이 일치한다.
   - 요청 검증([CreateOrderRequest.java](../../backend/src/main/java/com/joypeb/backend/order/CreateOrderRequest.java), [OrderController.java](../../backend/src/main/java/com/joypeb/backend/order/OrderController.java)): `Idempotency-Key` 비공백·1~128자, 통화 생략 시 `GBP` 기본값과 명시적 `null` 구분, 숫자 문자열·소수·초과 필드 차단, 64 코드포인트·NUL 문자 검사, 엄격한 8-4-4-4-12 UUID 정규식을 적용했다.
   - 도메인 규칙([domain/rules.md](../../domain/rules.md) `RULE-003`~`RULE-007`): [OrderService.java](../../backend/src/main/java/com/joypeb/backend/order/OrderService.java)가 재고 잠금 전후에 멱등 키를 우선 조회·비교하고(`RULE-003`·`RULE-004`), 단일 트랜잭션에서 `PESSIMISTIC_WRITE` 잠금 후 재고 차감과 주문 삽입을 묶으며(`RULE-005`), [Inventory.java](../../backend/src/main/java/com/joypeb/backend/inventory/Inventory.java)가 음수 재고를 차단하고(`RULE-006`), 취소 시 단일 트랜잭션의 `PENDING` 조건부 갱신과 예약 수량 복원·롤백으로 1회 복원을 보장한다(`RULE-007`).
3. **수용 기준 22개·테스트 실효성 — PASS**: [OrderApiTest.java](../../backend/src/test/java/com/joypeb/backend/order/OrderApiTest.java)가 Testcontainers PostgreSQL 18에서 `SPEC-002-AC1`~`SPEC-002-AC22` 전 항목을 18건의 테스트 케이스(0 실패·0 오류·0 생략)로 검증한다.
   - 응답 상태·JSON 필드 집합·오류 `{code, message}`와 DB `inventory.available_quantity`·`version`·`updated_at`·`orders.currency`를 함께 단언해 빈 어설션이나 항상 통과하는 검증이 없다.
   - `CyclicBarrier`와 가상 스레드로 마지막 재고 1개 경합(AC10~11), 동일 키 동시 요청(AC12~13), 동시 취소(AC21~22), 서로 다른 상품에 대한 동일 멱등 키 동시 삽입 롤백, `Math.addExact` 오버플로 복원 실패 롤백(AC19)까지 실DB로 확인했다.
4. **경계값·오류 처리·보안·복잡성 — PASS**: Java `UUID.fromString("1-1-1-1-1")` 허용 함정, 다중 바이트 유니코드 64자 경계(`"📦".repeat(64)`), `Integer.MAX_VALUE`·`Long.MAX_VALUE` 상한, `available_quantity` 복원 오버플로(`Math.addExact`)를 간결하게 방어했다. 불필요한 추상화 없이 8개 운영 클래스와 1개 통합 테스트로 마무리했다.
5. **구현 사실 메모와 `git diff` 대조 — PASS**: [plan.md](plan.md) 하단 5줄 메모의 잠금 전후 멱등 키 조회·삽입 충돌 롤백 후 별도 트랜잭션 재조회(`OrderService.java:28-54`), `PENDING` 조건부 취소 및 동일 트랜잭션 재고 복원·버전/갱신 시각 갱신(`OrderRepository.java:24-28`, `OrderService.java:76-85`, `Inventory.java:17-31`), PostgreSQL 통합 테스트 범위(`OrderApiTest.java`), Lead의 병합 전 게이트·통합 테스트 잔여 항목이 실제 `git diff`와 정확히 일치하며 누락·왜곡이 없다.

### 재실행 검증 근거

- `./scripts/sdd-gate.sh SPEC-002`: 소유권(worker, 10개 파일), AC 마커, `backend` `./gradlew test`·`check`·`compileJava`, Redocly lint(`orders`, `payments`, `root`) 모두 PASS (`frontend/package.json` 부재로 pnpm 항목만 SKIP).
- `OrderApiTest` JUnit XML 결과: 18개 테스트 통과(failures 0, errors 0, skipped 0).

### 비차단 참고 사항

- **파일**: [OrderService.java](../../backend/src/main/java/com/joypeb/backend/order/OrderService.java#L76-L85), [Inventory.java](../../backend/src/main/java/com/joypeb/backend/inventory/Inventory.java#L29-L31) / **내용**: 재고 복원 중 정수 오버플로(`ArithmeticException`) 등 비도메인 런타임 오류가 발생하면 DB 롤백은 정상 동작하지만 `GlobalExceptionHandler`(공유 차단 경로)에 범용 500 JSON 매퍼가 없어 Spring 기본 500 오류로 응답한다. 계약 범위 밖 예외이며 차단 사유는 아니다.
- **파일**: [plan.md](plan.md#L15) / **내용**: `[L]` 통합 항목은 Lead가 머지 전 `--pre-merge` 게이트와 `main` 통합 테스트에서 확인한다.
