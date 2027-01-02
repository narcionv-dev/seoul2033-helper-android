# 능력치 보정 확률 곡선 스키마 `chance.curve` (2027-01-02)

선택지의 성공 확률이 능력치 레벨 `L` 에 따라 변하는 경우를 표현하는 **선택 필드** `chance.curve` 를 스키마·파서·검증기·앱 UI 에 추가했다.
기존 사건 238건 JSON 은 한 글자도 바꾸지 않았다(`curve` 없음 → 모델에서 `null`, 화면 레이아웃 그대로).

## 1. 모델

레벨 `L` 에서의 성공 확률(%):

```
p(L) = clamp((L + a) / (L + b), 0.0, 1.0) × 100
단, L + b <= 0.0 이면 p(L) = 0.0
```

- `stat`: 보정에 쓰는 능력치 이름(1자 이상).
- `a`, `b`: 유한한 실수 계수.
- `note`: 선택 메모(근거·주의). 없으면 null/생략.

검증 예시(가짜 테스트 수치): `a = 0.9, b = 4.5`

| L | 식 | 확률 |
|---|---|---|
| 0 | 0.9 / 4.5 | 20.0% |
| 1 | 1.9 / 5.5 | 34.5% |
| 3 | 3.9 / 7.5 | 52.0% |
| 5 | 5.9 / 9.5 | 62.1% |
| 10 | 10.9 / 14.5 | 75.2% |

방어 규칙:
- `a = 0.0, b = 4.0, L = 0` → `0.0 / 4.0 = 0.0%`.
- 분모 `L + b` 가 0 이하(또는 유한하지 않음)이면 `0.0%`.
- `(L + a) / (L + b)` 가 0 보다 작으면 0%, 1 보다 크면 100% 로 자른다.

## 2. JSON 스키마 예시

`schema/event.schema.json` 의 `$defs.chance.properties` 에 추가:

```json
"curve": {
  "type": "object",
  "additionalProperties": false,
  "required": ["stat", "a", "b"],
  "properties": {
    "stat": { "type": "string", "minLength": 1 },
    "a": { "type": "number" },
    "b": { "type": "number" },
    "note": { "type": "string" }
  }
}
```

사건 파일 안에서는 선택지의 `chance` 객체 안에 둔다:

```json
"chance": {
  "displayed": null,
  "guide": null,
  "measured": { "rate": null, "samples": 0 },
  "status": "미확인",
  "note": null,
  "curve": {
    "stat": "교섭",
    "a": 0.9,
    "b": 4.5,
    "note": "가짜 테스트 수치(검증 예시)"
  }
}
```

주의:
- `curve` 는 `displayed`·`guide`·`measured.rate` 가 아니므로 기존 `status` 교차 규칙(확인/미확인)에 영향을 주지 않는다. `curve` 만 있고 확률 숫자가 없으면 `status` 는 `미확인` 이어야 한다.
- `curve.note` 는 문자열만 허용한다(null 불가).
- `chance` 의 기존 필수 필드(`displayed`, `guide`, `measured`, `status`, `note`)는 그대로다.

## 3. 구현

| 위치 | 변경 |
|---|---|
| `schema/event.schema.json` | `$defs.chance.properties.curve` 추가(선택 필드, 기존 필수 목록 무변경) |
| `Models.kt` | `ChanceCurve(stat, a, b, note?)` + `probabilityPercent(L)`, `probabilityText(L)`, `formulaText`, `overlaySummary`, `formatCurvePercent`; `Chance.curve: ChanceCurve? = null` |
| `EventSchemaValidator.kt` | `CHANCE_KEYS` 에 `curve` 추가. `curve` 가 있을 때만 객체·필수 키(`stat`·`a`·`b`)·추가 필드 금지·`stat` 비어 있지 않은 문자열·`a`·`b` 유한한 숫자·`note` 문자열을 방어 검증 |
| `EventParser` | `chance.curve` 를 선택적으로 읽어 `ChanceCurve` 로 변환(없으면 null) |
| `DetailScreen.kt` | `curve` 가 있는 선택지에만 `{stat} Lv.{L} → {XX.X}%` + `−`/`+` 스텝퍼(Lv.0~10, 기본 0) + 식 `(L + 0.9) / (L + 4.5) × 100%` + `note` 표시 |
| `FloatingOverlayService.kt` | 요약 줄에 `{stat} 곡선 (L0 20.0% ~ L10 75.2%)` 한 줄 추가(`curve` 가 있을 때만) |
| `Records.kt` | 변경 없음 — `curve` 는 로컬 시도 기록·가중 추정(`guide` 기반)에 섞지 않는다 |

