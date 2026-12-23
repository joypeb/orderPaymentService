---
type: Change Request
spec: SPEC-001
status: approved
blocking: false
---

# 백엔드 전용 저장소에서 프론트엔드 게이트 적용 범위 확인

## 대상 파일

- [공통 게이트](../../scripts/sdd-gate.sh)

## 변경 이유

Worker는 SPEC-001의 수용 기준 19개와 Gradle 검증을 통과했다.
저장소에는 frontend/package.json과 루트 package.json이 모두 없다.
게이트는 실행 대상이 없는 pnpm test, lint, typecheck를 모두 실패로 처리한다.
Worker의 소유 범위에는 공통 게이트가 없다.

## 제안 diff 요약

- Lead는 프론트엔드가 없는 백엔드 전용 프로젝트에서 pnpm 검사를 생략하고 사유를 출력한다.
- 프론트엔드 프로젝트가 있으면 게이트는 기존 세 검사를 유지한다.
- 필수 도구 누락이나 실제 검사 실패는 계속 실패로 처리한다.

## 영향받는 SPEC 목록

- SPEC-001 — Worker 게이트와 병합 전 게이트에 같은 조건이 적용된다.

## Lead 결정 기록

- 결정과 근거 — 승인. `frontend/package.json`과 루트 `package.json`이 모두 없는 백엔드 전용 저장소에서는 `pnpm test`, `lint`, `typecheck`를 `SKIP`으로 처리하고 사유를 출력하도록 `scripts/sdd-gate.sh`를 수정했다. 프론트엔드 `package.json`이 존재하면 기존 세 검사를 그대로 유지한다.
- 재개 조건 — `main`에 반영된 공통 게이트를 `spec/001-payment-schema`에 반영한 뒤 `./scripts/sdd-gate.sh SPEC-001`을 다시 실행해 통과를 확인한다.
