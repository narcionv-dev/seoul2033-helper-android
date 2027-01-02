# seore.org 원문 → 기존 사건 JSON 이식 (batch 3, 42건, 2027-01-02)

`app/src/main/assets/community/seore_encounters.json`(부록 A, seore.org)의 인카운터 42건을 `app/src/main/assets/events/seore_ev_*.json` 으로 옮긴 세 번째 배치다.
batch 2(커밋 `3619edc`, 100건) 뒤에 남아 있던 후보 42건 전부다. 이식분은 192건, 전체 사건은 238건이 됐다.
주인 결정 네 가지(#312)를 적용했다 — ① 상태 문구 `state` 이식 ② OR 조건 `anyOf` 스키마 확장 ③ 화염병/화염방사기 표기 통합 ④ 남은 후보 42건 이식(직업 목록 10건·`배달` 제외 유지).

## 건수

| 단계 | 건수 |
|---|---|
| 부록 A 전체 | 336 |
| 선택지가 없어 이식 대상이 아님 | 124 |
| 선택지 있음 | 212 |
| 제목이 기존 나무위키 46건과 겹쳐 제외(유지) | 9 |
| batch 1 이식 | 50 |
| batch 2 이식 | 100 |
| **batch 3 이식** | **42** |
| 남은 후보(선택지 있음) | **0** |
| 제외 유지 | 11 (`ㄱ`~`ㅍ` 직업 목록 10건 · 제목 `배달` 중복 1건) |

batch 3 42건 = basic 14 · conditional 12 · expansion 16. 사건 id 는 `seore_ev_<문서>_<번호>` 형식 그대로이고, 같은 사건 안 라벨 중복·기존 196건과의 id·제목 겹침은 0이다.

## 주인 결정 4규칙 적용(#312)

### ① 상태 문구 `state` 이식 — 3건 (batch 2 데이터 수정)

batch 2에서 조건 없이 버렸던 상태류 문구를 원문 근거가 있는 대로 `type: "state"` 로 되돌렸다. 세 건 모두 batch 2 이식분 안의 수정이다(batch 3 42건의 원문에는 상태 조건이 없었다).

| 사건 | 선택지 | 이식 결과 |
|---|---|---|
| `seore_ev_special_042` 산타 할아버지(크리스마스 한정) | `와! 저 착한 어린이에요!` | `state: 좋은 평판` |
| `seore_ev_basic_076` 산짐승들의 습격 | `예삐와 연락한다` | `state: 예삐와 구면` |
| `seore_ev_expansion_043` 스위트 팍 | `무슨 일이시죠? → 준다 (초롤릿) / 초콜릿은 없지만, 구할 수 있는 곳은 알아요.` | `state: 미군과 우호적` |

- 원문에서 선택지 **결과(획득)** 로 적힌 문구는 상태 조건이 아니라 `outcome.success.gain` 으로 옮겼다.
  - `seore_ev_special_009` 매우 추운 밤 — `아무것도 없음` → gain `감기` (원문 `감기 획득`)
  - `seore_ev_expansion_087` 할머니와 술 배틀 — `유혹에 넘어간다.` → gain `돈 1칸`(원문 `+돈 1칸, 인카운터 종료`), `술 잘 못 마시는데...` → gain `술 셈`, `두통`(원문 `+술 셈, 두통`). 같은 사건에서 `+체력 1칸` 은 수치라 버린다.
  - 배치 2에서 `+` 표기가 `requires` 쪽에 남아 있던 것은 위 세 선택지뿐이었고, 이번에 정리했다.
- `미쳐버림` 2건(`seore_ev_basic_056`, `seore_ev_basic_108`)은 batch 2 그대로다.

### ② OR 조건 3건 — `anyOf` 스키마 확장

| 사건 | 선택지 | 원문 조건 | 이식 결과 |
|---|---|---|---|
| `seore_ev_basic_017` 우울한 밤 | `맛있는 걸 좀 먹는다.` | `맥주 or 요리 실력` | `anyOf[gadget 맥주, ability 요리 실력]` |
| `seore_ev_expansion_037` 신주호와 신 개미굴 | `불로 태워버린다.` | `화염병 or 화염방사기` | `anyOf[gadget 화염병, gadget 화염 방사기]` |
| `seore_ev_expansion_037` 신주호와 신 개미굴 | `알을 불태우겠다고 위협한다.` | `화염 방사기 or 화염병` | `anyOf[gadget 화염병, gadget 화염 방사기]` |

- `schema/event.schema.json` — `requires[]` 항목을 `oneOf` 로 넓혀 단일 조건(`$defs/requirement`: `type` enum ability·gadget·state·title + `name` + `level`) 또는 OR 조건(`$defs/anyOfRequirement`: `anyOf` 대안 2개 이상 + `note`)을 받는다. 대안 하나하나는 단일 조건 형식이다(중첩 anyOf 불가).
- `EventSchemaValidator` — `ANY_OF_KEYS`, `validateRequirement`(anyOf 분기) + `validateSingleRequirement`, `EventParser.parseRequirement`(anyOf → `Requirement.anyOf`). anyOf 대안이 1개거나, anyOf 와 type·name 을 같이 쓰거나, 대안의 type 이 enum 밖이면 거부한다.
- `Models.Requirement` — `anyOf: List<Requirement>`, `note: String?`, `isAnyOf`, `displayText` 추가. 표시 문구는 단일이면 `능력 교섭 Lv.2`, anyOf 면 `가젯 화염병 또는 가젯 화염 방사기`.
- `DetailScreen`·`FloatingOverlayService` — 조건 표시를 `req.displayText` 로 통일. 기록 스냅샷 표시(`snapshotText`)에 `anyOf` → `택1` 추가.
- `Records.EstimateCalculator` — `snapshotOf(req: Requirement)` 추가: anyOf 는 `type="anyOf"` 하나로 묶고 대안 이름을 ` 또는 ` 로 이은 문자열을 name 에 넣는다.
- `FixtureValidationTest.anyOfRequirementIsAcceptedAndValidated()` 추가(허용·대안 1개 거부·type 혼용 거부·잘못된 대안 타입 거부·파서 displayText/note 확인).
- 기존 ability·gadget·state·title 데이터와 픽스처 17개는 그대로 통과한다(픽스처 파일·`expected.json` 무변경).

### ③ 화염병/화염방사기 표기 통합

- 띄어쓰기만 다른 두 표기를 한 항목으로 정규화했다: `화염병`(gadget) 과 `화염 방사기`(gadget, batch 2 에서 쓰던 표기). `화염방사기` 표기는 데이터에 남기지 않는다.
- 원문 문구는 `anyOf[].note` 에 그대로 보존했다 — `원문: 화염병 or 화염방사기`, `원문: 화염 방사기 or 화염병`.
- anyOf 대안 이름은 각각 검색 `keywords` 에 넣었다(`화염병`, `화염 방사기`).
- batch 2 데이터의 `keywords` 에 남아 있던 ` or ` 원문 문구 3개(`맥주 or 요리 실력 + 생고기`, `화염병 or 화염방사기`, `화염 방사기 or 화염병`)는 검색어에서 뺐다. 원문 문구는 각 조건의 `note` 에 남아 있다.

### ④ 남은 후보 42건 이식 — 제외 유지

- 직업 목록 10건(`seore_expansion_075`~`084`)과 `seore_expansion_015` `배달`(제목 `배달` 이 `seore_conditional_025` 에 이미 있음)은 batch 2 와 같이 제외한다.
- batch 3 42건 가운데 조건(`requires`)이 붙은 사건은 11건이다. `교섭Lv.2` → `ability 교섭 Lv.2`, `강력한 직감 Lv.2` → `ability 강력한 직감 Lv.2`, `순수한 얼굴+돈` → `ability 순수한 얼굴` + `gadget 돈` 으로 나눴다.
- 조건이 아닌 문구(확률 숫자, 결과 서술)는 이 42건에는 없었다. 버린 토큰 0건.

## 이식한 42건

| id | 제목 | 선택지 | next 확인 | 확률 note |
|---|---|---|---|---|
| `seore_ev_basic_053` | 작전 중인 미군 | 5 | 1 | 0 |
| `seore_ev_basic_055` | 허름한 약방 | 12 | 1 | 0 |
| `seore_ev_basic_059` | 타는 쓰레기 / 안 타는 쓰레기 더미 | 4 | 1 | 2 |
| `seore_ev_basic_061` | 트럼프 카드 | 6 | 0 | 0 |
| `seore_ev_basic_064` | 차가운 밤 2 | 4 | 0 | 1 |
| `seore_ev_basic_070` | 심부름 센터 남녀 | 6 | 1 | 0 |
| `seore_ev_basic_078` | 지도 보고 행로 정하기 | 8 | 0 | 0 |
| `seore_ev_basic_083` | 컨테이너 | 6 | 0 | 1 |
| `seore_ev_basic_084` | 슈퍼푸드 노인 | 2 | 0 | 0 |
| `seore_ev_basic_097` | 의약품 상인 | 11 | 2 | 0 |
| `seore_ev_basic_103` | 뉴비 소매넣기 | 6 | 1 | 0 |
| `seore_ev_basic_105` | 빈 고급 주택 | 7 | 1 | 0 |
| `seore_ev_basic_106` | 황량한 쓰레기 산 | 9 | 3 | 0 |
| `seore_ev_basic_110` | 부서진 편의점 | 6 | 2 | 0 |
| `seore_ev_conditional_022` | 닌텐도 플레이 | 3 | 0 | 0 |
| `seore_ev_conditional_025` | 배달 | 3 | 0 | 0 |
| `seore_ev_conditional_026` | 창작 욕구 | 3 | 0 | 0 |
| `seore_ev_conditional_027` | 마님 일손 돕기 | 3 | 0 | 0 |
| `seore_ev_conditional_028` | 마님 일손 돕기 2 | 7 | 0 | 0 |
| `seore_ev_conditional_030` | 현상금 사냥꾼 | 3 | 0 | 0 |
| `seore_ev_conditional_032` | 현상금 사냥꾼과의 만남 | 3 | 0 | 0 |
| `seore_ev_conditional_033` | 리트리버의 친구 | 2 | 0 | 0 |
| `seore_ev_conditional_042` | 운동하기 | 2 | 0 | 0 |
| `seore_ev_conditional_043` | 영양가 식단 도입 | 2 | 0 | 0 |
| `seore_ev_conditional_044` | 알록달록한 옷을 입은 무리 | 3 | 0 | 0 |
| `seore_ev_conditional_045` | 로망 분해 | 2 | 0 | 0 |
| `seore_ev_expansion_027` | 매미 인간 | 3 | 0 | 0 |
| `seore_ev_expansion_029` | 번데기 | 10 | 0 | 0 |
| `seore_ev_expansion_030` | 뽀시락거리는 소리 | 2 | 0 | 0 |
| `seore_ev_expansion_051` | 검찰 배지 요구 | 8 | 2 | 0 |
| `seore_ev_expansion_054` | 장미의 이름으로 | 7 | 3 | 0 |
| `seore_ev_expansion_055` | 황소너구리 왕국 | 2 | 0 | 1 |
| `seore_ev_expansion_057` | 사격 종목 경기 | 8 | 0 | 0 |
| `seore_ev_expansion_058` | 눈싸움 경기 | 15 | 0 | 0 |
| `seore_ev_expansion_059` | 어질리티 대회 | 7 | 0 | 0 |
| `seore_ev_expansion_061` | 스키 대회 | 10 | 0 | 0 |
| `seore_ev_expansion_063` | 쥐 사위 용사 오딧세이 | 6 | 0 | 0 |
| `seore_ev_expansion_064` | 쥐 사냥 | 9 | 0 | 0 |
| `seore_ev_expansion_065` | 스튜던트 리틀 | 4 | 1 | 0 |
| `seore_ev_expansion_067` | 라따뚜이 | 4 | 0 | 0 |
| `seore_ev_expansion_068` | 식량 창고 | 12 | 1 | 0 |
| `seore_ev_expansion_069` | 독 안에 든 쥐 | 2 | 0 | 0 |

합계: 42건 · 선택지 237개 · next 확인 20개 · 확률 note 5개.

## 확률·다음 루트

- `chance`: 42건 237개 선택지 전부 `status="미확인"`, `displayed`/`guide` null, `measured={rate:null,samples:0}` — 확률 **값**을 기록한 선택지는 0건이다.
- 원문에 숫자 %가 적힌 문장은 확률 값으로 승격하지 않고 해당 선택지의 `chance.note` 에 원문 그대로 인용했다 — 4건 사건의 5개 선택지(`basic_059` 2 · `basic_064` 1 · `basic_083` 1 · `expansion_055` 1).
- `outcome.next.success`: 13건 사건의 20개 선택지에서 확인(종료 14 · 아래 선택지 단계로 이동 3 · 다음 인카운터로 진행 3), 나머지 217개는 `미확인`. `next.failure` 는 237개 전부 `미확인`.
- `selectable` 은 전부 `unknown`, `outcome.success.gain`/`loss` 는 이 42건 모두 빈 배열이다(원문에 결과 목록이 없다).

## 남은 후보

없다. 부록 A 336건 가운데 선택지가 있는 212건 중 제목 겹침 9건을 뺀 203건을 모두 이식했다(batch 1 50 + batch 2 100 + batch 3 42 = 192, 나머지는 제외 유지 11건).

## 함께 바꾼 코드

- `schema/event.schema.json` — `requires.items` 를 `oneOf` 로 넓히고 `$defs/requirement`·`$defs/anyOfRequirement` 추가.
- `app/src/main/java/com/kkabi/seoul2033helper/data/EventSchemaValidator.kt` — `ANY_OF_KEYS`, `validateRequirement`(anyOf 분기)·`validateSingleRequirement`, `EventParser.parseRequirement`.
- `app/src/main/java/com/kkabi/seoul2033helper/data/Models.kt` — `Requirement.anyOf`·`note`·`isAnyOf`·`displayText`.
- `app/src/main/java/com/kkabi/seoul2033helper/ui/DetailScreen.kt` — `requirementText` 가 `displayText` 사용, `snapshotText` 에 `anyOf` → `택1`.
- `app/src/main/java/com/kkabi/seoul2033helper/floating/FloatingOverlayService.kt` — `requirementText` 가 `displayText` 사용.
- `app/src/main/java/com/kkabi/seoul2033helper/records/Records.kt` — `snapshotOf(req: Requirement)` 추가(anyOf 스냅샷), `Requirement` import.
- `app/src/test/java/com/kkabi/seoul2033helper/FixtureValidationTest.kt` — `anyOfRequirementIsAcceptedAndValidated()` 추가.
- `scripts/import_seore_events.py` — `BATCH3_IDS`(42) 추가, `STATES` 에 `좋은 평판`·`예삐와 구면`·`미군과 우호적` 추가, `OR_PHRASES` 를 `OR_GROUPS`(anyOf + note)로 교체, `GAINS`(획득 표기 → `outcome.success.gain`) 추가, `DROP_TOKENS` 정리, `--check` 는 192건을 대조한다.
- `scripts/validate_community_data.py` — 주석의 이식 건수만 갱신(검사 로직 변경 없음).
- `README.md` — 사건 수 238건, batch 3 안내 절 추가.
- `docs/seore-events-batch3-2027-01-02.md` — 이 문서.

## 검증

- `python3 scripts/validate_fixtures.py` → PASS(17/17, 픽스처·expected.json 무변경)
- `python3 scripts/validate_community_data.py` → PASS(기존 나무위키 46건 유지 · 전체 사건 238건)
- `python3 scripts/check_manifest.py app/src/main/AndroidManifest.xml` → PASS
- `python3 scripts/import_seore_events.py --check` → PASS(192건 = batch 1 50 + batch 2 100 + batch 3 42)
- 추가 확인: events 238개 전부 `schema/event.schema.json`(Draft 2020-12 + FormatChecker) 통과, id 중복 0, 사건 안 label 중복 0, 제목 중복 0, anyOf 조건 3개·state 조건 5개(미쳐버림 2 + 이번 3)
- **미실행**: `./gradlew test` — 이 작업 환경에 JDK·Android SDK 가 없어 돌리지 못했다. Kotlin 변경은 최소·기계적으로만 넣었고 CI 가 확인해야 한다. 실기기 동작도 미검증.

## 남은 문제

- Kotlin 변경(anyOf 검증·파서·표시·스냅샷·테스트)은 컴파일·테스트를 돌리지 못했다 — CI 확인이 필요하다.
- `Records` 스냅샷에서 anyOf 는 `type="anyOf"` 한 항목으로 기록된다(대안 이름을 ` 또는 ` 로 이은 문자열). 기존 기록(`ability`/`gadget`/`state`/`title` 항목)과 형식이 다르므로, 기록 비교(`sameRequires`)는 같은 선택지끼리만 맞는다.
- 화염병/화염방사기 두 표기 가운데 `화염 방사기` 를 정본으로 삼았다(batch 2 데이터 표기). 다른 이름(`화염방사기`)으로 적힌 원문이 앞으로 더 나오면 `NAME_ALIASES` 에 추가해야 한다.
