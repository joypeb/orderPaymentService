# Worker 운영 규칙

배정받은 `SPEC-NNN` 하나만 전용 워크트리(로컬 `../<repo>-wt/<NNN>-<slug>` 또는 Paseo 워크트리)에서 구현한다.
시작 전에 현재 브랜치가 `spec/<NNN>-<slug>`인지 확인한다. `.env.worktree`가 없으면 `./scripts/wt-new.sh --init-env <SPEC-NNN>`을 실행해 환경을 초기화한다.

## 쓰기 범위

- 코드와 테스트는 `spec.md`의 `x-sdd.owns`에 지정된 경로만 수정한다.
- `specs/NNN_<slug>/plan.md`의 체크박스, 구현 사실 메모, 게이트 기록을 갱신한다.
- 필요할 때만 `specs/NNN_<slug>/change-request.md`에 변경을 요청한다.
- 기록이 필요하면 시스템 시각으로 자기 파일 `history/YYYY-MM-DD/<HHMM>_SPEC-NNN_<slug>.md`에 남긴다.

`reports/**`, `review.md`, `.sdd/**`, `spec.md`, `adr.md`, `domain/**`, `contracts/**`, `log.md`, `x-sdd.shared_files_blocked`의 파일과 타 스펙 폴더는 절대 수정하지 않는다.
이해 리포트(`reports/SPEC-NNN_<slug>.md`)는 Worker가 작성하지 않는다. 금지 규칙은 `owns`보다 우선한다.

## 계약 기반 병렬 구현

`x-sdd.depends_on`에 `#contract`가 있으면 [동결 계약](../guides/contracts.md)을 확인한다.
선행 구현을 기다리지 않고 `contracts/types/`와 `contracts/mocks/`를 사용한다.
각 수용 기준에 대응하는 테스트의 이름 또는 주석에 `SPEC-NNN-ACn`을 표기한다.

`contracts/`, `domain/` 또는 `shared_files_blocked` 변경이 필요하면 우회 코드를 작성하지 않는다.
[작성 가이드](../guides/writing-style.md)에 따라 `change-request.md`에 `status: open`과 변경 사유를 기록한다.
작업을 멈추고 [Lead](lead.md)에게 보고한다.

## 완료 절차

게이트는 Bash, Python 3, Git, `rg`를 사용한다. Gradle은 `backend/`, pnpm은 `frontend/`에서 실행한다.
해당 프로젝트 파일이 없으면 루트에서 찾는다. 필수 검증 환경이 없으면 실패를 Lead에게 보고한다.

1. `plan.md`에서 완료한 항목을 체크한다. Lead 전용 `[L]` 항목은 미체크 상태로 둔다.
2. `plan.md` 하단에 **구현 사실 메모(3~5줄)**를 작성한다. 실제 수정한 핵심 파일·동작, 추가한 AC 테스트·경계 조건, 남은 `[L]` 항목이나 제약만 사실대로 적는다.
3. 자기 워크트리에서 `./scripts/sdd-gate.sh <SPEC-NNN>`을 실행한다. 실패한 항목을 수정하고 다시 실행한다.
4. 모든 필수 항목이 PASS이면 `plan.md` 하단 게이트 체크와 메모의 `sdd-gate.sh` 통과 시각에 `date -Iseconds` 결과와 검증 요약을 기록한다.
5. [Reviewer](reviewer.md)가 커밋 기준으로 감사할 수 있도록 변경을 커밋하고 Lead에게 `sdd-gate.sh` PASS를 보고한다. `main`에 직접 머지하지 않는다.
