# Contract-First 계약 작성과 검증

[Lead](../roles/lead.md)가 구현 전에 계약과 예시 데이터를 함께 작성한다.
각 스펙의 `x-sdd.contracts`에 필요한 파일을 명시한다.

## 경로별 책임

- `contracts/api/<domain>.openapi.yaml`은 도메인별 HTTP API와 `info.x-contract-status: draft | frozen`을 정의한다.
- [루트 스펙](../../contracts/api/root.openapi.yaml)은 Lead 전용이다. 도메인별 경로와 구성 요소를 `$ref`로 집계한다.
- `contracts/types/`에는 HTTP 외부의 내부 모듈 인터페이스와 공유 DTO 계약을 둔다.
- `contracts/mocks/`에는 하위 Worker가 즉시 사용할 Stub과 Mock 픽스처를 둔다.
- `contracts/schema/`에는 확정된 DB 스키마와 비동기 이벤트 계약을 둔다.

## OpenAPI 버전

검증 도구·코드 생성기·LLM 호환성을 위해 기본값은 `openapi: "3.1.0"`으로 고정한다.
다음 기능 중 하나가 필요할 때만 `openapi: "3.2.0"` 전환을 검토한다.

- SSE·JSONL 스트리밍의 `itemSchema`
- `QUERY` 또는 `additionalOperations`
- 계층형 태그의 `parent`, `summary`, `kind`
- 예시의 `dataValue` 또는 `serializedValue`

프로젝트의 검증·Mock·코드 생성 도구가 모두 오류 없이 통과해야 전환한다.

## Stub·Mock과 동결

1. 각 연산의 정상 응답과 오류 응답을 계약의 상태 코드, 필드 타입, 필수 여부에 맞춰 작성한다.
2. Stub은 정해진 입력에 해당 픽스처를 반환한다. Mock은 호출 인자와 기대 동작을 검증한다.
3. Lead는 계약과 픽스처의 일치를 확인하고 `redocly lint` 또는 `spectral lint`로 도메인·루트 스펙을 검증한다.
4. L 트랙의 1차 리뷰와 인간 승인 후 Lead가 `info.x-contract-status: frozen`을 기록한다.
5. `SPEC-NNN#contract`에 의존하는 [Worker](../roles/worker.md)는 동결된 계약과 픽스처로 병렬 구현을 시작한다.

Worker는 동결 후 계약을 임의로 수정하지 않는다. 변경이 필요하면 `specs/NNN_<slug>/change-request.md`에 `status: open`을 기록하고 Lead에게 보고한다.
