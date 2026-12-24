---
type: SDD Review
spec: SPEC-NNN
worker_model: "" # <provider>/<model> (1차 리뷰에서는 작성 모델)
reviewer_model: "" # <provider>/<model> · worker_model과 반드시 다른 프로바이더 패밀리여야 한다.
verdict: PENDING # PENDING | PASS | CHANGES_REQUESTED | BLOCKED
---

<!-- M은 1차를 생략한다. 각 차수의 판정은 해당 섹션에 보존하고 verdict에는 현재 차수의 상태를 기록한다. -->

## 1. 구현 전 스펙·계약 리뷰 (L · main)

계약 동결 전 판정 — {{PASS | CHANGES_REQUESTED | BLOCKED}}

- [ ] 요구사항과 수용 기준이 RFC 2119와 ASD-STE100에 맞고 모호하지 않다.
- [ ] 요구사항이 `domain/rules.md`의 불변식과 충돌하지 않는다.
- [ ] `depends_on`의 선행 계약과 필요한 계약 파일·Mock이 빠짐없이 연결된다.
- [ ] `x-sdd.owns`와 `x-sdd.shared_files_blocked`에 누락이나 충돌이 없다.

### 발견 사항 (Findings)

| 심각도 | 위치 | 문제와 근거 | 요청 사항 |
| --- | --- | --- | --- |
| {{등급}} | {{문서·항목}} | {{영향}} | {{수정 기준}} |

## 2. 구현 후 코드·메모 감사 (M/L · Worker 워크트리)

`spec/<NNN>-<slug>`에서 `git diff main...HEAD`를 직접 읽고 판정한다.

감사 대상 커밋 — {{HEAD}} / 판정 — {{PASS | CHANGES_REQUESTED | BLOCKED}}
<!-- CHANGES_REQUESTED 또는 BLOCKED일 때는 리포트를 작성하지 않고 아래 링크 줄을 비워 둔다. -->
브리핑 리포트 (PASS 시 필수) — [SPEC-NNN 이해 리포트](../../reports/SPEC-NNN_<slug>.md)

- [ ] 허용 메타 파일 외 변경이 `x-sdd.owns` 안에 있고 `shared_files_blocked` 우회가 없다.
- [ ] 구현이 `contracts/`와 일치하고 `domain/rules.md`를 지킨다.
- [ ] 모든 `SPEC-NNN-ACn` 테스트가 실제 결과를 검증한다. 빈 어설션이나 항상 통과하는 검증이 없다.
- [ ] 경계값·오류 처리·보안·권한 회귀와 불필요한 복잡성이 없다.
- [ ] **`plan.md` 구현 사실 메모와 실제 `git diff`가 일치한다.** 메모가 실제 동작·제약·예외를 정확히 서술하고 결함을 누락·미화하지 않는다.

### 발견 사항 (Findings)

| 심각도 | 위치 | 문제와 근거 | 요청 사항 |
| --- | --- | --- | --- |
| {{등급}} | {{파일·줄 또는 AC}} | {{재현 조건과 영향}} | {{수정 기준}} |
