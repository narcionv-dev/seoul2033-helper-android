# 서울 2033 통합 공략 대량 반영 (2027-01-02)

첨부 `seoul2033-integrated-prompt-2027-01-02-*.md`(5,268줄)의 **자료** 부분을 앱 오프라인 자산으로 변환한 기록.
기준 커밋: `main` `1c5046cec42cc89b8c8e56c70fe313e5670af9ca`.

## 원칙

- **추정값 0건**: 자료에 없는 확률·결과·조건을 만들지 않는다. 모르는 값은 `null` 또는 `"미확인"`.
- **기존 사건 스키마·46건 보존**: `schema/event.schema.json`, `assets/events/*.json`(나무위키 46건), `EventLoader`, `FixtureValidationTest`의 `namu.wiki` 호스트 검사는 **수정하지 않았다**.
  통합 공략은 `assets/community/` 폴더에 별도 데이터셋(스키마 v1 별도)으로 두고, 새 로더(`CommunityLoader`)·검색 인덱스(`CommunityIndex`)·화면이 읽는다.
- **출처·성격 유지**: 부록 A(커뮤니티 위키 seore.org, 게임 화면 대조 미실시), 부록 B(나무위키·공식 공지·개인 공략 혼합), 부록 C(디시인사이드 유저 공략 13개 글, 오래된 글 패치 변동 가능)의 성격·불확실성 메모를 데이터에 그대로 보존.
- **원문 보존**: 부록 A는 `rawBody`, 부록 B/C는 `rawMarkdown`에 원문을 통째로 둔다. 파서가 구조화한 값(요약·선택지 등)은 원문 발췌이고, 원문 불릿은 `choices[].raw`에도 남긴다.
- **병합 금지**: Ready PR 1개만 만들고 병합하지 않는다.

## 생성 파일 (`app/src/main/assets/community/`)

| 파일 | 내용 |
| --- | --- |
| `seore_encounters.json` | 부록 A. 서울 통신망(seore.org) 랜덤 인카운터 **336건** |
| `guides_appendix_b.json` | 부록 B. 보완 공략 문서 **6개**(머리말 1 + 주제 5) |
| `guides_appendix_c.json` | 부록 C. 디시인사이드 글 **13개**(본문 11 + 이미지 글 미확인 2) + 제외 글 1 |
| `integrated_conflicts.json` | 자료 간 수치·서술 **충돌 3건**(양쪽 값·인용·출처 보존) |

### 부록 A (336건)

문서 구분별 건수(원문 `## 문서 구성`과 일치):

| key | 문서 | 건수 | 원문 URL |
| --- | --- | ---: | --- |
| `basic` | 기본 인카운터 | 114 | https://seore.org/w/%EC%84%9C%EC%9A%B8%202033/%EB%9E%9C%EB%8D%A4%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0/%EA%B8%B0%EB%B3%B8%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0 |
| `special` | 랜덤 인카운터 (대형 스토리·위기·하드·레벨·기간한정) | 51 | https://seore.org/w/%EC%84%9C%EC%9A%B8%202033/%EB%9E%9C%EB%8D%A4%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0 |
| `conditional` | 조건부 인카운터 | 50 | https://seore.org/w/%EC%84%9C%EC%9A%B8%202033/%EB%9E%9C%EB%8D%A4%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0/%EC%A1%B0%EA%B1%B4%EB%B6%80%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0 |
| `expansion` | 확장팩 인카운터 | 116 | https://seore.org/w/%EC%84%9C%EC%9A%B8%202033/%EB%9E%9C%EB%8D%A4%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0/%ED%99%95%EC%9E%A5%ED%8C%A9%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0 |
| `jamsil` | 확장팩 인카운터 — 잠실 칼리파 | 5 | https://seore.org/w/%EC%84%9C%EC%9A%B8%202033/%EB%9E%9C%EB%8D%A4%20%EC%9D%B8%EC%B9%B4%EC%9A%B4%ED%84%B0/%EC%9E%A0%EC%8B%A4%20%EC%B9%BC%EB%A6%AC%ED%8C%8C |

