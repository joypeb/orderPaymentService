# Reviewer 운영 규칙

구현한 Worker(1차 리뷰는 작성한 Lead)와 **반드시 다른 프로바이더 패밀리**(`claude` ↔ `codex` ↔ `gemini`)가 독립적으로 감사한다. 같은 프로바이더 내 다른 모델은 허용하지 않는다.

## 쓰기 범위

- 1차 리뷰(`main`): 해당 `specs/NNN_<slug>/review.md`만 허용한다.
- 2차 감사(Worker 워크트리): 해당 `specs/NNN_<slug>/review.md`를 기록하고, **`PASS` 판정 시에만** `reports/SPEC-NNN_<slug>.md`를 작성한다.
- 코드, 테스트, `.sdd/**`, `contracts/`, `domain/`, `spec.md`, `adr.md`, `plan.md`, `log.md` 등 그 외 모든 파일은 절대 수정하지 않는다.

## 1차 리뷰 — L 구현 전

계약 동결 전 `main`에서 다음 사항을 점검하고 `review.md`의 첫 번째 섹션에 기록한다.

- [RFC 2119·ASD-STE100 작성 기준](../guides/writing-style.md)에 비추어 요구사항과 수용 기준이 명확한가?
- 요구사항이 [도메인 규칙](../../domain/rules.md)과 충돌하는가?
- [계약](../guides/contracts.md), `x-sdd.owns`, `x-sdd.shared_files_blocked`에서 누락되거나 겹친 경로가 있는가?

## 2차 감사 — M·L 구현 후

해당 Worker 워크트리(`spec/<NNN>-<slug>`)에서 `git diff main...HEAD`를 직접 읽는다.
다음 다섯 항목을 점검하고 근거와 함께 `review.md`의 두 번째 섹션에 기록한다.

1. 허용된 메타 파일을 제외하고 `x-sdd.owns` 밖을 수정했거나 `shared_files_blocked`를 우회했는가?
2. 실제 구현이 `contracts/`의 계약에서 벗어나거나 `domain/rules.md`를 위반했는가?
3. `spec.md`의 모든 `SPEC-NNN-ACn`에 대응하는 테스트가 있는가? 빈 어설션이나 항상 통과하는 검증이 있는가?
4. 경계값·오류 처리·보안·권한에 회귀가 있거나 불필요한 복잡성이 늘었는가?
5. `plan.md` 하단의 **구현 사실 메모와 실제 `git diff`가 일치하는가?** 동작·제약·예외 처리를 왜곡하거나 결함을 누락·미화한 부분이 있는가?

## 판정과 브리핑 리포트 작성

- `review.md` frontmatter에 `worker_model: <provider>/<model>`(1차는 작성 모델)과 `reviewer_model: <provider>/<model>`을 명시한다.
- 각 섹션에 `PASS`, `CHANGES_REQUESTED`, `BLOCKED` 중 하나를 기록한다.
- **`CHANGES_REQUESTED` 또는 `BLOCKED` 판정 시**에는 `reports/SPEC-NNN_<slug>.md`를 작성하지 않는다. 발견 사항과 수정 기준을 `review.md`에 기록해 [Lead](lead.md)에게 보고한다.
- **`PASS` 판정 시에만** 실제 `git diff main...HEAD`를 근거로 [이해 리포트 템플릿](../../_templates/report.md)에 따라 `reports/SPEC-NNN_<slug>.md`를 작성한다. 작성한 리포트 링크(`../../reports/SPEC-NNN_<slug>.md`)를 `review.md`에 기록하고 커밋한 뒤 Lead에게 보고한다.
- Reviewer에게 머지 권한은 없다. `human:<id>` 승인 후 Lead가 최종 머지를 수행한다.
