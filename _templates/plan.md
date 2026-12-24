---
type: SDD Plan
spec: SPEC-NNN
status: draft
# draft | in-progress | done
---

## 구현 순서

<!-- [P] 병렬 가능, [S] 선행 필요, [L] Lead 통합 전용. Worker는 [L]을 체크하지 않는다. -->
- [ ] [P] {{수용 기준}}을 검증하는 테스트를 작성한다.
- [ ] [P] {{동결 계약과 Mock}}을 사용해 {{독립 동작}}을 구현한다.
- [ ] [S] {{선행 항목}} 완료 후 {{연결할 동작}}을 검증한다.
- [ ] [L] {{공통 파일}}을 연결한다.
- [ ] [L] Mock을 실제 구현으로 교체한 뒤 통합 테스트를 실행한다.

## 게이트

- [ ] 각 `SPEC-NNN-ACn`을 테스트 이름 또는 주석에 넣고 테스트를 통과했다.
- [ ] 하단 구현 사실 메모(3~5줄)를 작성했다.
- [ ] `./scripts/sdd-gate.sh SPEC-NNN`의 필수 항목을 모두 통과했다.
  - 통과 시각 — {{date -Iseconds 출력}}
  - 결과 — {{항목별 PASS 요약과 SKIP 사유}}

## 구현 사실 메모 (Worker 작성, 3~5줄)

<!-- Worker는 reports/를 작성하지 않는다. 실제 변경 사실만 3~5줄로 적으면 Reviewer가 2차 감사에서 git diff와 대조한다. -->
- 핵심 변경 — {{수정·추가한 핵심 파일과 구현 동작}}
- 검증 근거 — {{추가한 SPEC-NNN-ACn 테스트와 경계 조건}}
- 제약·남은 통합 — {{Mock 사용, 미체크 [L] 항목, 알려진 제약}}
- `sdd-gate.sh` 통과 시각 — {{date -Iseconds 출력}}