각 항목 필드:
- `id`: `seore_<doc>_<3자리 번호>` (유일, 원문 순서 보존). 같은 제목 `배달` 2건은 서로 다른 문서·id로 병렬 보존.
- `doc`/`docLabel`/`section`: 문서 구분과 원문 `##` 구역(예: 일반 인카운터, 위기 상황, 하드 모드 한정, 레벨 인카운터, 기간 한정 인카운터, 바운티 헌터 등).
- `title`/`titleRaw`: 제목(anchor 표기 제거)과 원문 제목.
- `summary`: 원문 첫 산문 문단 발췌. 위키에 내용이 없으면 `(위키에 내용 없음)` + `bodyStatus="empty_in_source"`(28건). 산문 없이 불릿만 있으면 첫 불릿 발췌 + `bullets_only`(29건). 나머지 `ok`(279건).
- `rawBody`: 원문 본문 그대로.
- `choices`: 위키 불릿에서 기계적으로 뽑은 항목(총 1,543개). `label`·`requirements`(원문 괄호 표기 — 능력/가젯 분류는 하지 않음)·`result`·`detail`·`depth`·`raw`(원문 불릿). 위키 불릿에는 선택지 외 조건·결과 목록도 섞여 있으므로 UI에서도 "위키 원문 불릿"이라고 표시한다.
- `keywords`: 제목·문서/구역·하위 제목·산문 속 굵은 토큰(가젯/능력 이름 등)·요구 조건 토큰.
- `chance`: `displayed=null`, `guide=null`, `measured=null`, `status="미확인"`. 위키 원문 줄에 숫자 `%`가 적힌 경우(42건)만 그 문장을 `numericMentions`에 그대로, `guideNote`에 안내 문장을 둔다. 선택지·조건마다 값이 달라 단일 `guide` 숫자로 확정하지 않는다.
- `source.url`/`checkedAt`/`nature`: 문서별 seore.org 원문 URL, `2027-01-02`, "커뮤니티 위키(seore.org) 원문 정리 · 게임 화면 대조 미실시".
- `relatedNamuIds`/`crossSourceNote`: 기존 나무위키 46건과 제목(정규화)이 겹치는 9개 항목에 병렬 출처 id를 붙였다(기존 46건은 덮어쓰지 않음):
  악취나는 약국↔`namu_abandoned_pharmacy`, 커다란 쥐↔`namu_big_rat`, 사자머리 여자↔`namu_lion_hair_woman`, 정신나간 엽우회 여자들↔`namu_crazy_yupwoohoe_women`, 응급구호단↔`namu_emergency_relief_corps`, 부상당한 미군↔`namu_wounded_us_soldier`, 약사↔`namu_pharmacist`, 경찰서↔`namu_police_yupwoohoe`, 부서진 차량↔`namu_broken_car_early`·`namu_broken_car_mid`·`namu_broken_car_late`.

### 부록 B (6개 문서)

| id | 제목 |
| --- | --- |
| `guide_b_1` | 서울 2033 공략 보완 자료 — 통합 입력용 (+ 확률 자료를 갱신할 때) |
| `guide_b_2` | 서울 2033 보완 조사 — 기본 시스템·생존·능력치 |
| `guide_b_3` | 서울 2033 보완: 메인 스토리·엔딩 (2027-01-02 기준 조사) |
| `guide_b_4` | 서울 2033 확장팩 보완: 언더월드·프린세슘 메이커 |
| `guide_b_5` | 서울 2033 보완 메모 — 업적·해금·수집 |
| `guide_b_6` | 확률·조건부 인카운터 보완 (2027-01-02 기준) |

각 문서는 `sections`(원문 `##` 구역별 `items`와 `rawText`), `sources`(본문 `[출처: URL]`에서 추출), `uncertainty`(불확실성 메모), `rawMarkdown`(원문 전체)을 가진다.

### 부록 C (13개 글)

본문 있는 글 11개: 73405(드랍이야기), 84004(카지노 로얄), 80563(이북리더 퀘스트), 86162(전단지), 79558(카본둥지), 87852(서울은 인쇄 중), 88496(사자머리 생일 파티), 88526(재능보육원), 88701(니케아 미궁), 88559(자유당 건물주 암살), 88533(시뮬·실종전단지 연계).

