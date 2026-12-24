# Resilient order and payment webhook engine

[English](README.md)

Stripe나 토스페이먼츠 같은 결제·주문 시스템의 백엔드 핵심 구간을 직접 구현하는 프로젝트입니다. 외부에 공개할 수 없는 B2B SI 경력 대신, 영국 Java/Spring 시장(핀테크, 결제, 이커머스)에서 중시하는 데이터 정합성, 동시성 제어, 장애 내성, 테스트 역량을 코드와 문서로 보여주기 위해 만들었습니다.

## 핵심 구현 범위

### 중복 결제 차단 (Idempotency Key)

사용자가 결제 버튼을 두 번 누르거나 네트워크 타임아웃으로 요청이 재전송돼도 결제는 한 번만 실행됩니다. Redis 캐시와 데이터베이스 Unique 제약으로 중복 실행을 막습니다.

### 동시 재고 차감 제어 (Concurrency)

여러 요청이 같은 상품의 재고를 동시에 차감할 때 초과 판매(overselling)가 발생하지 않아야 합니다. 낙관적 락과 비관적 락을 각각 구현하고 멀티스레드 테스트로 동작과 성능을 비교합니다.

### 이벤트 유실 방지 (Transactional Outbox)

데이터베이스 커밋은 성공했지만 메시지 발행에 실패하는 이중 쓰기(dual-write) 문제를 막습니다. 결제 상태 변경과 이벤트 기록을 하나의 데이터베이스 트랜잭션에 묶고, 별도 프로세스가 비동기로 발행합니다.

### 웹훅 전달과 장애 복구 (HMAC, Retry, DLQ)

외부 서버에 결제 결과를 통지할 때 HMAC-SHA256 서명을 붙입니다. 수신 서버가 응답하지 않거나 오류를 반환하면 지수 백오프(exponential backoff)로 재시도하고, 재시도 한도를 넘기면 DLQ로 격리합니다.

### 테스트, CI, ADR

JUnit 5와 Mockito로 단위 테스트를 작성하고, Testcontainers로 실제 데이터베이스와 Redis를 띄워 통합 테스트를 검증합니다. GitHub Actions CI와 영문 README, ADR로 설계 의도와 트레이드오프를 남깁니다.

## 기술 스택

- 언어 및 프레임워크: Java 27 (Virtual Threads), Spring Boot 4
- 데이터 및 메시징: PostgreSQL, Flyway, Redis, Kafka (또는 LocalStack SQS)
- 테스트 및 도구: JUnit 5, Mockito, Testcontainers, Docker Compose, GitHub Actions (선택: k6 부하 테스트)

## 제외 범위

복잡한 프론트엔드 UI, 실제 PG사 연동, 회원과 인증 전체 기능은 다루지 않고 위의 다섯 가지 백엔드 영역에만 집중합니다.
