# seore.org 원문 → 기존 사건 JSON 이식 (batch 2, 100건, 2027-01-02)

`app/src/main/assets/community/seore_encounters.json`(부록 A, seore.org)의 인카운터 100건을 `app/src/main/assets/events/seore_ev_*.json` 으로 옮긴 두 번째 배치다.
batch 1(PR #8, 50건)에서 보류한 53건에 주인 결정 세 가지(#296)를 적용하고, 다음 후보 100건 중 47건을 더했다. 이식분은 150건, 전체 사건은 196건이 됐다.

## 건수

| 단계 | 건수 |
|---|---|
| 부록 A 전체 | 336 |
| 선택지가 없어 이식 대상이 아님 | 124 |
| 선택지 있음 | 212 |
| 제목이 기존 나무위키 46건과 겹쳐 제외(유지) | 9 |
| batch 1 이식 | 50 |
| **batch 2 이식** | **100** |
| 남은 후보(선택지 있음) | 42 |
| 남은 후보 중 제외 | 11 (`ㄱ`~`ㅍ` 직업 목록 10건, 제목 `배달` 중복 1건) |

batch 2 100건 = batch 1 보류 53건(라벨 중복 25 · 상태 조건 2 · 분류 불가 26) + 다음 후보 100건 중 47건(basic 14 · special 6 · conditional 14 · expansion 13).
후보 47건은 문서별로 번갈아 뽑았고, 부록 A id 와 겹치지 않게 사건 id 는 `seore_ev_<문서>_<번호>` 형식 그대로다.

## 주인 결정 3규칙 적용(#296)

### ① 같은 사건 안 선택지 라벨 중복 25건 — 분기명 부여

라벨 뒤에 원문의 소제목·부모 선택지에서 따온 분기명을 괄호로 붙였다(PR #4 방식, 예: `네, 좋아요! (수레 수리 부탁)`).
분기명은 원문에만 근거하며, 원문 어디에도 맥락이 없는 첫 화면 선택지는 `(처음 선택지)` 로 표시했다. 대상 25건·라벨 87개.

| 부록 A id | 제목 | 원문 라벨 → 붙인 분기명 |
|---|---|---|
| `seore_basic_002` | 영어로 쓰여진 간이 표지판 | `지뢰밭일 경우`→`(읽어본다)` · `구호 물품일 경우`→`(읽어본다)` · `지뢰밭일 경우`→`(무시한다)` · `구호 물품일 경우`→`(무시한다)` |
| `seore_basic_007` | 이상한 아줌마 | `쏜다`→`(안볼래요!)` · `쏜다`→`(이상한 남자)` · `쏜다`→`(창조주 좀 불러와 보거라.)` |
| `seore_basic_019` | 풀숲의 시체 | `복장을 벗긴다`→`(길리슈트)` · `서둘러 지나간다`→`(길리슈트)` · `복장을 벗긴다`→`(군복)` · `서둘러 지나간다`→`(군복)` |
| `seore_basic_031` | 로망을 파는 남자 | `오히려 내 걸 팔고 싶은데`→`(로망)` · `오히려 내 걸 팔고 싶은데`→`(각설탕+능숙한 거짓말+거짓말 탐지)` · `관심 없어.`→`(로망을 판다고?)` · `관심 없어.`→`(처음 선택지)` |
| `seore_basic_044` | 교황군 조우 | `헌금을 낸다`→`(처음 선택지)` · `헌금을 낸다`→`(내지 않는다)` |
| `seore_basic_045` | 충무공의 검 | `무시하고 지나간다.`→`(외적을 막는 것을 도와준다.)` · `무시하고 지나간다.`→`(처음 선택지)` |
| `seore_basic_048` | 리트리버 | `지나간다`→`(처음 선택지)` · `지나간다`→`(한 번 더)` |
| `seore_basic_068` | 담벼락 | `지나간다`→`(읽어본다)` · `지나간다`→`(처음 선택지)` |
| `seore_basic_090` | 희미한 연기 | `두꺼운 책`→`(흰 고라니 고기를 먹고 있는 약탈자)` · `삽`→`(흰 고라니 고기를 먹고 있는 약탈자)` · `두꺼운 책`→`(비둘기 고기를 먹고 있는 약탈자)` · `삽`→`(비둘기 고기를 먹고 있는 약탈자)` |
| `seore_basic_094` | 방독면을 찾는 사람 | `준다`→`(무슨물건?)` · `준다`→`(다시 만났을 때)` |
| `seore_basic_095` | 롱패딩을 찾는 사람 | `준다`→`(처음 선택지)` · `준다`→`(다시 만났을 때)` |
| `seore_basic_099` | 강도떼와 민병대의 총격전 | `적들을 저격한다`→`(민병대에게 다가간다.)` · `적들을 저격한다`→`(처음 선택지)` |
| `seore_basic_100` | N서울타워 | `무시하고 떠난다.`→`(신자다.)` · `돈을준다.`→`(지원을 위해 왔다)` · `무시하고 떠난다.`→`(지원을 위해 왔다)` · `돈을준다.`→`(협찬할게!)` · `무시하고 떠난다.`→`(협찬할게!)` |
| `seore_basic_107` | 투견장 | `떠난다`→`(처음 선택지)` · `떠난다`→`(여기서 뭘 할 수 있지?)` |
| `seore_special_007` | 보따리 상인 | `살 게 없네요.`→`(첫 번째 조우)` · `살 게 없네요.`→`(두 번째 조우)` |
| `seore_special_028` | 한강 낚시 (12레벨) | `놓아준다`→`(물고기 낚을 시)` · `버틴다.`→`(배스 입질)` · `우아아아악!`→`(배스 입질)` · `버틴다.`→`(크라켄 입질)` · `버틴다.`→`(크라켄 입질 후속)` · `우아아아악!`→`(크라켄 입질 후속)` · `우아아아악!`→`(크라켄 입질)` · `놓아준다`→`(크라켄 낚을 시)` |
| `seore_conditional_012` | 통증 후속 인카운터 | `진통제를 복용한다. (효율 높음)`→`(의약품)` · `진통제를 복용한다. (효율 높음)`→`(진통제)` |
| `seore_expansion_018` | 본격적인 용산구경 | `괜찮아.`→`(전자기 펄스 수류탄을 판다고?)` · `괜찮아.`→`(강화 수술은 뭐야?)` · `문제 풀이 시도`→`(첫 번째 문제)` · `문제 풀이 시도`→`(두 번째 문제)` · `-체력 1칸`→`(함정)` · `-체력 1칸`→`(어려울 것 같습니다.)` |
| `seore_expansion_037` | 신주호와 신 개미굴 | `살충제를 뿌리고 지나간다.`→`(작은 일개미 무리)` · `살충제를 뿌리고 지나간다.`→`(병정 개미)` · `살충제를 뿌리고 지나간다.`→`(방패병 개미)` · `그냥 지나간다. : 검객 개미가 칼날 같은 입으로 공격한다.`→`(총을 쏜 뒤)` · `왼쪽으로 피한다!`→`(총을 쏜 뒤)` · `오른쪽으로 피한다!`→`(총을 쏜 뒤)` · `내 감을 믿겠어!`→`(총을 쏜 뒤)` · `살충제를 뿌리고 지나간다.`→`(검객 개미)` · `그냥 지나간다. : 검객 개미가 칼날 같은 입으로 공격한다.`→`(검객 개미)` · `왼쪽으로 피한다!`→`(검객 개미)` · `오른쪽으로 피한다!`→`(검객 개미)` · `내 감을 믿겠어!`→`(검객 개미)` |
| `seore_expansion_056` | 육상 경기 | `돌아가자!`→`(담쟁이덩굴로 뒤덮인 방음벽)` · `돌아가자!`→`(황소너구리의 소굴)` |
| `seore_expansion_062` | 축구 경기 | `아무나!`→`(골키퍼)` · `아무나!`→`(수비수)` · `아무나!`→`(미드필더)` · `아무나!`→`(공격수)` |
| `seore_expansion_102` | 자연주의자 대 기술자 | `적들에게 돌을 던진다.`→`(기술자 편)` · `적들에게 돌을 던진다.`→`(자연주의자 편)` |
| `seore_jamsil_002` | 21층~40층 | `(방독면) 방독면을 쓴다.`→`(38층 오염된 공기)` · `(방독면) 방독면을 쓴다.`→`(39층 웅덩이)` · `(방독면) 방독면을 쓴다.`→`(40층 부패한 냄새)` |
| `seore_jamsil_003` | 41층~60층 | `할 수 있는 것이 없다. (쫓겨난다)`→`(54층 화염 방사 터렛)` · `할 수 있는 것이 없다. (쫓겨난다)`→`(55층 대테러 로봇 전투부대)` · `할 수 있는 것이 없다. (쫓겨난다)`→`(56층 전뇌침투바이러스)` · `할 수 있는 것이 없다. (쫓겨난다)`→`(57층 극세 사이즈 곤충형 폭탄)` |
| `seore_jamsil_004` | 61층~80층 | `던진다.`→`(65층 다트)` · `던진다.`→`(72층 수영장)` |

### ② 상태·칭호 조건 2건(`미쳐버림`) — 스키마 확장

`schema/event.schema.json` 의 `requires[].type` enum 을 `ability`/`gadget` 두 값에서 `state`(상태)·`title`(칭호) 넷으로 넓혔다.
기존 ability/gadget 데이터와 픽스처 17개는 그대로 통과한다(픽스처 파일·`expected.json` 은 건드리지 않았다).

- `seore_ev_basic_056` 까마귀 교단 광신도 — `꺄하하하! 까마귀 군주 만세!` → `state: 미쳐버림`
- `seore_ev_basic_108` 아파트단지 미친아저씨 — `아이, 어르신! 말은 학교앞 천천히 따그닥 따그닥!` → `state: 미쳐버림`

### ③ 요구 조건 분류 불가 26건 — ability/gadget 재분류, 조건 아닌 문구는 조건 없이

능력으로 옮긴 것: `전기기술`, `사격술`, `소매치기`, `야간 시야`, `정치학`, `게임 실력`, `낚시 실력`.
가젯으로 옮긴 것: `불꽃 일렉 기타`, `부목`, `화염병`, `전자기 펄스 수류탄`, `아스피린`, `대전차포`, `실버`, `사자머리`, `진범`(원문에 "가젯 획득" 명시), `범창이`, `독수리`, `초우`(동료 — 기존 `리트리버` 와 같은 가젯 취급).
원문 표기 흔들림은 이름만 맞췄다: `자물쇠따기`→`자물쇠 따기`, `낚시실력`→`낚시 실력`, `불꽃일렉기타`→`불꽃 일렉 기타`, `서울생태지식`→`서울 생태 지식`, `게임실력`→`게임 실력`, `전기 기술`→`전기기술`, `돈 한칸`/`돈 1칸`→`돈`, `전자기 펄스 수류탄 2개`→`전자기 펄스 수류탄`.
OR 문구 3개(`맥주 or 요리 실력`, `화염병 or 화염방사기`, `화염 방사기 or 화염병`)는 스키마에 OR 표현이 없어 원문 문구를 이름 하나로 그대로 옮겼고(가젯), 검색 `keywords` 에는 넣지 않았다. 원문에 `or` 앞뒤 띄어쓰기가 다른 두 문구가 있어 이름은 원문 그대로 둘이다.

조건이 아닌 문구는 `requires` 를 비우고 결과 문장에만 남겼다(확률 숫자, 통과·이어짐·진행·인카운터 종료 서술, 등장·해금 조건, 체력·멘탈 수치, 상태·소속). 사건별로 버린 문구:

- `seore_basic_044` 교황군 조우 — 교황군
- `seore_special_007` 보따리 상인 — 첫 번째 조우에서 구매했어야만 가능
- `seore_expansion_018` 본격적인 용산구경 — 60%, 30%, 50% 확률로 -멘탈 1칸, 체력 1칸, 멘탈 1칸, 두 번째 시도부터 가능
- `seore_expansion_037` 신주호와 신 개미굴 — 체력, 멘탈, 멘탈 피해를 받고 체력 전부 회복, 50%, 인카운터 종료
- `seore_expansion_102` 자연주의자 대 기술자 — 기술자, 자연주의자
- `seore_jamsil_002` 21층~40층 — 통과, 체력 1칸 회복 후 통과, 멘탈 1칸 잃고 통과
- `seore_jamsil_003` 41층~60층 — 통과, 강력한 직감 보유시 찍어서 통과
- `seore_jamsil_004` 61층~80층 — 멘탈 1칸과 돈 1칸을 얻고 통과, 80%, 통과, 확률적으로 통과, 체력, 멘탈, 5% 확률로 잭팟, 50% 확률로 폭탄!
- `seore_basic_038` 침대가 있는 버려진 집 — 50%
- `seore_basic_054` 미군과 전투식량 — 일정 확률로 멘탈 -1
- `seore_basic_069` 거대 고양이 — 이어짐
- `seore_basic_076` 산짐승들의 습격 — 예삐와 구면
- `seore_special_009` 매우 추운 밤 — 감기 획득
- `seore_special_022` 엄마가 된 리트리버 (3레벨) — 인카운터 종료, 멘탈 1칸
- `seore_special_034` 반지하 가족(21레벨) — 인카운터 종료, 진행, 손재주가 없다면 멘탈1을 잃고 손재주 획득
- `seore_special_042` 산타 할아버지(크리스마스 한정) — 좋은 평판
- `seore_expansion_031` 빗물펌프장 — 85%확률을 뚫고 롱패딩을 획득했을 시 출몰
- `seore_expansion_043` 스위트 팍 — 미군과 우호적
- `seore_expansion_060` 드링킹 경기 — 체력
- `seore_expansion_087` 할머니와 술 배틀 — 체력 1칸, 인카운터 종료, 두통
- `seore_jamsil_001` 1층~20층 — 100%, 50%, 5%, 통과, 사격술 Lv.3이 있으면 돈을 얻고 통과, 방탄조끼 또는 체력을 잃고 통과, 멘탈 1칸 잃고 통과, 10%, 60%

## 이식한 100건

| id | 제목 | 선택지 | next 확인 | 확률 note |
|---|---|---|---|---|
| `seore_ev_basic_002` | 영어로 쓰여진 간이 표지판 | 6 | 0 | 0 |
| `seore_ev_basic_007` | 이상한 아줌마 | 16 | 3 | 0 |
| `seore_ev_basic_019` | 풀숲의 시체 | 4 | 2 | 0 |
| `seore_ev_basic_031` | 로망을 파는 남자 | 7 | 3 | 0 |
| `seore_ev_basic_044` | 교황군 조우 | 9 | 1 | 0 |
| `seore_ev_basic_045` | 충무공의 검 | 6 | 0 | 2 |
| `seore_ev_basic_048` | 리트리버 | 6 | 1 | 3 |
| `seore_ev_basic_068` | 담벼락 | 4 | 3 | 0 |
| `seore_ev_basic_090` | 희미한 연기 | 37 | 1 | 0 |
| `seore_ev_basic_094` | 방독면을 찾는 사람 | 6 | 2 | 0 |
| `seore_ev_basic_095` | 롱패딩을 찾는 사람 | 9 | 1 | 0 |
| `seore_ev_basic_099` | 강도떼와 민병대의 총격전 | 6 | 1 | 0 |
| `seore_ev_basic_100` | N서울타워 | 23 | 1 | 0 |
| `seore_ev_basic_107` | 투견장 | 11 | 3 | 1 |
| `seore_ev_special_007` | 보따리 상인 | 21 | 2 | 0 |
| `seore_ev_special_028` | 한강 낚시 (12레벨) | 17 | 1 | 0 |
| `seore_ev_conditional_012` | 통증 후속 인카운터 | 4 | 0 | 0 |
| `seore_ev_expansion_018` | 본격적인 용산구경 | 53 | 0 | 6 |
| `seore_ev_expansion_037` | 신주호와 신 개미굴 | 53 | 0 | 4 |
| `seore_ev_expansion_056` | 육상 경기 | 13 | 0 | 0 |
| `seore_ev_expansion_062` | 축구 경기 | 16 | 0 | 0 |
| `seore_ev_expansion_102` | 자연주의자 대 기술자 | 19 | 0 | 0 |
| `seore_ev_jamsil_002` | 21층~40층 | 53 | 0 | 0 |
| `seore_ev_jamsil_003` | 41층~60층 | 34 | 0 | 0 |
| `seore_ev_jamsil_004` | 61층~80층 | 47 | 0 | 2 |
| `seore_ev_basic_056` | 까마귀 교단 광신도 | 4 | 1 | 1 |
| `seore_ev_basic_108` | 아파트단지 미친아저씨 | 4 | 1 | 0 |
| `seore_ev_basic_017` | 우울한 밤 | 3 | 0 | 0 |
| `seore_ev_basic_032` | 길거리 버스킹 | 7 | 0 | 0 |
| `seore_ev_basic_038` | 침대가 있는 버려진 집 | 2 | 0 | 2 |
| `seore_ev_basic_054` | 미군과 전투식량 | 3 | 0 | 0 |
| `seore_ev_basic_069` | 거대 고양이 | 16 | 4 | 1 |
| `seore_ev_basic_076` | 산짐승들의 습격 | 3 | 0 | 0 |
| `seore_ev_basic_080` | 철물점 | 8 | 0 | 0 |
| `seore_ev_special_009` | 매우 추운 밤 | 6 | 0 | 0 |
| `seore_ev_special_010` | 마트 | 7 | 1 | 0 |
| `seore_ev_special_020` | 지하실 입구 발견 | 8 | 0 | 0 |
| `seore_ev_special_022` | 엄마가 된 리트리버 (3레벨) | 10 | 0 | 0 |
| `seore_ev_special_023` | 지뢰나라 왕자님 (5레벨) | 17 | 9 | 0 |
| `seore_ev_special_024` | 헌옷수거함 (6레벨) | 5 | 2 | 0 |
| `seore_ev_special_025` | 불꽃놀이 할아버지 (8레벨) | 4 | 1 | 0 |
| `seore_ev_special_034` | 반지하 가족(21레벨) | 9 | 0 | 0 |
| `seore_ev_special_042` | 산타 할아버지(크리스마스 한정) | 3 | 1 | 0 |
| `seore_ev_conditional_011` | 골절 후속 인카운터 | 4 | 0 | 0 |
| `seore_ev_conditional_031` | 하늘에서 굴러내려오는 바위 | 3 | 0 | 0 |
| `seore_ev_expansion_005` | 소매치기 | 6 | 0 | 2 |
| `seore_ev_expansion_031` | 빗물펌프장 | 13 | 0 | 3 |
| `seore_ev_expansion_043` | 스위트 팍 | 6 | 0 | 0 |
| `seore_ev_expansion_053` | 마로니에 갱 | 22 | 3 | 0 |
| `seore_ev_expansion_060` | 드링킹 경기 | 9 | 0 | 0 |
| `seore_ev_expansion_066` | 쥐라기 공원 | 11 | 3 | 0 |
| `seore_ev_expansion_087` | 할머니와 술 배틀 | 11 | 0 | 0 |
| `seore_ev_jamsil_001` | 1층~20층 | 38 | 0 | 9 |
| `seore_ev_basic_003` | 파란 용달 트럭 상인 | 12 | 0 | 0 |
| `seore_ev_special_008` | 거대 개미굴 | 6 | 0 | 0 |
| `seore_ev_conditional_001` | 교황군에게 설교를 듣는 어린이들 | 3 | 0 | 0 |
| `seore_ev_expansion_003` | 유람선 | 5 | 0 | 0 |
| `seore_ev_basic_005` | 가락시장 식품·잡화 트레일러 | 11 | 2 | 0 |
| `seore_ev_special_016` | 서대문 기마대 | 3 | 0 | 0 |
| `seore_ev_conditional_002` | 성경을 찾으러 가는 교황군 | 9 | 0 | 0 |
| `seore_ev_expansion_004` | 가방을 훔치는 도둑들 | 6 | 0 | 0 |
| `seore_ev_basic_006` | 야영 장소 요리 | 5 | 1 | 0 |
| `seore_ev_special_030` | 뒷골목에도 사랑은 핀다 (15레벨) | 11 | 0 | 0 |
| `seore_ev_conditional_003` | 늘어져 있는 교황군 무리 | 3 | 0 | 0 |
| `seore_ev_expansion_006` | 할머니 | 5 | 0 | 0 |
| `seore_ev_basic_008` | 자물쇠로 잠긴 사물함 | 5 | 0 | 0 |
| `seore_ev_special_038` | 핵물리학 연구소(27레벨) | 4 | 0 | 0 |
| `seore_ev_conditional_005` | 옥수수죽을 끓이는 노파 | 2 | 0 | 0 |
| `seore_ev_expansion_007` | 불에 탄 서점 | 6 | 0 | 0 |
| `seore_ev_basic_009` | 수상한 모양으로 쌓인 흙더미 | 2 | 0 | 0 |
| `seore_ev_special_043` | 흰 쥐(2020 신년한정) | 3 | 0 | 0 |
| `seore_ev_conditional_006` | 로망을 찾는 괴한 | 5 | 0 | 0 |
| `seore_ev_expansion_008` | 어두운 지하실 | 11 | 0 | 0 |
| `seore_ev_basic_013` | 특이한 버섯 | 6 | 0 | 0 |
| `seore_ev_special_044` | 까치(신년한정) | 3 | 0 | 0 |
| `seore_ev_conditional_007` | 로망을 찾는 여자 | 2 | 0 | 0 |
| `seore_ev_expansion_009` | 전시관/극장 | 2 | 0 | 0 |
| `seore_ev_basic_018` | 리어카가 고장난 이모 | 3 | 0 | 0 |
| `seore_ev_conditional_008` | 감염 후속 인카운터 | 3 | 0 | 0 |
| `seore_ev_expansion_011` | 텅 빈 교회 | 3 | 0 | 0 |
| `seore_ev_basic_020` | 어리숙한 청년 | 4 | 0 | 0 |
| `seore_ev_conditional_009` | 감기 후속 인카운터 | 4 | 0 | 0 |
| `seore_ev_expansion_012` | 베어그릴스 체험 | 4 | 0 | 0 |
| `seore_ev_basic_021` | 안경을 찾는 남자 | 6 | 0 | 2 |
| `seore_ev_conditional_010` | 두통 후속 인카운터 | 4 | 0 | 0 |
| `seore_ev_expansion_013` | 벌레가 가득한 웅덩이 | 3 | 0 | 0 |
| `seore_ev_basic_023` | 맨홀에 빠진 아이 | 3 | 1 | 2 |
| `seore_ev_conditional_013` | 출혈 후속 인카운터 | 4 | 0 | 0 |
| `seore_ev_expansion_017` | 용산역으로 가는 트럭기사 | 4 | 0 | 0 |
| `seore_ev_basic_025` | 들개 무리 | 6 | 0 | 0 |
| `seore_ev_conditional_016` | 고장난 권총 | 5 | 0 | 0 |
| `seore_ev_expansion_019` | 강도단을 처치해달라는 노인 | 9 | 0 | 0 |
| `seore_ev_basic_035` | 약탈중인 엽우회 여자들 | 11 | 1 | 0 |
| `seore_ev_conditional_017` | 어깨 통증 | 5 | 0 | 0 |
| `seore_ev_expansion_020` | 다른 패밀리와의 전투 | 34 | 0 | 26 |
| `seore_ev_basic_037` | 용접 마스크 | 6 | 0 | 0 |
| `seore_ev_conditional_020` | 짐을 나르는 미군 | 3 | 0 | 0 |
| `seore_ev_expansion_021` | 로망 거래 | 5 | 0 | 0 |
| `seore_ev_basic_043` | 카드놀이 하는 노인 | 5 | 1 | 3 |
| `seore_ev_conditional_021` | 행운을 가져다주는 복주머니 | 4 | 0 | 0 |

## 확률·다음 루트

- `chance`: 100건 990개 선택지 전부 `status="미확인"`, `displayed`/`guide` null, `measured={rate:null,samples:0}` — 확률 **값**을 기록한 선택지는 0건이다.
- 원문에 숫자 %가 적힌 문장은 확률 값으로 승격하지 않고 해당 선택지의 `chance.note` 에 원문 그대로 인용했다 — 16건 사건의 69개 선택지.
- `outcome.next.success`: 29건 사건의 57개 선택지에서 확인(종료 49 · 아래 선택지 단계로 이동 8), 나머지 933개는 `미확인`. `next.failure` 는 990개 전부 `미확인`.
- `selectable` 은 전부 `unknown`, `outcome.success.gain`/`loss` 는 원문에 목록이 없어 빈 배열이다.

## 남은 후보

이식 가능 후보 42건이 남았다(문서별: basic 14 · conditional 12 · expansion 16). 남은 후보에서 제외한 것:

- `ㄱ`~`ㅍ` 직업 목록 10건(`seore_expansion_075`~`084`) — 인카운터가 아니라 직업 설명 목록이다.
- `seore_expansion_015` `배달` — 같은 제목 `배달` 이 `seore_conditional_025` 에 이미 있어 제목이 겹친다.
- 제목이 기존 나무위키 46건과 겹치는 9건은 batch 1 과 같이 덮어쓰지 않는다.

남은 후보 42건:

`seore_basic_053` 작전 중인 미군, `seore_basic_055` 허름한 약방, `seore_basic_059` 타는 쓰레기 / 안 타는 쓰레기 더미,
`seore_basic_061` 트럼프 카드, `seore_basic_064` 차가운 밤 2, `seore_basic_070` 심부름 센터 남녀, `seore_basic_078`
지도 보고 행로 정하기, `seore_basic_083` 컨테이너, `seore_basic_084` 슈퍼푸드 노인, `seore_basic_097` 의약품 상인,
`seore_basic_103` 뉴비 소매넣기, `seore_basic_105` 빈 고급 주택, `seore_basic_106` 황량한 쓰레기 산, `seore_basic_110`
부서진 편의점, `seore_conditional_022` 닌텐도 플레이, `seore_conditional_025` 배달, `seore_conditional_026` 창작 욕구,
`seore_conditional_027` 마님 일손 돕기, `seore_conditional_028` 마님 일손 돕기 2, `seore_conditional_030` 현상금
사냥꾼, `seore_conditional_032` 현상금 사냥꾼과의 만남, `seore_conditional_033` 리트리버의 친구, `seore_conditional_042`
운동하기, `seore_conditional_043` 영양가 식단 도입, `seore_conditional_044` 알록달록한 옷을 입은 무리,
`seore_conditional_045` 로망 분해, `seore_expansion_027` 매미 인간, `seore_expansion_029` 번데기,
`seore_expansion_030` 뽀시락거리는 소리, `seore_expansion_051` 검찰 배지 요구, `seore_expansion_054` 장미의 이름으로,
`seore_expansion_055` 황소너구리 왕국, `seore_expansion_057` 사격 종목 경기, `seore_expansion_058` 눈싸움 경기,
`seore_expansion_059` 어질리티 대회, `seore_expansion_061` 스키 대회, `seore_expansion_063` 쥐 사위 용사 오딧세이,
`seore_expansion_064` 쥐 사냥, `seore_expansion_065` 스튜던트 리틀, `seore_expansion_067` 라따뚜이,
`seore_expansion_068` 식량 창고, `seore_expansion_069` 독 안에 든 쥐

## 함께 바꾼 코드

- `schema/event.schema.json` — `requires[].type` enum 에 `state`, `title` 추가 + description.
- `app/src/main/java/com/kkabi/seoul2033helper/data/EventSchemaValidator.kt` — `REQUIREMENT_TYPES` 상수(`ability`/`gadget`/`state`/`title`)로 검증.
- `app/src/main/java/com/kkabi/seoul2033helper/data/Models.kt` — `Requirement.typeLabel` 에 `상태`·`칭호`.
- `app/src/main/java/com/kkabi/seoul2033helper/ui/DetailScreen.kt` — 상세 화면 조건 표시 이름에 `상태`·`칭호`.
- `app/src/main/java/com/kkabi/seoul2033helper/records/Records.kt` — 주석의 타입 목록만 갱신(동작 변경 없음).
- `app/src/test/java/com/kkabi/seoul2033helper/FixtureValidationTest.kt` — `stateAndTitleRequirementTypesAreAccepted()` 추가(두 타입 허용, 모르는 타입 `trait` 거부).
- `scripts/import_seore_events.py` — batch 1·2 재현 스크립트로 확장(`BATCH2_IDS`, `BRANCH_NAMES`, `STATES`/`TITLES`, `DROP_TOKENS`, `OR_PHRASES`, `NAME_ALIASES`), `--check` 는 150건을 대조한다.
- `scripts/validate_community_data.py` — 주석의 이식 건수만 갱신(검사 로직 변경 없음).
- `README.md` — 사건 수 196건, batch 2 안내 절 추가.

## 검증

- `python3 scripts/validate_fixtures.py` → PASS(17/17, 픽스처·expected.json 무변경)
- `python3 scripts/validate_community_data.py` → PASS(기존 나무위키 46건 유지 · 전체 사건 196건)
- `python3 scripts/check_manifest.py app/src/main/AndroidManifest.xml` → PASS
- `python3 scripts/import_seore_events.py --check` → PASS(150건 = batch 1 50 + batch 2 100, batch 1 파일은 바이트까지 동일)
- 추가 확인: events 196개 전부 `schema/event.schema.json`(Draft 2020-12 + FormatChecker) 통과, id 중복 0, 사건 안 label 중복 0, 제목 중복 0
- **미실행**: `./gradlew test` — 이 작업 환경에 JDK·Android SDK 가 없어 돌리지 못했다. Kotlin 변경은 최소·기계적으로만 넣었고 CI 가 확인해야 한다. 실기기 동작도 미검증.
