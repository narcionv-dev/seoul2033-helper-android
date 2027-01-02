# seore.org 원문 → 기존 사건 JSON 이식 (batch 1, 50건, 2027-01-02)

`app/src/main/assets/community/seore_encounters.json`(부록 A, seore.org)의 인카운터 중 원문에 선택지와 결과가 있는 항목 50건을 `app/src/main/assets/events/seore_ev_*.json` 으로 옮긴 첫 배치다.
스키마(`schema/event.schema.json`)와 기존 나무위키 46건은 건드리지 않았고, 파일 50개만 추가했다.

## 건수

| 단계 | 건수 |
|---|---|
| 부록 A 전체 | 336 |
| 선택지가 없어 이식 대상이 아님(보류) | 124 |
| 선택지 있음 | 212 |
| 제목이 기존 46건과 겹쳐 중복 제외(relatedNamuIds 로만 남김) | 9 |
| 같은 사건 안 선택지 라벨 중복으로 보류 | 25 |
| 요구 조건이 스키마 타입(ability/gadget)에 들어가지 않아 보류 (`미쳐버림`) | 2 |
| 요구 조건 문구를 ability/gadget 으로 분류할 수 없어 보류 | 26 |
| 이식 가능 | 150 |
| **이번 배치 이식** | **50** |
| 다음 배치 후보 | 100 |

## 이식한 50건

| id | 제목 | 선택지 | next 확인 | 확률 note |
|---|---|---|---|---|
| `seore_ev_basic_004` | 공사 중단된 도서관 | 18 | 0 | 0 |
| `seore_ev_basic_010` | 첫번째 현상수배 포스터 | 5 | 1 | 0 |
| `seore_ev_basic_011` | 두번째 현상수배 포스터 | 2 | 1 | 0 |
| `seore_ev_basic_012` | 부서진 오락실 | 5 | 1 | 0 |
| `seore_ev_basic_014` | 차가운 밤 | 3 | 0 | 0 |
| `seore_ev_basic_015` | 비 오는 밤 | 3 | 1 | 1 |
| `seore_ev_basic_016` | 비 오는 밤 2 | 3 | 0 | 1 |
| `seore_ev_basic_022` | 사업 아이디어 | 3 | 1 | 1 |
| `seore_ev_basic_028` | 거대 모기 | 2 | 0 | 1 |
| `seore_ev_basic_030` | 길고양이 | 3 | 1 | 0 |
| `seore_ev_basic_036` | 엽우회 정찰조 | 2 | 0 | 0 |
| `seore_ev_basic_039` | 비실비실한 강도 | 4 | 0 | 0 |
| `seore_ev_basic_041` | 유랑극단 | 4 | 1 | 1 |
| `seore_ev_basic_042` | 굶주린 노인 | 2 | 1 | 0 |
| `seore_ev_basic_046` | 강아지 vs 고양이 논쟁 | 3 | 0 | 0 |
| `seore_ev_basic_049` | 희귀한 식물 | 2 | 0 | 0 |
| `seore_ev_basic_050` | 희귀해 보이는 식물 | 3 | 0 | 1 |
| `seore_ev_basic_057` | 조각가 노인 | 4 | 1 | 0 |
| `seore_ev_basic_058` | K-POP 리스너 아저씨 | 3 | 1 | 0 |
| `seore_ev_basic_060` | 헌옷 더미 / 종이류 더미 | 6 | 1 | 0 |
| `seore_ev_basic_062` | 버려진 헬스장 | 2 | 0 | 0 |
| `seore_ev_basic_065` | 시끄러운 숲 | 4 | 0 | 0 |
| `seore_ev_basic_067` | 배고픈 이야기꾼 | 4 | 1 | 0 |
| `seore_ev_basic_071` | 강도 무리 | 7 | 2 | 2 |
| `seore_ev_basic_072` | 헌혈 | 5 | 3 | 0 |
| `seore_ev_basic_073` | 굶주리는 사람들 | 6 | 2 | 0 |
| `seore_ev_basic_074` | 더러운 물웅덩이 | 7 | 1 | 1 |
| `seore_ev_basic_075` | 저주 받은 동네 | 7 | 4 | 0 |
| `seore_ev_basic_077` | 불쾌한 늪웅덩이 | 4 | 1 | 0 |
| `seore_ev_basic_082` | 꿩이 많은 산길 | 3 | 0 | 0 |
| `seore_ev_basic_087` | 탑을 세우는 청년/저격탑 | 6 | 2 | 0 |
| `seore_ev_basic_092` | 우울함 | 3 | 0 | 0 |
| `seore_ev_basic_093` | 약수터 | 3 | 1 | 0 |
| `seore_ev_basic_096` | 덫에 걸린 황소너구리 | 3 | 0 | 0 |
| `seore_ev_basic_098` | 나뭇가지 사이에 빠진 고슴도치 | 2 | 1 | 0 |
| `seore_ev_basic_101` | 사냥꾼들과 갈색 머리 여자 | 10 | 3 | 1 |
| `seore_ev_basic_102` | 피를 흘리는 여행자 | 3 | 0 | 0 |
| `seore_ev_basic_104` | 주사기를 갖고 노는 아이 | 5 | 3 | 0 |
| `seore_ev_basic_111` | 창.렬.24 | 2 | 1 | 0 |
| `seore_ev_special_002` | 청설모를 찾는 고 엽사 | 9 | 3 | 0 |
| `seore_ev_special_006` | 괴상한 가판대 | 3 | 1 | 1 |
| `seore_ev_special_012` | 마른 하늘에 날벼락 | 2 | 0 | 0 |
| `seore_ev_special_015` | 가짜 응급구호단 | 3 | 1 | 0 |
| `seore_ev_special_021` | 이상한 꿈 (2레벨) | 2 | 0 | 0 |
| `seore_ev_special_026` | 사우나 (9레벨) | 10 | 10 | 0 |
| `seore_ev_special_027` | 무지개 드라이클리닝 (11레벨) | 18 | 5 | 0 |
| `seore_ev_special_029` | 별똥별 (14레벨) | 5 | 0 | 0 |
| `seore_ev_special_041` | 개발자의 선물(서울 2033 1주년 한정) | 4 | 0 | 0 |
| `seore_ev_expansion_014` | 약탈자의 거리 | 8 | 3 | 0 |
| `seore_ev_expansion_040` | 와인창고 | 3 | 1 | 0 |

