# Paseo 동적 모델 라우팅과 에이전트 위임

[Lead](roles/lead.md)가 Paseo MCP로 하위 에이전트를 위임할 때 적용한다.

## 1. 런타임 모델 탐색 규칙

- Paseo UI의 `Agent Profiles`에 의존하지 않고 이 문서와 Paseo 런타임 탐색 도구로 모델을 자동 선택한다.
- 특정 모델 ID 문자열을 문서나 프롬프트에 하드코딩하지 않는다.
- 세션 최초 위임 시 1회 아래 순서로 가용 프로바이더·모델·설정을 조회하고, 같은 세션에서는 재사용한다.
  1. `list_providers`로 활성 프로바이더와 지원 모드를 확인한다.
  2. `list_models`로 선택할 프로바이더의 현재 가용 모델과 `thinkingOptionId` 목록을 조회한다.
  3. `inspect_provider`로 `modeId`, `thinkingOptionId`, `features`(예: Codex `fast_mode`) 지원 여부를 확인한다.
- 반복 조회를 줄이려면 조회 결과를 `.sdd/models.local.json`에 캐시할 수 있다(Git 미추적). 모델 오류나 환경 변경 시 다시 조회해 갱신한다.
- `list_profiles`는 사용자가 특정 프로필 이름을 명시한 경우에만 호출한다. 선택한 프로필은 `provider/model`, `settings.modeId`, `settings.thinkingOptionId`, `settings.systemPrompt`, `settings.features`(`options`)로 구체화해 `create_agent`에 전달한다.

## 2. 역할·작업별 1→2→3순위 폴백 표

우선순위대로 가용 프로바이더를 고르고, 1순위가 비활성·쿼터 소진·미지원이면 다음 순위로 폴백한다.

| 역할 / 작업 | 프로바이더 폴백 (1→2→3순위) | 추론 강도 | 권한 모드 | 역할 문서 |
| --- | --- | --- | --- | --- |
| Explorer | `gemini`(빠른/장컨텍스트) → `claude` | `low~medium` | 읽기 전용 | [explorer.md](roles/explorer.md) |
| Worker · Backend/Logic | `codex` → `claude` → `gemini` | `high` | `full-access` | [worker.md](roles/worker.md) |
| Worker · Frontend/UI | `claude` → `gemini` → `codex` | `medium~high` | `full-access` | [worker.md](roles/worker.md) |
| Worker · Fast (`S` 트랙) | `codex`(`fast_mode`) → `claude`/`gemini`(경량) | `low~medium` | `full-access` | [worker.md](roles/worker.md) |
| Reviewer | **Worker(1차는 Lead)와 다른 프로바이더 패밀리 강제** (`claude` ↔ `codex` ↔ `gemini`) | `high` | 문서 쓰기 가능(`review.md`·`PASS` 시 `reports/`만 허용) | [reviewer.md](roles/reviewer.md) |

- Codex 고속 모드(`Worker · Fast`)는 `inspect_provider`에서 `fast_mode`를 확인한 뒤 `settings: { features: { "fast_mode": true } }`로 전달한다.
- Reviewer는 같은 프로바이더 내 다른 모델이 아니라 **서로 다른 프로바이더 패밀리**를 선택해야 한다.

## 3. Paseo 위임 체크리스트

1. **워크트리 생성 (`create_workspace`)** — `isolation: "worktree"`, `mode: "branch-off"`, `branchName: "spec/<NNN>-<slug>"`(또는 `"fix/<slug>"`), `baseBranch: "main"`으로 격리 워크스페이스를 만든다. 생성 직후 워커가 `.env`/포트/DB 스키마를 초기화하도록 `./scripts/wt-new.sh --init-env <SPEC-NNN|fix>`를 안내한다.
2. **에이전트 생성 (`create_agent`)** — `workspaceId`, `provider`(`<provider>/<model>`), `settings`(`modeId`, `thinkingOptionId`, 필요 시 `features`), `initialPrompt`, `subscribe: true`(`detached: false`)를 전달한다. **상태 폴링은 금지한다.** 턴을 종료하고 구독 알림을 기다린다.
3. **부모 관계 확인 (`get_agent_status`)** — 생성 직후 `snapshot.labels["paseo.parent-agent-id"]`가 현재 Lead 에이전트 ID와 일치하는지 확인한다. 일치하지 않거나 확인할 수 없으면 재시도를 멈추고 상태를 보고한다.
4. **재지시·후속 전달 (`send_agent_prompt`)** — Reviewer의 `CHANGES_REQUESTED` 수정 지시나 추가 맥락은 새 에이전트를 띄우지 않고 기존 에이전트에 보낸다. 반드시 전달해야 하는 지시는 `activeTurnBehavior`에 `queue` 또는 `interrupt`를 사용한다.
5. **정리 (`archive_agent` / `archive_workspace`)** — 정찰·감사가 끝난 단독 에이전트는 `archive_agent`로 정리한다. `main` 머지와 미커밋 변경 확인이 끝나면 `archive_workspace`로 워크트리·에이전트·터미널을 일괄 정리한다(경고 발생 시 사용자 확인 없이 `force: true`를 쓰지 않는다).

## 4. `initialPrompt` 5줄 템플릿

역할 규칙 본문을 프롬프트에 복사하지 말고 역할 문서 경로와 작업 대상만 5줄로 전달한다.

### Explorer

```text
역할 문서 `.sdd/roles/explorer.md`를 먼저 읽고 규칙을 따르세요.
대상 작업: <탐색 주제 또는 SPEC-NNN 후보 범위>
기준 경로·문서: `domain/glossary.md`, `domain/rules.md`, <관련 디렉터리>
파일을 생성·수정·삭제하지 말고 읽기 전용으로 정찰하세요.
역할 문서의 5항목 구조화 포맷으로 요약해 보고하세요.
```

### Worker

```text
역할 문서 `.sdd/roles/worker.md`를 먼저 읽고 규칙을 따르세요.
담당 스펙: SPEC-NNN (`specs/NNN_<slug>/spec.md`, `plan.md`) / 브랜치: `spec/NNN-<slug>`
시작 전 `.env.worktree`가 없으면 `./scripts/wt-new.sh --init-env SPEC-NNN`을 실행하세요.
`x-sdd.owns` 범위만 구현·테스트하고 `plan.md` 하단에 구현 사실 메모(3~5줄)를 기록하세요.
`./scripts/sdd-gate.sh SPEC-NNN` PASS 후 커밋하고 Lead에게 보고하세요(`reports/`·`review.md` 수정 금지).
```

### Reviewer

```text
역할 문서 `.sdd/roles/reviewer.md`를 먼저 읽고 규칙을 따르세요.
감사 대상: SPEC-NNN (<1차 리뷰(main) | 2차 감사(spec/NNN-<slug>)>) / 구현 모델: <provider/model>
기준 문서: `specs/NNN_<slug>/spec.md`, `plan.md`, `domain/rules.md`, 관련 `contracts/`
결과는 `specs/NNN_<slug>/review.md`에 기록하고 `PASS`/`CHANGES_REQUESTED`/`BLOCKED`를 판정하세요.
2차 감사 `PASS`일 때만 `_templates/report.md`로 `reports/SPEC-NNN_<slug>.md`를 작성·커밋해 보고하세요.
```
