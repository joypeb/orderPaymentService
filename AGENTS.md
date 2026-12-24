# SDD v4 · 1인 조율형 병렬 개발

## 1. 프로젝트 개요 및 환경

- 프로젝트: Stripe/토스페이먼츠 스타일의 주문·결제 및 웹훅 백엔드 엔진 ([README.md](README.md), [README.ko.md](README.ko.md)).
- 핵심 범위: 중복 결제 차단(Idempotency Key), 동시 재고 차감(낙관적/비관적 락), Transactional Outbox, 웹훅 전달(HMAC-SHA256·지수 백오프·DLQ), 테스트·CI·ADR.
- 제외 범위: 복잡한 프론트엔드 UI, 실제 PG사 연동, 회원·인증 풀 기능.
- Codex와 Antigravity는 모든 대답을 한국어로 한다.
- 백엔드(`backend/`)는 Java 27, Spring Boot 4.2.1을 사용한다. `./gradlew test`, `./gradlew check`, `./gradlew compileJava`로 검증한다.
- 프론트엔드는 TypeScript, Next.js 16.5.3, Tailwind CSS를 사용한다. `pnpm test`, `pnpm lint`, `pnpm typecheck`로 검증한다.
- OpenAPI 기본 버전은 3.1.0이다. 3.2.0은 명시적으로 선택하고 Redocly 또는 Spectral로 검증한다.

## 2. 절대 불변 원칙

1. `README.md`, `INDEX.md`, `index.md`에 수동 목차나 파일 목록 표를 만들지 않는다. `rg`와 `SPEC-NNN`으로 찾는다.
2. Lead만 `SPEC-NNN`과 `RULE-NNN`을 채번하고 `.sdd/**`, `domain/`, `contracts/`, `specs/*/spec.md`, `log.md`, `shared_files_blocked`를 수정한다.
3. 선후 의존 기능은 `contracts/` 확정(`#contract`) 직후 `contracts/mocks/`로 병렬 착수한다. 선행 구현을 기다리지 않는다.
4. 1 SPEC = 1 Branch = 1 Git Worktree. 같은 작업 디렉터리에 Worker를 둘 이상 동시에 실행하지 않는다.
5. `verified.at`과 `history/` 시각을 추측하지 않는다. `date -Iseconds`, `date +%Y-%m-%d`, `date +%H%M` 출력을 사용한다.
6. 모든 마크다운 상대 링크는 링크가 있는 파일의 디렉터리에서 시작한다.

## 3. 작업 트랙 판별

| 트랙 | 선택 기준 | 절차 |
| --- | --- | --- |
| S · Lite | 계약·도메인과 무관한 버그픽스나 단순 수정 | SPEC 없이 `fix/<slug>` → 구현·테스트 → diff 리뷰 → 머지 |
| M · Standard | 병렬 의존성이 없는 일반 단일 기능 | 채번 → `spec.md` + `plan.md` → 구현·게이트 → Reviewer 2차 감사·브리핑 리포트 → 인간 리뷰·머지 |
| L · Full / Parallel | 병렬 의존성, 계약 변경, 핵심 도메인 중 하나 이상 | 채번 → 정찰·명세·계약 → 크로스 모델 1차 리뷰 → 인간 계약 동결 → 병렬 구현·게이트 → 2차 감사·브리핑 리포트·퀴즈 → 인간 승인 → `[L]` 통합·머지 |

- S는 문서·리포트·퀴즈를 생략한다. 필요할 때만 `history/`에 `[bug]` 한 줄을 남긴다.
- M은 What-if 퀴즈를 생략하거나 1~2문항을 넣는다. L은 What-if 퀴즈 3문항을 필수로 넣는다.
- L은 `spec.md`, 주요 결정 시 `adr.md`, `plan.md`, `contracts/`를 준비한다. 계약 동결에는 `human:<id>` 승인(기본 `human:joypeb`)이 필요하다.
- M/L은 각 워크트리에서 `./scripts/sdd-gate.sh <SPEC-NNN>`을 실행한다.
- Worker는 리포트를 쓰지 않고 `plan.md` 하단에 구현 사실 메모(3~5줄)를 남긴다. Reviewer가 2차 감사 `PASS` 시 실제 `git diff` 기반으로 브리핑 리포트를 작성한다.

