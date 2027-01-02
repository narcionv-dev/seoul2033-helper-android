# 서울 2033 사건 데이터 스키마 (v1)

- `event.schema.json` — JSON Schema Draft 2020-12. 사건 1개 = `events/*.json` 파일 1개.
- `fixtures/` — 테스트 픽스처 18개 + `expected.json`
- `make_fixtures.py` — 픽스처 생성 스크립트

## 확정 사항
- **id는 최상위 필드**다. 로더·화면 모두 최상위 `id`를 읽는다.
- `expected.json`은 케이스마다 `schemaValid`와 `loaderValid`를 나눠 표기한다.
  - `invalid_duplicate_label.json`은 스키마로는 통과(`schemaValid: true`)하고 로더에서 중복 label 검사로 걸러진다(`loaderValid: false`).

## 로더가 지켜야 할 규칙 (스키마로 표현 안 되는 것 포함)
1. JSON Schema 검증 시 **format checker를 켠다**(`2026-02-31` 같은 날짜 차단).
2. `schemaVersion`은 1 고정.
3. `events/*.json` 전체에서 `id` 중복 금지.
4. 같은 사건 안에서 `choices[].label` 중복 금지.
5. 파일 누락·파싱 실패는 로드 오류로 처리.
6. 확률 규칙(스키마에 포함, 양방향 강제):
   - `measured.samples == 0`이면 `measured.rate == null`, `rate`가 숫자면 `samples >= 1`.
   - `status == "확인"`이면 `displayed`·`guide`·`measured.rate` 중 하나는 숫자.
   - `status == "미확인"`이면 셋 다 `null`.
   - `displayed`와 `guide`는 서로 덮어쓰지 않고 둘 다 보존.

## 확인 결과 (2026-12-31)
- Python `jsonschema` 4.10.3 `Draft202012Validator` + `FormatChecker()`로 17개 픽스처 모두 `expected.json`과 일치.

## 2027-01-02 추가 — 선택 필드 `chance.curve`
- `chance` 객체에 선택적 `curve`(`stat`·`a`·`b` 필수 + `note` 선택, 추가 필드 금지)를 추가했다. 레벨 L 에서 확률(%) = `clamp((L + a) / (L + b), 0..1) × 100`, 분모 `L + b <= 0` 이면 0.
- `curve` 는 `displayed`·`guide`·`measured.rate` 가 아니므로 `status` 확인/미확인 교차 규칙에는 영향을 주지 않는다. 기존 238건 사건 JSON 은 그대로 두었다(전부 `curve` 없음 → null).
- `valid_chance_curve.json` 을 18번째 픽스처로 추가했다(수치는 가짜 검증 예시). Python 18/18·Kotlin `FixtureValidationTest` 18개 대조 일치.