## 보류·제외 목록

### 제목 겹침 9건 (기존 46건을 덮어쓰지 않음)

- `seore_basic_024` 악취나는 약국 → 기존 `namu_abandoned_pharmacy`
- `seore_basic_029` 커다란 쥐 → 기존 `namu_big_rat`
- `seore_basic_033` 사자머리 여자 → 기존 `namu_lion_hair_woman`
- `seore_basic_034` 정신나간 엽우회 여자들 → 기존 `namu_crazy_yupwoohoe_women`
- `seore_basic_047` 응급구호단 → 기존 `namu_emergency_relief_corps`
- `seore_basic_052` 부상당한 미군 → 기존 `namu_wounded_us_soldier`
- `seore_basic_066` 약사 → 기존 `namu_pharmacist`
- `seore_basic_081` 경찰서 → 기존 `namu_police_yupwoohoe`
- `seore_basic_085` 부서진 차량 → 기존 `namu_broken_car_early`

### 선택지 라벨 중복 25건 (분기명을 붙이는 규칙은 다음 배치에서)

- `seore_basic_002` 영어로 쓰여진 간이 표지판 — 중복 라벨: 지뢰밭일 경우, 구호 물품일 경우
- `seore_basic_007` 이상한 아줌마 — 중복 라벨: 쏜다
- `seore_basic_019` 풀숲의 시체 — 중복 라벨: 복장을 벗긴다, 서둘러 지나간다
- `seore_basic_031` 로망을 파는 남자 — 중복 라벨: 오히려 내 걸 팔고 싶은데, 관심 없어.
- `seore_basic_044` 교황군 조우 — 중복 라벨: 헌금을 낸다
- `seore_basic_045` 충무공의 검 — 중복 라벨: 무시하고 지나간다.
- `seore_basic_048` 리트리버 — 중복 라벨: 지나간다
- `seore_basic_068` 담벼락 — 중복 라벨: 지나간다
- `seore_basic_090` 희미한 연기 — 중복 라벨: 두꺼운 책, 삽
- `seore_basic_094` 방독면을 찾는 사람 — 중복 라벨: 준다
- `seore_basic_095` 롱패딩을 찾는 사람 — 중복 라벨: 준다
- `seore_basic_099` 강도떼와 민병대의 총격전 — 중복 라벨: 적들을 저격한다
- `seore_basic_100` N서울타워 — 중복 라벨: 무시하고 떠난다., 돈을준다.
- `seore_basic_107` 투견장 — 중복 라벨: 떠난다
- `seore_special_007` 보따리 상인 — 중복 라벨: 살 게 없네요.
- `seore_special_028` 한강 낚시 (12레벨) — 중복 라벨: 놓아준다, 버틴다., 우아아아악!
- `seore_conditional_012` 통증 후속 인카운터 — 중복 라벨: 진통제를 복용한다. (효율 높음)
- `seore_expansion_018` 본격적인 용산구경 — 중복 라벨: 괜찮아., 문제 풀이 시도, -체력 1칸
- `seore_expansion_037` 신주호와 신 개미굴 — 중복 라벨: 살충제를 뿌리고 지나간다., 그냥 지나간다. : 검객 개미가 칼날 같은 입으로 공격한다., 왼쪽으로 피한다!, 오른쪽으로 피한다!, 내 감을 믿겠어!
- `seore_expansion_056` 육상 경기 — 중복 라벨: 돌아가자!
- `seore_expansion_062` 축구 경기 — 중복 라벨: 아무나!
- `seore_expansion_102` 자연주의자 대 기술자 — 중복 라벨: 적들에게 돌을 던진다.
- `seore_jamsil_002` 21층~40층 — 중복 라벨: (방독면) 방독면을 쓴다.
- `seore_jamsil_003` 41층~60층 — 중복 라벨: 할 수 있는 것이 없다. (쫓겨난다)
- `seore_jamsil_004` 61층~80층 — 중복 라벨: 던진다.