## 4. 단일 ID와 쓰기 소유권

- 폴더는 `specs/NNN_<english-slug>/`, ID는 `SPEC-NNN`으로 고정한다. `spec-001`, `#001`은 금지한다.
- 수용 기준 테스트 마커는 `SPEC-NNN-ACn`, 도메인 규칙은 `RULE-NNN`으로 표기한다.
- 기록 파일은 `history/YYYY-MM-DD/<HHMM>_<SPEC-NNN|lead>_<slug>.md`로 만들고 `[decision]`, `[idea]`, `[domain]`, `[bug]` 중 하나를 붙인다.

| 역할 | 위치 | 쓰기 허용 범위 |
| --- | --- | --- |
| Lead | `main` | `.sdd/**`, `domain/**`, `contracts/**`, `shared_files_blocked` 지정 파일, `log.md`, `specs/NNN_*/spec.md`, `specs/NNN_*/adr.md`, 자기 이력 |
| Explorer | `main` 또는 대상 워크트리 | 읽기 전용. 파일 생성·수정·삭제 절대 금지 |
| Worker | `spec/NNN-<slug>` | `x-sdd.owns` 코드·테스트, 자기 스펙의 `plan.md`·`change-request.md`, 자기 이력 (`reports/`·`review.md`·`.sdd/**` 수정 금지) |
| Reviewer | 1차 `main`, 2차 Worker 워크트리 | 해당 `specs/NNN_*/review.md`, 2차 `PASS` 시 `reports/SPEC-NNN_<slug>.md`만 허용. 코드·테스트·계약·명세 수정 금지 |

- 병렬 소유 경로는 겹치지 않게 배정한다. 차단 경로는 항상 허용 경로보다 우선한다.
- 범위 밖 변경이 필요하면 Worker는 `change-request.md`를 열고 중단한 뒤 Lead에게 보고한다.
- Reviewer는 작성·구현 모델과 다른 프로바이더 패밀리를 사용한다. 최종 머지는 Lead만 수행한다.

## 5. 역할·작업별 필독 문서

자기 역할과 현재 작업에 해당하는 파일만 추가로 읽는다.

- Lead 세션은 [조율 규칙](.sdd/roles/lead.md)과 [모델 라우팅](.sdd/routing.md)을 읽는다.
- Explorer 세션은 [정찰 규칙](.sdd/roles/explorer.md)을 읽는다.
- Worker 세션은 [구현 규칙](.sdd/roles/worker.md)을 읽는다.
- Reviewer 세션은 [감사 규칙](.sdd/roles/reviewer.md)을 읽는다.
- `spec.md`, `adr.md`, `plan.md`, `change-request.md` 작성 시 [문장 표준](.sdd/guides/writing-style.md)을 읽는다.
- `contracts/` 작성·검증 시 [계약 가이드](.sdd/guides/contracts.md)을 읽는다.
- 새 문서를 만들 때는 `_templates/`에서 해당 템플릿 하나만 참조한다.

## 6. 탐색 순서와 검색 명령

1. [용어집](domain/glossary.md)과 [불변식](domain/rules.md)을 읽는다.
2. 대상 `specs/NNN_<slug>/`의 `spec.md`, `adr.md`, `plan.md`를 순서대로 확인한다.
3. 계약은 `x-sdd.contracts`가 지정한 파일만 읽는다. `history/`와 `ideas/`는 필요할 때만 검색한다.

저장소 루트에서 실행한다.

```sh
# 전체 스펙 칸반
rg -g 'spec.md' "^(status:|  id:|  tier:|  phase:|  depends_on:)" specs/
# 계약 동결과 승인 이력
rg "x-contract-status:" contracts/api/
rg -g 'spec.md' -A 3 "^verified:" specs/
# 미해결 변경 요청
rg -g 'change-request.md' "^status: open" specs/
# 스펙 추적, 관련 이력, 결정, 수용 기준 테스트
rg "SPEC-001"
rg "\[SPEC-001\]" history/
rg "\[decision\]" history/
rg "SPEC-001-AC1"
# 활성 워크트리
git worktree list
```
