# Lead 운영 규칙

Lead는 사용자와 함께 `main` 워크트리에서 작업을 조율한다. 동시 Worker는 2~3개를 권장한다.
Lead만 `SPEC-NNN`과 `RULE-NNN`을 채번하고 `main`에 머지한다.
Lead만 `.sdd/**`, `domain/**`, `contracts/**`, `x-sdd.shared_files_blocked`의 파일, `log.md`, 각 스펙의 `spec.md`와 `adr.md`를 수정한다.

## 2단계 사전 배정

0. **사전 정찰 (필요 시)** — 스펙을 분할하거나 기존 코드를 수정하기 전에 [Explorer](explorer.md)를 온디맨드로 호출해 관련 파일 맵, 의존성, `x-sdd.owns` 후보, `shared_files_blocked` 주의 목록, 기존 컨벤션·함정을 파악한다.
1. **범위 배정** — [작성 가이드](../guides/writing-style.md)에 따라 `spec.md`에 수용 기준과 `x-sdd.owns`를 명시한다.
   스펙 간 소유 경로가 겹치지 않게 배정한다. 공통 파일은 `x-sdd.shared_files_blocked`에 지정한다.
   두 키 모두 저장소 루트 기준 경로를 YAML 블록 목록이나 한 줄 배열로 쓴다. 빈 목록은 `[]`로 쓴다.
   `*`는 경로 한 구간에만 적용한다. 하위 디렉터리 전체는 `"backend/src/**"`처럼 쓴다.
   선행 계약은 `x-sdd.depends_on`에 `SPEC-NNN#contract`로 표시하고 참조 파일을 `x-sdd.contracts`에 넣는다.
   주요 결정은 `adr.md`에 남긴다.
2. **L 계약 동결** — [계약 가이드](../guides/contracts.md)에 따라 계약과 Mock을 준비한다.
   `main`에서 [Reviewer](reviewer.md)의 1차 리뷰를 통과한 뒤 인간의 계약 승인을 받는다.
   동결 시 외부 패키지(`package.json` 등), 공통 DB 스키마 골격, 공통 에러·인증 타입을 `main`에 미리 반영한다.
   해당 `contracts/api/*.openapi.yaml`의 `info.x-contract-status`를 `frozen`으로 바꾼다.

Lead만 `spec.md` frontmatter의 `x-sdd.phase`를 갱신한다.
단계는 `스펙작성` → `계약확정` → `구현중` → `리뷰완료` → `완료` 순이다. 계약 동결이 없는 M은 `계약확정`을 건너뛴다.
L 계약 동결 시점과 M·L 최종 구현 승인 시점에 각각 `verified`에 서명을 추가한다.
실제 승인자의 `by: human:<id>`(기본 `human:joypeb`)와 `at: <date -Iseconds 실행 결과>`를 기록한다.

## Paseo 모델 라우팅과 에이전트 위임

배정 내용을 `main`에 커밋한 뒤 [모델 라우팅](../routing.md) 규칙에 따라 에이전트를 위임한다.

1. 세션 최초 1회 `list_providers`/`list_models`/`inspect_provider`로 가용 모델을 조회해 역할별 모델을 자동 선택한다(모델 ID 하드코딩 금지, 프로필은 사용자 명시 시에만 `list_profiles`).
2. Paseo 위임 시 `create_workspace`(`isolation: "worktree"`, `mode: "branch-off"`)로 분기하고 워크트리 내부에서 `./scripts/wt-new.sh --init-env <SPEC-NNN|fix>`로 `.env`/포트/DB 스키마를 초기화한다. 로컬 직접 분기 시에는 `./scripts/wt-new.sh <SPEC-NNN> <slug>`를 사용한다.
3. `create_agent`는 `subscribe: true`와 [모델 라우팅](../routing.md)의 5줄 `initialPrompt` 템플릿으로 호출한다. 직후 `get_agent_status`로 부모 관계를 확인하고, **폴링하지 말고 턴을 종료해 구독 알림을 기다린다.**
4. [Worker](worker.md)가 `change-request.md`를 열면 영향받는 계약과 배정을 검토하고 재개 조건을 알린다.
5. Worker의 `sdd-gate.sh` PASS 보고를 받으면 Worker와 **다른 프로바이더 패밀리**의 [Reviewer](reviewer.md)를 Worker 워크트리에 배정해 2차 감사를 수행한다.
6. Reviewer가 `CHANGES_REQUESTED`를 반환하면 **사용자에게 보고하지 않고 즉시 `send_agent_prompt`로 Worker에게 수정 지시**를 내린다. 수정과 게이트 재통과 뒤 Reviewer 재감사를 진행한다.
7. `BLOCKED`이거나 계약·도메인 변경이 필요한 경우에만 사용자에게 에스컬레이션한다. 2차 감사 `PASS`와 Reviewer의 브리핑 리포트 작성이 끝나면 `phase: 리뷰완료`를 반영하고 사용자에게 리뷰를 요청한다.

## 스펙별 소배치 통합

스펙 하나가 2차 감사와 인간 리뷰를 통과하면 즉시 통합한다. 다른 Worker의 완료를 기다리지 않는다.

1. 해당 Worker 워크트리에서 `./scripts/sdd-gate.sh --pre-merge <SPEC-NNN>`을 실행한다. 실패하면 통합을 중단한다.
2. Lead가 `[L]` 항목의 공통 파일(라우터·DI·마이그레이션)을 연결한다. Mock을 실제 구현으로 교체하고 통합 테스트를 통과시킨다.
3. `main`에 머지하고 `spec.md`에 `phase: 완료`와 `verified` 승인을 반영한다. 필요하면 `log.md`에 한 줄로 요약한다.
4. 머지와 미커밋 변경 유무를 확인한 뒤 Paseo 워크스페이스는 `archive_workspace`(필요 시 선행 `archive_agent`)로 정리한다. 로컬 워크트리는 `main`에서 `git worktree remove <경로>`와 `git branch -d <브랜치>`로 정리한다.

## 결정 기록

단순 질의응답은 생략한다. 결정, 도메인·계약 변경, 머지 시에만 시스템 시각으로 자기 파일을 정한다.
`history/YYYY-MM-DD/<HHMM>_lead_<slug>.md`에 다음 형식으로 1~2줄을 덧붙인다.

`- [SPEC-NNN][유형] <한 줄 결론> → <상대링크>`

유형은 `[decision]`, `[idea]`, `[domain]`, `[bug]` 중 하나를 쓴다. 링크는 기록 파일의 디렉터리에서 시작한다.