### 요구 조건 타입 미지원 2건

- `seore_basic_056` 까마귀 교단 광신도 — 미쳐버림 (스키마 requires.type 은 ability/gadget 두 값만 허용)
- `seore_basic_108` 아파트단지 미친아저씨 — 미쳐버림 (스키마 requires.type 은 ability/gadget 두 값만 허용)

### 요구 조건 분류 불가 26건

- `seore_basic_017` 우울한 밤 — 맥주 or 요리 실력
- `seore_basic_032` 길거리 버스킹 — 불꽃 일렉 기타
- `seore_basic_038` 침대가 있는 버려진 집 — 50%
- `seore_basic_054` 미군과 전투식량 — 일정 확률로 멘탈 -1
- `seore_basic_069` 거대 고양이 — 이어짐
- `seore_basic_076` 산짐승들의 습격 — 예삐와 구면
- `seore_basic_080` 철물점 — 전기 기술
- `seore_special_009` 매우 추운 밤 — 감기 획득
- `seore_special_010` 마트 — 강력한 직감 Lvl 2
- `seore_special_020` 지하실 입구 발견 — 야간 시야
- `seore_special_022` 엄마가 된 리트리버 (3레벨) — 인카운터 종료
- `seore_special_023` 지뢰나라 왕자님 (5레벨) — 정치학
- `seore_special_024` 헌옷수거함 (6레벨) — 자물쇠따기
- `seore_special_025` 불꽃놀이 할아버지 (8레벨) — 불꽃일렉기타
- `seore_special_034` 반지하 가족(21레벨) — 인카운터 종료
- `seore_special_042` 산타 할아버지(크리스마스 한정) — 좋은 평판
- `seore_conditional_011` 골절 후속 인카운터 — 부목
- `seore_conditional_031` 하늘에서 굴러내려오는 바위 — 날렵함 3레벨
- `seore_expansion_005` 소매치기 — 소매치기
- `seore_expansion_031` 빗물펌프장 — 85%확률을 뚫고 롱패딩을 획득했을 시 출몰
- `seore_expansion_043` 스위트 팍 — 미군과 우호적
- `seore_expansion_053` 마로니에 갱 — 실버
- `seore_expansion_060` 드링킹 경기 — 체력
- `seore_expansion_066` 쥐라기 공원 — 범창이
- `seore_expansion_087` 할머니와 술 배틀 — 체력 1칸
- `seore_jamsil_001` 1층~20층 — 100%

