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
- [ ] `reports/SPEC-NNN_<slug>.md`를 작성했다.
- [ ] `./scripts/sdd-gate.sh SPEC-NNN`의 필수 항목을 모두 통과했다.
  - 통과 시각 — {{date -Iseconds 출력}}
  - 결과 — {{항목별 PASS 요약과 SKIP 사유}}
