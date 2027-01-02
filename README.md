# seoul2033-helper-android

서울 2033 선택 결과 참고 도구 — **스키마 v2 + 수동 플로팅 참고창 MVP (v4)**

- Android / Kotlin / Jetpack Compose 단일 모듈(`:app`), 오프라인 로컬 JSON 자산 기반
- 로그인·백엔드·외부 API·네트워크 권한 없음
- 선택 자동 추천·자동 클릭·게임 자동 조작 없음
- 수동 플로팅 참고창은 `SYSTEM_ALERT_WINDOW` 단독 + Android 14+ `specialUse` 포그라운드 서비스 최소 구성, **기본값 OFF**

## 기준 스키마 (변경 금지)

`schema/` 폴더는 `seoul2033-event-schema-v2.zip`(SHA-256 `6dae491bb9ac8e23845de350adb8bc5473c5b26fb2b8fb372210bed32a7d08bf`) 원본을 그대로 푼 것이다.

- `schema/event.schema.json` — JSON Schema Draft 2020-12 (`schemaVersion` 값은 `1`)
- `schema/README.md`, `schema/make_fixtures.py`
- `schema/fixtures/` — 픽스처 18개 + `fixtures/expected.json`(`schemaValid`, `loaderValid` 두 키만 유지)
- `loadable` 은 앱 내부에서 `schemaValid && loaderValid` 로 파생한다.

## 기술스택 · 구조

- Kotlin 2.0.21 · AGP 8.7.3 · Gradle 8.9 · compileSdk/targetSdk 35 · minSdk 26 · JDK 17
- Jetpack Compose (BOM 2024.10.01, Material3) · kotlinx.serialization-json 1.7.3 · Coroutines
- `applicationId = com.kkabi.seoul2033helper`, debug variant = `debug`

```
schema/                         확정 스키마 v2 원본 (ZIP 그대로, 수정 금지)
scripts/
  validate_fixtures.py          Draft202012Validator + FormatChecker 로 18개 픽스처 vs expected.json
  validate_community_data.py    assets/community 통합 공략 데이터 정적 검증(건수·확률 null·출처·충돌)
  parse_integrated_guide.py     통합 공략 마크다운(첨부) → assets/community/*.json 재생성 스크립트
  import_seore_events.py        부록 A(seore.org) 인카운터 → assets/events/seore_ev_*.json 이식 스크립트(batch 1·2·3)
  check_manifest.py             Manifest 정적 검증 (금지 권한·구성요소, specialUse property, 리시버 금지)
app/src/main/
  AndroidManifest.xml           SYSTEM_ALERT_WINDOW·FOREGROUND_SERVICE·FOREGROUND_SERVICE_SPECIAL_USE·POST_NOTIFICATIONS 만
  assets/events/*.json          사건 1개 = 파일 1개 (나무위키 46건 + seore.org 원문 이식 192건 = 238건)
  assets/community/*.json       통합 공략(2027-01-02): 부록 A seore.org 336건 · 부록 B 6문서 · 부록 C 디시 글 13개 · 충돌 3건 (사건 스키마와 분리)
  java/com/kkabi/seoul2033helper/
    data/       Models · EventSchemaValidator(Draft 2020-12 동등 규칙 + 날짜 format) · EventParser · EventLoader · EventRepository
    search/     TextNormalizer · SearchIndex(사건명·keywords·선택지 label 정확/부분) · RecentSearchStore(최대 10) · FavoriteStore
    records/    AttemptRecord/RecordStore(로컬 전용 CRUD) · EstimateCalculator(가중 추정)
    floating/   OverlayConfig · OverlaySessionState(순수 상태 기계) · FloatingOverlayService(수동 버블/카드)
    storage/    KeyValueStore · SharedPreferencesStore
    ui/         HelperState · HelperApp · HomeScreen · DetailScreen · SettingsScreen · Theme
app/src/test/java/...           JUnit 단위 테스트 (픽스처 대조·검색·가중 추정·기록 CRUD·플로팅 상태/플래그·Manifest/소스 정적 검증)
.github/workflows/ci.yml        fixture 검증 → 단위 테스트 → ./gradlew assembleDebug → Artifact 업로드
```