## 확률·다음 루트

- `chance`: 50건 233개 선택지 전부 `status="미확인"`, `displayed`/`guide` null, `measured={rate:null,samples:0}`.
- 원문에 숫자 %가 적힌 문장은 확률 값으로 승격하지 않고 해당 선택지의 `chance.note` 에 원문 그대로 인용 — 10건 사건의 11개 선택지.
- `outcome.next.success`: 31건 사건의 60개 선택지에서 확인(종료 50 · 아래 선택지 단계로 이동 6 · 다음 인카운터로 진행 4), 나머지 173개는 `미확인`. `next.failure` 는 233개 전부 `미확인`.
- 원문 결과가 비어 있는 선택지 3개(`seore_ev_basic_050` 지나간다. · `seore_ev_basic_082` 그냥 간다. · `seore_ev_basic_096` 그냥 간다)는 `success.text` 를 비우고 `next.success` 도 `미확인` 으로 두었다(종료라고 지어내지 않음).

## 함께 바꾼 코드

- `app/src/test/.../FixtureValidationTest.kt` — 출처 호스트 검사를 `namu.wiki` 만에서 `namu.wiki`/`www.namu.wiki`/`seore.org`/`www.seore.org` 허용으로 넓힘. 출처를 namu 로 바꿔 적는 우회는 하지 않았다.
- `app/src/test/.../CommunityDataTest.kt` — "기존 46건" 검사를 `namu_` 접두 46건 유지 + 전체 사건 수 기준으로 바꾸고, 이식분 50건의 출처·확률 미확인·selectable unknown 을 확인하는 테스트를 추가.
- `scripts/validate_community_data.py` — 같은 46건 검사 조정(전체 사건 96건).
- `app/src/main/.../ui/HomeScreen.kt` — 검색창 라벨의 하드코딩 "나무위키 46건" 을 실제 로드 건수로 바꿈.
- `app/src/main/.../floating/FloatingOverlayService.kt` — 주석의 "나무위키 46건" 표현 갱신(동작 변경 없음).
- `scripts/import_seore_events.py` — 위 변환을 재현하는 스크립트(`--check` 로 현재 파일 대조).

## 검증

- `python3 scripts/validate_fixtures.py` → PASS(17/17)
- `python3 scripts/validate_community_data.py` → PASS(기존 나무위키 46건 유지 · 전체 사건 96건)
- `python3 scripts/check_manifest.py app/src/main/AndroidManifest.xml` → PASS
- 추가 확인: 새 50건 포함 events 96개 전부 `schema/event.schema.json`(Draft 2020-12 + FormatChecker) 통과, id 중복 0, 사건 안 label 중복 0
- **미실행**: `./gradlew test` — 이 작업 환경에 JDK·Android SDK 가 없어 돌리지 못했다. 실기기(삼성 IME·플로팅) 동작도 미검증.
