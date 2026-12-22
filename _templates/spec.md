---
type: SDD Spec
status: draft # draft | stable | deprecated
verified: [] # Lead만 실제 승인 시 by: human:<id>, at: date -Iseconds 결과를 추가한다. L 계약 동결 및 M/L 최종 승인 시 각각 기록한다.
x-sdd:
  id: SPEC-NNN
  tier: M # M | L
  phase: 스펙작성 # 스펙작성 | 계약확정 | 구현중 | 리뷰완료 | 완료
  depends_on: [] # 예: ["SPEC-001#contract"]
  contracts: [] # 참조하는 계약과 Mock 파일의 저장소 상대 경로
  owns: [] # Worker가 수정할 코드·테스트 경로 글롭
  shared_files_blocked: [] # Lead 전용 공통 경로. owns보다 우선한다.
---

# SPEC-NNN · {{기능 이름}}

이 명세의 MUST, MUST NOT, SHOULD, SHOULD NOT, MAY는 RFC 2119에 따라 해석한다.

## 목표

{{사용자에게 필요한 결과와 측정 기준만 쓴다. 구현 방법은 제외한다.}}

## 범위 외 (Non-Goals)

- {{이번 스펙에서 다루지 않는 동작}}

## 요구사항

<!-- ASD-STE100: 조건을 먼저 쓰고 용어집의 표준 용어를 사용한다. 한 문장에 요구사항 하나를 20어절 이내로 쓴다. -->
<!-- 강도에 맞춰 반드시 ~해야 한다 (MUST), 반드시 ~해서는 안 된다 (MUST NOT), ~하는 것을 권장한다 (SHOULD), ~하지 않는 것을 권장한다 (SHOULD NOT), ~할 수 있다 (MAY) 중 하나를 쓴다. -->
- {{조건}}이면 {{주체}}는 반드시 {{측정 가능한 동작}}을 수행해야 한다 (MUST).

## 수용 기준

<!-- n을 1부터 시작하는 정수로 바꾼다. 기준마다 별도 마커를 사용한다. -->
- **SPEC-NNN-ACn** — {{초기 상태}}에서 {{입력}}을 받으면 {{주체}}는 반드시 {{관찰 가능한 결과}}를 반환해야 한다 (MUST).