미확인 2개(내용을 채우지 않음):
- `guide_c_88815` 글 88815 "존재하지 않는 곳 인카 전부 정리" — 이미지 글이라 본문 텍스트 없음, `status="미확인"`.
- `guide_c_88203` 글 88203 "코엑스 탐색 스토리" — 스크린샷 12장, 본문 텍스트 없음, `status="미확인"`.

제외 1개: `excluded`에 글 69918(통합정보글) — "분량이 커서 제외" 이유만 기록.

각 글 URL: `https://gall.dcinside.com/mgallery/board/view/?id=seoul2033&no=<글번호>`.

### 충돌 기록 (`integrated_conflicts.json`)

| id | 주제 | 보존한 양쪽 값 |
| --- | --- | --- |
| `conflict_princesseum_bounty_hunter_martial` | 프린세슘 '현상금 사냥꾼' 엔딩 — 무술 | 2024 공식 힌트·나무위키 엔딩 문서 **무술 63** vs 나무위키 업적 문서 **무술 65** |
| `conflict_suyudong_exploration_acquisition` | 수유동 탐사 획득법 | 부록 B(나무위키) "망원역 모텔에서 잠을 청할 때 1% 확률" vs 부록 C 글 73405 "망원동 조사 인카운터에서 카페/모텔 위층 선택, 자물쇠따기" (어느 쪽이 최신인지 미확인) |
| `conflict_casino_royal_rtp_author_calc` | 카지노 로얄 RTP | 글 84004 작성자 계산 RTP vs "RTP는 작성자 계산이며 게임 내부 수치가 공개된 것은 아님" |

양쪽 다 부록 B/C 원문에도 그대로 남아 있고, 별도 JSON에 출처·값·원문 인용·참조 문서 id를 기록한다.

## 앱 연결

- `data/CommunityModels.kt` — `@Serializable` 모델(부록 A/B/C·충돌).
- `data/CommunityLoader.kt` — `assets/community` JSON 로더(깨진 파일 격리, `issues` 기록). `data/CommunityRepository.kt`가 자산을 읽는다.
- `search/CommunityIndex.kt` — 제목·문서/구역·키워드·요약·선택지·원문 본문·가이드 본문·충돌 기록 검색.
- `HelperState.load()` — 기존 `EventRepository`(assets/events) 뒤에 `CommunityRepository`(assets/community)도 적재.
- `HomeScreen` — 검색 시 나무위키 46건 아래에 "커뮤니티 공략 자료" 결과 카드(부록 A/B/C·충돌 뱃지)를 함께 표시. 상단 `공략 자료` 버튼/안내 카드로 목록 진입.
- `CommunityScreens` — 문서별 목록(기본/조건부/확장팩/스토리·기타/칼리파/부록 B/부록 C), 인카운터 상세(확률 3종 미확인 표시·원문 숫자 문장 별도·병렬 출처·선택지·원문 본문), 가이드 상세(불확실성·충돌·원문), 충돌 카드.
- `FloatingOverlayService` — 플로팅 버블 미니 검색이 나무위키 46건과 커뮤니티 자료를 합쳐 정확 일치 우선 최대 5건을 보여주고, 커뮤니티 항목 탭 시 요약(원문 포함)을 표시한다. 기존 46건 동작은 그대로다.

## 재생성·검증

```bash
# 첨부 마크다운에서 assets/community/*.json 재생성 (첨부 파일은 저장소 밖에 있음)
python3 scripts/parse_integrated_guide.py --source <통합공략.md>

# 커뮤니티 데이터 정적 검증 (표준 라이브러리만)
python3 scripts/validate_community_data.py

# 기존 검증
python3 scripts/validate_fixtures.py
python3 scripts/check_manifest.py app/src/main/AndroidManifest.xml
./gradlew testDebugUnitTest --no-daemon
./gradlew assembleDebug --no-daemon
```

- `AndroidManifest.xml` 무변경 — 자동조작·OCR·접근성·네트워크 권한 추가 없음.
- 단위 테스트 `CommunityDataTest`가 336건/문서별 건수/확률 null/`numericMentions`/부록 B 6문서/부록 C 13글·미확인 2·제외 1/충돌 3건/기존 46건 병렬 출처/검색·로더 격리를 확인한다.
