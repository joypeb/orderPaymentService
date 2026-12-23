---
type: Understanding Report
spec: SPEC-001
tier: L
author_model: "openai/gpt-6"
---

# SPEC-001 · 주문·결제 저장 계약 이해 리포트

## 검증 결과

Worker는 19개 수용 기준에 대응하는 테스트 22개와 기존 테스트 1개를 재실행했다. 23개 모두 통과했다.
[Neon 2차 감사](../specs/001_payment_schema/review.md)는 구현 커밋 `9972c76`을 통과로 판정했다.
AC12와 AC19는 한 메서드에서 순서대로 검사한다. 정상 예시 검증이 실패하면 UUID 오류 검증은 실행되지 않는다.
테스트는 backend 디렉터리에서 Gradle로 실행한다.

PR #1 검토 후 AC3은 서로 다른 상품에 같은 주문 키를 사용한다. AC15는 같은 주문과 다른 주문에서 결제 키 중복을 각각 확인한다.
AC6의 기존 INSERT 제한 시간은 연결의 다른 응답 대기를 제한하지 못했다.
스키마 테스트는 PostgreSQL 소켓 읽기에 15초 제한을 적용한다. 경합 테스트는 종료 시 남은 작업에 중단을 요청하고 종료를 무기한 기다리지 않는다.

## 맥락

같은 주문의 결제 요청 두 건이 서로 다른 멱등 키를 쓰면 키의 유일성만으로 중복 성공을 막을 수 없다.
이번 테스트는 동결한 [V1](../contracts/schema/V1__init.sql)을 PostgreSQL에 적용하고 [19개 기준](../specs/001_payment_schema/spec.md)을 확인한다.

## 핵심 직관

멱등 키는 같은 요청의 중복 삽입을 막는다. 부분 고유 인덱스는 같은 주문에 성공한 결제의 수를 제한한다.

## 이야기로 읽는 코드

1. 진입 — Spring Boot는 테스트용 JDBC URL로 PostgreSQL 18 컨테이너를 시작한다. Flyway가 빈 DB에 V1을 적용한다. [PaymentSchemaTest](../backend/src/test/java/com/joypeb/backend/schema/PaymentSchemaTest.java)의 createOrder는 테스트마다 별도 상품과 주문을 만든다.
2. 판단 — rejects는 PostgreSQL의 CHECK 위반(23514), 유일성 위반(23505), 외래 키 위반(23503)을 구분한다. 실패 원인을 하나씩 바꿔 잘못된 실패를 통과시키지 않는다.
3. 경합 — onlyOneConcurrentSuccessCommits는 가상 스레드 두 개에서 독립 연결을 연다. 두 트랜잭션은 장벽에서 만난 후 각각 다른 키를 사용한다. 테스트는 커밋 한 건과 23505 한 건을 확인하고 저장된 성공 행을 다시 읽는다.
4. 복구 — rollbackRestoresOrderAndPaymentAndRemovesEvent는 대기 중인 주문과 결제를 먼저 커밋한다. 두 상태를 바꾸고 성공 이벤트를 삽입한 뒤 롤백한다. 두 상태는 PENDING으로 돌아가고 이벤트는 남지 않는다.
5. 전달 — 동일한 이벤트의 두 번째 전달 작업은 실패한다. 첫 시도 시각은 트랜잭션 시작 시각이다. 활성 상태는 시각이 필요하고 종료 상태는 시각과 토큰을 모두 비워야 한다.
6. 계약 — [PaymentEventContractTest](../backend/src/test/java/com/joypeb/backend/schema/PaymentEventContractTest.java)는 [JSON Schema](../contracts/schema/payment-succeeded.v1.json)의 format 검사를 켠다. [정상 예시](../contracts/mocks/payment-succeeded.v1.json)를 검증한 후 eventId만 잘못된 문자열로 바꿔 UUID 오류를 확인한다.

## 주의할 점과 트레이드오프

- Docker가 필요하다. 경합과 롤백 테스트가 커밋한 준비 데이터는 임시 DB에만 남는다. 각 테스트는 독립 UUID를 쓴다.
- AC7은 명시적으로 묶은 SQL의 롤백을 확인한다. 향후 서비스의 트랜잭션 경계는 서비스 테스트에서 검증해야 한다.
- DB는 payload가 객체인지 확인한다. JSON 필드 검증은 별도 계약 테스트가 담당한다. Kafka 송수신과 웹훅 재시도는 실행하지 않는다.

## 이해 확인 퀴즈

1. 서로 다른 멱등 키로 같은 주문에 성공 결제를 두 번 넣으면 어떻게 되는가?
2. 실패 결제가 새 성공 결제를 막지 않는 이유는 무엇인가?
3. 결제 통화만 달라지면 어떤 오류가 발생하는가?
4. AC7에서 준비 데이터를 먼저 커밋하는 이유는 무엇인가?
5. 정상 예시만 검사하면 어떤 검증 누락을 놓칠 수 있는가?

<details>
<summary>정답과 해설</summary>

1. 한 건만 커밋된다. 다른 트랜잭션은 주문별 부분 고유 인덱스 때문에 23505로 실패한다.
2. 인덱스는 SUCCEEDED 행에만 적용된다.
3. 주문 ID·금액·통화 조합을 참조할 수 없어 23503이 발생한다.
4. 롤백 후 기존 행의 상태가 복원되고 신규 이벤트만 사라졌는지 확인하기 위해서다.
5. format 검사를 꺼도 정상 예시는 통과한다. 잘못된 UUID를 넣어 검증기의 동작을 확인한다.

</details>
