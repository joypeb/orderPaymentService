# Resilient order and payment webhook engine

[한국어](README.ko.md)

This project implements the backend core of an order and payment system, similar in scope to the payment processing layer of Stripe or Toss Payments. Prior B2B SI work cannot be shared publicly, so this repository is a public code and documentation sample for Java and Spring backend roles in the UK (fintech, payments, and e-commerce), covering data consistency, concurrency control, fault tolerance, and automated testing.

## Core scope

### Duplicate payment prevention (idempotency key)

When a user clicks pay twice or a client retries after a network timeout, the service executes the charge once. It enforces this with a Redis cache and a database unique constraint on the idempotency key.

### Concurrent stock deduction

When multiple requests buy the same item at the same time, stock must not drop below zero. The project implements both optimistic locking and pessimistic locking and compares them under multithreaded tests.

### Reliable event publishing (transactional outbox)

To avoid dual-write failures where the database commits but message publishing fails, payment state changes and outbox event records are written in the same database transaction and published asynchronously.

### Webhook delivery and failure recovery

Outgoing payment notifications are signed with HMAC-SHA256. When a receiving server is down or returns an error, the worker retries with exponential backoff and moves the event to a dead-letter queue (DLQ) once retries are exhausted.

### Verification and design records

Unit tests use JUnit 5 and Mockito, and integration tests run against real PostgreSQL and Redis instances via Testcontainers. GitHub Actions runs the CI pipeline, and Architecture Decision Records (ADRs) document design choices and trade-offs.

## Tech stack

- Runtime and framework: Java 27 (Virtual Threads), Spring Boot 4
- Data and messaging: PostgreSQL, Flyway, Redis, Kafka (or LocalStack SQS)
- Testing and tooling: JUnit 5, Mockito, Testcontainers, Docker Compose, GitHub Actions (optional: k6 for load testing)

## Out of scope

This repository leaves out complex frontend UI, real payment gateway integrations, and full user authentication so the code stays focused on the five backend areas above.