## 확률 의미 (혼합·덮어쓰기 금지)

| 구분 | 의미 | 저장 위치 |
| --- | --- | --- |
| `chance.displayed` | 게임 화면에 표시된 값(0~100) | 스키마 |
| `chance.guide` | 출처·조건·버전이 확인된 **공략 기준**(0~100). 확정 진실·실측 아님 | 스키마 |
| `chance.measured` | 스키마에 포함된 기준 실측값(`rate`, `samples`) | 스키마 |
| 내 직접 기록 · 가중 추정 | 사용자가 기록한 시도 통계와 계산값 | 기기 로컬 저장소(스키마 밖) |

- `p0 = guide / 100` (예: guide 60 → p0 0.6). `displayed` 를 p0 로 대체하거나 `displayed` 만으로 가중 추정을 계산하지 않는다.
- `weighted = (k × p0 + successes) / (k + attempts)` — 잠정 기본 `k = 10`(앱에서 조절 가능).
- 집계 그룹: `event.id + choice.label + 정확히 같은 게임 버전 + 정확히 같은 requires[]`.
- `guide` 숫자가 없으면 가중 추정 숫자를 표시하지 않는다. 시도 0회이면 `weighted = p0` 이며 "공략 기준 기반 가중 추정 · 직접 기록 0회"로 표시하고 실측률은 표시하지 않는다.
- 기록 필드: 선택지 키(event.id + choice.label), 게임 버전, 당시 requires[] 이름·레벨 스냅샷, 결과(success/failure), 기록 시각(+로컬 행 핸들 recordId).

## 수동 플로팅 참고창 (필수 4가지, 기본값 OFF)

1. 드래그 가능한 버블(위치 기기에 저장·복원, 화면 밖으로 완전히 사라지지 않게 보정, 강제 스냅 없음)
2. 미니 사건 검색 (사건명·keywords·선택지 label)
3. 선택지 요약 (필요 조건 / 확률 구분 / 결과 요약 / 출처)
4. 닫기 — 카드의 `버블로`(카드만 접기) / `전체 끄기`(서비스 중지) 버튼 + 알림바 `중지` 액션 (`WindowManager.removeViewImmediate` 안전 해제)

안전 규칙:

- 권한: `SYSTEM_ALERT_WINDOW` 단독 + Android 14+ `specialUse` FGS 최소 선언(`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `foregroundServiceType="specialUse"`, `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`) + `POST_NOTIFICATIONS`(사용자 허용 권한, 거부해도 동작·무한 재요청 없음)
- **금지**: `AccessibilityService`, `MediaProjection`/화면 캡처/OCR, 자동 클릭·자동 입력, `INTERNET` 등 네트워크 권한, 부팅 리시버
- 기본값 OFF. 재부팅/프로세스 재시작 뒤 자동 시작 없음(`START_NOT_STICKY`, enabled 상태 저장 안 함, 위치만 저장)
- `onResume` 때 오버레이 권한 재확인, 권한이 사라졌으면 서비스 중지·표시 해제. 중복 시작 방지
- 창 bounds 는 버블(56dp) 또는 카드(고정 크기, 최대 320dp×420dp) 영역만 — 전체화면 투명 창·scrim 없음
- 기본 `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL`. 검색 입력을 실제로 받을 때만 `FLAG_NOT_FOCUSABLE` 를 잠시 해제하고, 포커스 해제/키보드 닫기/버블로/전체 끄기 때 즉시 복원
- Back 은 오버레이 창이 실제로 포커스를 가진 동안에만 소비(그 외에는 게임의 Back 유지)
- Android 12+ untrusted-overlay 터치 제한은 존중하며 우회하지 않는다

### 화면 인셋·회전·IME 처리 (API별 동작)

- **API 30+**: `WindowMetrics`의 `statusBars|displayCutout`·`navigationBars` 인셋으로 상태바·내비게이션바·좌우 컷아웃을 계산하고, IME 높이는 `WindowInsetsCompat.Type.ime()` 인셋이 가시 상태일 때 그 값을 그대로 쓴다.
- **API 26~29 내비게이션 바 높이**: `resources.displayMetrics` + `status_bar_height`·`navigation_bar_height` 시스템 dimen 으로 화면 크기와 인셋을 계산한다(제스처 내비 ~24dp, 3버튼 내비 ~48dp). 고정 `dp(16)` 이 아니라 실제 내비게이션 바 높이를 하단 인셋으로 쓰므로, 키보드가 없을 때 내비바 높이만큼 줄어든 영역을 키보드로 오인하지 않는다.
- **API 26~29 `getWindowVisibleDisplayFrame` 폴백**: 오버레이 창에는 IME 인셋 콜백이 오지 않거나 창이 리사이즈되지 않는 기기가 있어, `View.getWindowVisibleDisplayFrame`의 bottom 축소분으로 IME 높이를 추정한다(`OverlayConfig.imeHeightFromVisibleFrame`).
  - 축소분이 내비게이션 바 높이 이하이면 키보드 없음 → IME 높이 0.
  - 키보드가 있으면 축소분에서 내비게이션 바 높이를 뺀 값만 IME 높이로 쓴다(내비바 높이 중복 가산 없음).
  - 포커스 요청 뒤 250ms·700ms·1500ms 지연 확인으로 늦게 뜨는 키보드도 다시 읽고, 포커스 해제(`버블로`/Back/Done) 때 IME 높이를 0으로 되돌려 카드 위치·높이를 복원한다.
  - API 26~29에서는 카드 뷰의 `ViewTreeObserver.OnGlobalLayoutListener`로 레이아웃이 바뀔 때마다 `visibleFrameImeHeight()`를 다시 계산해, **검색 포커스가 남은 채 키보드 자체 숨김 버튼(⌄)만 눌러 닫은 경우**에도 카드를 원래 위치·높이로 복원한다(계산값이 적용 중인 `imeHeightPx`와 다를 때만 `applyImeInset()` 호출, 리스너는 카드 제거·`releaseSearchFocus`·서비스 종료 때 해제). 실기기 미검증.
- **가로 컷아웃 한계**: `DisplayCutout`은 API 28부터 제공된다. API 28~29는 `defaultDisplay.cutout`의 `safeInsetLeft/Right`로 좌우 컷아웃을 반영하지만, **API 26~27은 컷아웃 API 자체가 없어 가로 컷아웃 인셋을 0으로 둔다(알려진 한계)**.
- **회전**: `onConfigurationChanged`에서 버블은 저장된 비율로 새 화면 기준 재배치하고, 카드는 **회전 전 IME 높이를 0으로 리셋**한 뒤 새 화면 기준으로 너비·높이를 다시 계산한다. 이어서 `requestApplyInsets`를 다시 요청하고 API 26~29용 지연 확인도 다시 걸어 키보드가 떠 있는 채로 회전해도 새 방향에서 IME 높이를 다시 읽어 반영한다.

### 아직 실제 기기에서 검증하지 않은 것

- 실제 Samsung 기기에서의 한글 IME/포커스 전환 — 삼성 한글 키보드 IME 인셋과 카드 이동·높이 축소 (이 개발 환경에는 기기가 없음)
- API 26~29 기기의 `getWindowVisibleDisplayFrame` IME 폴백 (제스처·3버튼 내비게이션 바 높이 인식, 키보드 표시/숨김 전환)
- API 26~27 가로 컷아웃(컷아웃 API 미지원으로 인셋 0 처리) 및 API 28~29 가로 컷아웃에서의 버블 위치
- 회전 + 키보드 표시 조합(회전 시 IME 높이 리셋과 새 방향 재계산)
- Android 13+ 알림 허용/거부 시 알림바 중지 액션 가시성
- Android 12+ untrusted-overlay 제한 하에서의 게임 터치 전달
- 설치/실행 (로컬에 Android SDK/Java 가 없어 GitHub Actions CI 빌드 산출물로만 확인)

## 공동 개발 역할 분담

| 담당 | 역할 |
| --- | --- |
| **까비** (narcionv-dev 측 Pickle) | MVP 구현(v4) · 스키마/검증 파이프라인 · CI/debug APK 산출 · 이 저장소 초기 구성 |
| **까바** (@kkaba1, GitHub `narcion-spec`) | 코드·PR 리뷰 및 보완, 실제 공략 데이터 감수(출처·확인일·게임 버전 대조), 릴리스/서명 APK 방향 검토 |
| **S21 Termux** | 반복 작업·정적 검사·포맷·이슈 후보 탐색, 실제 데이터 변환/보강 스크립트 실행, CI 로그 요약 |

## 로컬/CI 검증 명령

```bash
# 1) 스키마 픽스처 18개 대조 (Python jsonschema 4.10.3)
python3 -m pip install 'jsonschema==4.10.3'
python3 scripts/validate_fixtures.py

# 2) Manifest 정적 검증
python3 scripts/check_manifest.py app/src/main/AndroidManifest.xml

# 2-1) 통합 공략(커뮤니티 데이터) 정적 검증
python3 scripts/validate_community_data.py

# 3) 단위 테스트 + debug APK (JDK 17, Android SDK 35 필요)
./gradlew testDebugUnitTest --no-daemon
./gradlew assembleDebug --no-daemon
# 산출물: app/build/outputs/apk/debug/app-debug.apk
```

## 데이터 안내 (나무위키 실데이터 46건)

`app/src/main/assets/events/*.json` 46개는 나무위키 문서를 확인해 옮긴 **실데이터**다(1차 16건 2026-12-31 확인, 2차 30건 2027-01-01 확인).

- 출처(1차): [서울 2033/랜덤 인카운터/기본 인카운터](https://namu.wiki/w/%EC%84%9C%EC%9A%B8%202033/%EB%9E%9C%EB%8D%A4%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0/%EA%B8%B0%EB%B3%B8%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0) (최근 수정 2026-12-30) 15건 + [서울 2033/랜덤 인카운터/주요 스토리 인카운터](https://namu.wiki/w/%EC%84%9C%EC%9A%B8%202033/%EB%9E%9C%EB%8D%A4%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0/%EC%A3%BC%EC%9A%94%20%EC%8A%A4%ED%86%A0%EB%A6%AC%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0) (최근 수정 2026-12-04) 1건.
- `chance.displayed`는 게임 화면 표시 확률이 명시된 자료가 없어 모두 `null`이다.
- `chance.guide`는 위키가 특정 능력 레벨과 함께 숫자로 적은 경우(또는 조건 충족 시 통과가 확정이라고 적은 경우)에만 기록했고, 레벨별 수치가 갈리거나("높은 확률" 등) 숫자가 없으면 `null`로 두고 `note`에 원문 의미만 남겼다.
- 위키가 게임 버전을 따로 밝히지 않아 `event.version`은 확인에 사용한 문서 스냅샷 표기(`나무위키 … 2026-12-30 기준`)다.
- `selectable`은 위키에 초록/빨강 표시가 문서화돼 있지 않아 전부 `unknown`이다.
- `chance.measured`는 직접 실측값이 없어 모두 `{"rate": null, "samples": 0}`이다.
- 공략 문구는 길게 옮기지 않고 짧게 요약했다.
- `outcome.next`에 성공/실패 뒤 다음 루트(후속 단계·사건·종료)를 출처에서 확인된 것만 적고, 확인 못 한 건 `미확인`으로 표시한다. 확률 숫자가 출처에 없는 선택지는 추정하지 않고 `미확인`으로 둔다.

샘플(가짜 수치) 3개는 앱 화면에 섞이지 않도록 자산에서 제거하고, 가중 추정·검색 단위 테스트용으로만
`app/src/test/resources/sample-events/` 에 남겼다.

## 데이터 안내 2 — 통합 공략(2027-01-02 대량 반영)

`app/src/main/assets/community/` 에 통합 공략 프롬프트(2027-01-02)의 자료를 **별도 데이터셋**으로 보관한다. 기존 `schema/` 와 `assets/events/` 46건(나무위키)은 수정하지 않았고, `FixtureValidationTest` 의 `namu.wiki` 호스트 검사도 그대로 통과한다.

- `seore_encounters.json` — 부록 A 서울 통신망(seore.org) 커뮤니티 위키 랜덤 인카운터 **336건** (기본 114 · 스토리/위기/하드/레벨/기간한정 51 · 조건부 50 · 확장팩 116 · 잠실 칼리파 5). 문서·구역·제목·요약·선택지/요구 조건/결과(원문 불릿)·키워드·원문 URL·원문 본문 보존. `chance.displayed`/`guide`/`measured` 는 모두 `null`, `status="미확인"`. 위키 원문에 숫자 `%`가 적힌 문장(42건)만 `numericMentions`/`guideNote` 로 분리.
- `guides_appendix_b.json` — 부록 B 보완 공략 6문서(기본 시스템, 메인 스토리·엔딩, 언더월드·프린세슘 메이커, 업적·해금·수집, 확률·조건부 인카운터, 머리말). 항목별 출처 URL과 `uncertainty` 메모, 원문 마크다운 보존.
- `guides_appendix_c.json` — 부록 C 디시인사이드 공략 글 13개(본문 11 + 이미지 글 88815·88203 은 `status="미확인"` 으로 내용 없이 표시) + 제외 글 69918 기록. 유저 공략·인게임 대조 미실시·오래된 글 패치 변동 가능 메모 보존.
- `integrated_conflicts.json` — 수치·서술 충돌 3건(프린세슘 '현상금 사냥꾼' 무술 63 vs 65, 수유동 탐사 획득법 부록 B vs C, 카지노 로얄 RTP 작성자 계산 구분)을 양쪽 값·원문 인용·출처와 함께 보존.
- 기존 46건과 제목이 겹치는 부록 A 9개 항목은 덮어쓰지 않고 `relatedNamuIds` 로 병렬 출처만 표시한다.
- 앱 홈 검색과 플로팅 버블 미니 검색이 나무위키 46건과 함께 부록 A/B/C·충돌 기록을 찾는다. 상단 `공략 자료` 에서 문서별 목록·상세를 오프라인으로 열람한다.
- 자세한 파싱 규칙·건수·검증은 `docs/integrated-guide-2027-01-02.md` 참고. 자동조작·OCR·접근성·네트워크 권한 추가 없음(`AndroidManifest.xml` 무변경).

## 데이터 안내 3 — seore.org 원문 이식(batch 1, 50건)

`app/src/main/assets/events/seore_ev_*.json` 50개는 `assets/community/seore_encounters.json`(부록 A, seore.org 원문)의 인카운터를 기존 사건 JSON 형식으로 옮긴 첫 배치다(2027-01-02 확인). 기존 나무위키 46건은 그대로 두고 파일만 추가했으며, 사건 id 는 `seore_ev_<문서>_<번호>` 로 부록 A id(`seore_basic_014` 등)와 겹치지 않게 했다. 스키마(`schema/event.schema.json`)는 변경하지 않았다.

- 선택지 `label`·결과 문장은 원문 불릿 문구를 그대로 옮겼고, `requires` 는 원문 괄호 조건을 스키마의 `ability`/`gadget` 두 타입으로만 분류했다(복합 조건 `돈,교섭`·`관찰력 + 강력한 직감` 은 항목별로 나눴고 `순수한 얼굴 Lv. 2` 는 `level: 2`). 스키마 타입에 넣을 수 없는 상태·칭호 조건(`미쳐버림`)이 걸린 사건은 이 배치에서 보류했다.
- 같은 사건 안에 같은 라벨이 두 번 나오는 원문 항목(25건)은 이번 배치에서 제외했다(분기명을 붙이는 규칙은 다음 배치에서 적용).
- 제목이 기존 46건과 겹치는 부록 A 9건은 덮어쓰지 않고 그대로 `relatedNamuIds` 병렬 출처만 둔다.
- `chance` 는 전부 `status="미확인"`(`displayed`/`guide`/`measured.rate` null, `samples` 0)이다. 원문에 숫자 `%` 가 적힌 문장은 확률 값으로 승격하지 않고 해당 선택지의 `chance.note` 에만 원문 그대로 인용했다(11개 선택지).
- `outcome.success.text` 는 원문 결과 문장 그대로, `gain`/`loss` 는 원문에 목록으로 정리돼 있지 않아 비워 두었다. `failure.text` 는 원문이 성공/실패를 나눠 적지 않은 경우가 많아 비우고 결과 문장 안에 함께 남겼다.
- `outcome.next.success` 는 원문에 드러난 경우에만 적었다: `인카운터 종료` → `종료`, `다음 인카운터 진행` → `다음 인카운터로 진행`, `아래/다음 선택지` → `아래 선택지 단계로 이동`, 나머지(173개 선택지)는 `미확인`. `outcome.next.failure` 는 전부 `미확인`.
- `event.source` 와 각 선택지 `sources` 는 seore.org 원문 문서 URL, `checked_at` 은 `2027-01-02`, `event.version` 은 `null` 이다.
- `selectable` 은 게임 화면의 초록/빨강 표시를 확인하지 않아 전부 `unknown` 이다.
- `FixtureValidationTest` 의 출처 호스트 검사는 `namu.wiki` 만 허용하던 것을 실제로 쓰는 출처(`namu.wiki`, `www.namu.wiki`, `seore.org`, `www.seore.org`) 허용 목록으로 넓혔다(출처를 namu 로 바꿔 적는 우회는 하지 않음). `CommunityDataTest`·`scripts/validate_community_data.py` 의 "나무위키 46건" 검사는 `namu_` 접두 46건 유지 + 전체 사건 수로 바꿨다.
- 변환은 `scripts/import_seore_events.py` 로 재현할 수 있다(`--check` 로 현재 파일과 대조).
- 자동 선택·자동 터치·화면 캡처·OCR·접근성 사용 없음. `AndroidManifest.xml` 무변경.
- 실기기(삼성 IME 등)에서의 동작은 이 배치에서도 미검증이다.

## 데이터 안내 4 — seore.org 원문 이식(batch 2, 100건)

`app/src/main/assets/events/seore_ev_*.json` 에 100개를 더해 이식분은 150건(전체 196건)이 됐다(2027-01-02). batch 1 에서 보류한 53건에 주인 결정 세 가지를 적용하고, 다음 후보 100건 중 47건을 더했다.

- **선택지 라벨 중복 25건** — 같은 사건 안에서 라벨이 겹치던 선택지 87개에 원문의 소제목·부모 선택지에서 따온 분기명을 괄호로 붙였다(PR #4 방식, 예: `쏜다 (이상한 남자)`). 분기명은 원문에만 근거하며, 맥락이 없는 첫 화면 선택지는 `(처음 선택지)` 로 표시했다.
- **상태·칭호 조건 2건(`미쳐버림`)** — `schema/event.schema.json` 의 `requires[].type` enum 에 `state`·`title` 을 추가하고, `EventSchemaValidator`·`Models`/`DetailScreen`(표시 이름 `상태`/`칭호`)·`FixtureValidationTest` 에 반영했다. 기존 `ability`/`gadget` 데이터와 픽스처 17개는 그대로 통과한다.
- **분류 불가 조건 26건** — `전기기술`·`사격술`·`소매치기`·`야간 시야`·`정치학`·`게임 실력`·`낚시 실력` 은 능력, `불꽃 일렉 기타`·`부목`·`화염병`·`전자기 펄스 수류탄`·`아스피린`·`대전차포`·`실버`·`사자머리`·`진범`·`범창이`·`독수리`·`초우` 는 가젯으로 옮겼다. 조건이 아닌 문구(확률 숫자·통과 서술·등장 조건·체력/멘탈 수치·상태·소속)는 `requires` 를 비우고 결과 문장에만 남겼다.
- `chance` 는 여전히 전부 `미확인` 이며, 원문에 숫자 `%` 가 적힌 문장은 확률 값으로 승격하지 않고 `chance.note` 에만 인용했다(이 배치 16건 사건·69개 선택지).
- 자세한 결정표·보류 목록은 `docs/seore-events-batch2-2027-01-02.md` 참고. `AndroidManifest.xml` 무변경.

## 데이터 안내 5 — seore.org 원문 이식(batch 3, 42건)

`app/src/main/assets/events/seore_ev_*.json` 에 42개를 더해 이식분은 192건(전체 238건)이 됐다(2027-01-02). batch 2 뒤에 남아 있던 후보 42건(basic 14 · conditional 12 · expansion 16) 전부다. 직업 목록 10건(`seore_expansion_075`~`084`)과 `배달`(`seore_expansion_015`, 제목 겹침)은 제외를 유지했다.

- **OR 조건(`anyOf`) 스키마 추가** — `schema/event.schema.json` 의 `requires[]` 항목을 `oneOf` 로 넓혀 단일 조건(`$defs/requirement`, ability·gadget·state·title) 또는 OR 조건(`$defs/anyOfRequirement`, `anyOf` 대안 2개 이상 + `note`)을 받는다. `EventSchemaValidator`(anyOf 분기 검증, `parseRequirement`), `Models.Requirement`(`anyOf`·`note`·`isAnyOf`·`displayText`), `DetailScreen`/`FloatingOverlayService` 표시, `Records` 스냅샷(`type="anyOf"`, 화면 표기 `택1`), `FixtureValidationTest.anyOfRequirementIsAcceptedAndValidated()` 에 반영했다. 기존 ability·gadget·state·title 데이터와 픽스처 17개는 그대로 통과한다.
- **OR 조건 3건** — `맥주 or 요리 실력` → anyOf[가젯 맥주, 능력 요리 실력], `화염병 or 화염방사기`·`화염 방사기 or 화염병` → anyOf[가젯 화염병, 가젯 화염 방사기]. 원문 표현은 `note` 에 그대로 남겼다(예: `원문: 화염병 or 화염방사기`). 띄어쓰기 차이 두 표기는 `화염 방사기` 한 항목으로 정규화했다.
- **상태 조건 3건** — `좋은 평판`(`seore_ev_special_042`), `예삐와 구면`(`seore_ev_basic_076`), `미군과 우호적`(`seore_ev_expansion_043`)을 `type: "state"` 로 이식했다.
- **선택지 결과(획득) 표기 정리** — 원문에서 조건이 아니라 결과로 적힌 `감기 획득`(`seore_ev_special_009`), `두통`·`술 셈`·`돈`(`seore_ev_expansion_087`)은 `requires` 대신 `outcome.success.gain` 으로 옮겼다.
- `chance` 는 전부 `미확인` 이고, 원문에 숫자 `%` 가 있어도 확률 값으로 승격하지 않았다.
- 자세한 결정표·남은 문제는 `docs/seore-events-batch3-2027-01-02.md` 참고. `AndroidManifest.xml` 무변경.

## 데이터 안내 6 — 선택 필드 `chance.curve`(능력치 보정 확률 곡선, 2027-01-02)

`chance` 객체에 선택 필드 `curve`(`stat`·`a`·`b` 필수, `note` 선택, 추가 필드 금지)를 추가했다. 레벨 `L` 에서 성공 확률(%) = `clamp((L + a) / (L + b), 0..1) × 100`, 분모 `L + b <= 0` 이면 `0.0` 이다. 예: `a=0.9, b=4.5` → L0 20.0% · L1 34.5% · L3 52.0% · L5 62.1% · L10 75.2%.

- **스키마**: `schema/event.schema.json` 의 `$defs.chance.properties.curve` 로 추가했고, `curve` 는 `displayed`·`guide`·`measured.rate` 가 아니라서 기존 `status` 교차 규칙에는 영향을 주지 않는다. `EventSchemaValidator` 는 `curve` 가 있을 때만 객체·필수 키·`stat` 비어 있지 않은 문자열·`a`·`b` 유한한 숫자·`note` 문자열 여부를 검증한다.
- **모델/파서**: `Models.ChanceCurve`(`probabilityPercent(L)`, `probabilityText`, `formulaText`, `overlaySummary`)·`Chance.curve = null`·`EventParser` 가 선택적으로 읽는다.
- **UI**: `DetailScreen` 은 `curve` 가 있는 선택지에만 `{stat} Lv.{L} → {XX.X}%` + `−`/`+` 스텝퍼(0..10, 기본 0) + 식 `(L + a) / (L + b) × 100%` + `note` 를 표시한다. `FloatingOverlayService` 요약에는 `{stat} 곡선 (L0 {p0}% ~ L10 {p10}%)` 한 줄을 추가한다. `curve` 가 없는 기존 238건 화면은 그대로다.
- **데이터**: 기존 사건 238건(선택지 1,647개 중 미확인 1,638개)은 바꾸지 않았다(임의 확률·곡선 값 채우기 없음, APK 디컴파일·게임 원문 추출 없음). 아직 실제 사건 JSON 중 `curve` 가 채워진 항목은 없다.
- **픽스처/테스트**: `schema/fixtures/valid_chance_curve.json` 추가(전체 18개), `ChanceCurveTest` 단위 테스트 추가. 자세한 내용은 `docs/probability-curve-2027-01-02.md` 참고. `AndroidManifest.xml` 무변경.

## 후속 이슈 후보

1. **실제 공략 데이터 1차 입력** — 출처·확인일·게임 버전이 확인된 사건부터 `assets/events/*.json` 으로 추가(샘플 3개 교체/유지 여부 결정), `valid_*` 픽스처와 동일한 검증 통과 확인
2. **Samsung 실기기 플로팅 검증** — 한글 IME 포커스 전환, Back, Android 12+ overlay 터치 제한, 알림 권한 거부 시 중지 경로
3. **출처 링크 열기 / 원문 대조 화면** — 출처 URL 표시(오프라인 유지, 링크 클릭 시 외부 브라우저 여는 것은 별도 결정)
4. **가중 추정 k 프리셋/설명 개선** — 사건·기기별 k 저장, 공식 예시 시각화
5. **접근성/큰 글자·가로 회전 UI 점검** — 글자 확대 200%, 작은 화면에서 카드 레이아웃 확인
6. **플로팅 카드 선택적 확장** — 모서리 스냅, 카드 크기 조절(이번 MVP 필수 아님)
7. **release 서명·버전 파이프라인** — `version.properties`, 고정 키 서명은 별도 결정 후 추가
8. **instrumentation/UI 테스트** — Compose UI 테스트, 서비스 알림 액션 테스트(에뮬레이터 필요)

## 라이선스/데이터 주의

- `schema/` 의 스키마·픽스처는 요청 원본 그대로이며 수정하지 않는다.
- 공략 문구를 길게 복사하지 않고 짧게 요약·링크한다.