표시 형식:
- 상세 화면 값은 항상 소수 한 자리(`20.0%`). 스텝퍼는 `Lv.0`~`Lv.10` 범위이고 범위 밖에서는 `−`/`+` 버튼이 비활성화된다.
- `curve` 가 없는 기존 238건 선택지는 곡선 블록 자체를 렌더링하지 않아 기존 레이아웃과 같다.

## 4. 검증·픽스처

- `schema/fixtures/valid_chance_curve.json` 추가(전체 18개, `expected.json` 에 `schemaValid: true`, `loaderValid: true`). 수치는 가짜 검증 예시이며 실제 게임 값이 아니다.
- `scripts/validate_fixtures.py`: Python `jsonschema` 4.10.3 `Draft202012Validator` + `FormatChecker()` 로 18개 픽스처 대조.
- `FixtureValidationTest`: 픽스처 수 18개, 유효 5개 + `invalid_duplicate_label`(스키마 통과) = schemaValid 6개, loaderValid 5개로 갱신.
- `ChanceCurveTest`: 예시 수치(L0/L1/L3/L5/L10), `a=0`, 분모 0·음수, 0~100 클램프, 식·요약 문자열, JSON 파싱, `curve` 유효성 오류 13종(문자열·필수 누락·빈 stat·숫자 stat·문자열 a·null b·bool b·추가 필드·숫자/null note·Infinity/NaN), `curve` 만으로 `status=확인` 이 되지 않음, 기존 픽스처·자산 238건 호환성(모두 `curve == null`).

## 5. 현재 한계 — 미연결 데이터

- 기존 사건 238건(나무위키 46건 + seore.org 원문 이식 192건)의 선택지 **1,647개 중 1,638개가 `chance.status = "미확인"`** 이다. 이 1,638건에는 `curve` 를 포함해 어떤 확률 값도 채우지 않았다(임의 값 채우기 금지).
- `assets/community` 의 통합 공략 인카운터(부록 A 336건, 나무위키 확장팩 1,430건)는 사건 스키마(`assets/events`)와 분리된 자체 형식이라 `chance.curve` 대상이 아니다.
- 따라서 **현재 `curve` 가 채워진 실제 사건은 0건**이며, UI 는 픽스처·향후 출처 확인 데이터로만 보인다. 곡선 계수(`a`, `b`)와 `stat` 은 공식 문서·공략 등 출처에서 확인된 값만 `chance.curve` 로 적어야 하고, 확인 전에는 `status: "미확인"` 과 `chance.note` 인용만 둔다.
- 이 작업은 APK 디컴파일·게임 원문(바이트코드) 추출을 하지 않았고, 게임 원문 텍스트를 문서에 옮기지 않았다.

## 6. 다음 단계 후보

1. 출처가 확인된 선택지부터 `chance.curve` 를 채우고 `checked_at`·`sources` 를 함께 남긴다.
2. `curve` 계수의 0~10 레벨 범위 밖 상한/하한이 출처에 명시되면 별도 필드 없이 `note` 로만 남길지 결정한다.
3. 곡선을 가중 추정 `p0` 과 연결할지는 별도 결정(현재는 `guide` 숫자만 사용).
